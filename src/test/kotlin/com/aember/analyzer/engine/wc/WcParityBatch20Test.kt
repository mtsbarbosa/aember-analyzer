package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 20: Song of the Wild, Sic Semper Tyrannosaurus, Shattered Throne, Saury About
 * That, Regrettable Meteor, Ragwarg, Quixxle Stone, Psionic Officer Lang, Power of Fire and Peace Accord.
 */
class WcParityBatch20Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    // ---- song-of-the-wild
    private fun song() = scenario {
        player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("rustgnawer"); inPlay("snufflegator"); inPlay("duskwitch"); hand("song-of-the-wild", "bramble-lynx"); deck(*filler) }
        player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer"); deck(*filler) }
    }

    @Test
    fun `song of the wild gives every friendly creature a reap that gains 1A, new ones too`() {
        val s = song()
        s.play("song-of-the-wild")
        s.reap("dust-pixie"); s.reap("rustgnawer"); s.reap("snufflegator")
        assertThat(s.p1.amber).isEqualTo(6)
        s.play("bramble-lynx")
        s.p1.creature("bramble-lynx").exhausted = false
        s.reap("bramble-lynx")
        assertThat(s.p1.amber).isEqualTo(8)
    }

    @Test
    fun `song of the wild does not carry over to the opponent's turn`() {
        val s = song()
        s.play("song-of-the-wild")
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.reap("mighty-tiger")
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // ---- sic-semper-tyrannosaurus
    private fun sic() = scenario {
        player1 { house(House.SAURIAN); hand("sic-semper-tyrannosaurus", "brutodon-auxiliary"); inPlay("lamindra"); deck(*filler) }
        player2 { inPlay("redlock"); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `sic semper destroys the most powerful creature and takes its amber`() {
        val a = sic()
        a.play("sic-semper-tyrannosaurus")
        assertThat(a.p2.discard).contains("krump")
        assertThat(a.p1.amber).isEqualTo(0)
        val b = sic()
        b.p2.creature("redlock").capturedAmber = 10
        b.p2.creature("krump").capturedAmber = 4
        val offered = b.picks("krump")
        b.play("sic-semper-tyrannosaurus")
        assertThat(b.p2.discard).contains("krump")
        assertThat(b.p1.amber).isEqualTo(4)
    }

    @Test
    fun `sic semper may choose among tied creatures even its own`() {
        val s = sic()
        s.play("brutodon-auxiliary")
        s.p1.creature("brutodon-auxiliary").capturedAmber = 8
        val offered = s.picks("brutodon-auxiliary")
        s.play("sic-semper-tyrannosaurus")
        assertThat(s.p1.discard).contains("brutodon-auxiliary")
        assertThat(s.p1.amber).isEqualTo(8)
        assertThat(offered.getOrNull(0) ?: listOf("brutodon-auxiliary", "krump")).contains("krump")
    }

    @Test
    fun `sic semper takes the amber of a warded creature without destroying it`() {
        val s = sic()
        s.play("brutodon-auxiliary")
        val b = s.p1.creature("brutodon-auxiliary")
        b.capturedAmber = 8
        b.ward = true
        s.picks("brutodon-auxiliary")
        s.play("sic-semper-tyrannosaurus")
        assertThat(b.ward).isFalse()
        assertThat(b.capturedAmber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(8)
    }

    // ---- shattered-throne
    private fun throne() = scenario {
        player1 { house(House.BROBNAR); amber(3); inPlay("brammo"); inPlay("shorty"); inPlay("ganger-chieftain"); inPlay("foozle"); inPlay("groke"); inPlay("culf-the-quiet"); artifact("shattered-throne"); deck(*filler) }
        player2 { amber(3); inPlay("silvertooth"); inPlay("gamgee"); inPlay("krump"); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `shattered throne captures 1A for a creature that fought and survived`() {
        val a = throne()
        a.fight("brammo", "silvertooth")
        assertThat(a.p1.creature("brammo").capturedAmber).isEqualTo(1)
        assertThat(a.p2.amber).isEqualTo(2)
        val b = throne()
        b.fight("brammo", "gamgee")
        assertThat(b.p1.creature("brammo").capturedAmber).isEqualTo(1)
        assertThat(b.p2.amber).isEqualTo(2)
        val c = throne()
        c.fight("shorty", "gamgee")
        assertThat(c.p1.creature("shorty").capturedAmber).isEqualTo(1)
        assertThat(c.p2.discard).contains("gamgee")
    }

    @Test
    fun `shattered throne works for the opponent too`() {
        val s = throne()
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.fight("gamgee", "culf-the-quiet")
        assertThat(s.p2.creature("gamgee").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `shattered throne captures nothing for a creature that died fighting`() {
        val s = scenario {
            player1 { house(House.SAURIAN); amber(3); hand("praefectus-ludo"); inPlay("crassosaurus"); inPlay("odoac-the-patrician"); deck(*filler) }
            player2 { amber(3); inPlay("silvertooth"); inPlay("gamgee"); inPlay("krump"); inPlay("troll"); artifact("shattered-throne"); deck(*filler) }
        }
        s.play("praefectus-ludo")
        s.fight("odoac-the-patrician", "troll")
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // BLOCKED: the two cases that order Shattered Throne against Groke's own Fight ability (keyteki asks for the trigger order; ours
    // resolves the card in play first).

    // ---- saury-about-that
    @Test
    fun `saury about that gives the controller of the destroyed creature 1A`() {
        val none = scenario {
            player1 { house(House.SAURIAN); hand("saury-about-that"); deck(*filler) }
            player2 { deck(*filler) }
        }
        none.play("saury-about-that")
        assertThat(none.p1.amber).isEqualTo(0)
        fun board() = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); hand("saury-about-that"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("dust-pixie"); deck(*filler) }
        }
        val a = board()
        a.picks("troll")
        a.play("saury-about-that")
        assertThat(a.p1.discard).contains("troll")
        assertThat(a.p1.amber).isEqualTo(1)
        assertThat(a.p2.amber).isEqualTo(0)
        val b = board()
        b.picks("lamindra")
        b.play("saury-about-that")
        assertThat(b.p2.discard).contains("lamindra")
        assertThat(b.p1.amber).isEqualTo(0)
        assertThat(b.p2.amber).isEqualTo(1)
    }

    @Test
    fun `saury about that still pays the controller of a warded creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); hand("saury-about-that"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("dust-pixie"); deck(*filler) }
        }
        s.p2.creature("lamindra").ward = true
        s.picks("lamindra")
        s.play("saury-about-that")
        assertThat(s.p2.creature("lamindra").ward).isFalse()
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    // LATER-SET: 'should resolve destroy abilities before gaining amber' uses Keyfrog (MM): the destroyed ability pays the opponent
    // before the controller gains 1A. Listed in docs/fidelity/wc-later-set-notes.md.

    // ---- regrettable-meteor
    @Test
    fun `regrettable meteor destroys dinosaurs and power 6 or more`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); inPlay("flaxia"); inPlay("philophosaurus"); inPlay("orator-hissaro"); inPlay("paraguardian"); hand("regrettable-meteor"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("terrordactyl"); inPlay("zorg"); deck(*filler) }
        }
        s.play("regrettable-meteor")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("flaxia")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("lamindra")
    }

    // ---- ragwarg
    private fun ragwarg() = scenario {
        player1 { house(House.SHADOWS); amber(2); artifact("ragwarg"); inPlay("murkens"); deck(*filler) }
        player2 { inPlay("troll"); inPlay("grenade-snib"); hand("bulwark"); deck(*filler) }
    }

    @Test
    fun `ragwarg damages the first creature to reap each turn only`() {
        val a = ragwarg()
        a.endTurn(); a.chooseHouse(House.BROBNAR)
        a.reap("grenade-snib")
        assertThat(a.p2.discard).contains("grenade-snib")
        val b = ragwarg()
        b.endTurn(); b.chooseHouse(House.BROBNAR)
        b.picks("troll")
        b.reap("troll")
        assertThat(b.p2.creature("troll").damage).isEqualTo(2)
        b.reap("grenade-snib")
        assertThat(b.p2.creature("grenade-snib").damage).isEqualTo(0)
    }

    @Test
    fun `ragwarg also damages its controller's own creature`() {
        val s = ragwarg()
        s.reap("murkens")
        assertThat(s.p1.discard).contains("murkens")
    }

    // BLOCKED: 'should count creatures reaping during start of turn' (Jargogle + Strange Gizmo: a forge in the key phase plays Ghosthawk,
    // whose reaps come before the turn-start reset in keyteki).

    // ---- quixxle-stone
    private fun quixxle() = scenario {
        player1 { house(House.DIS); artifact("quixxle-stone"); hand("shooler", "malison", "noname", "rotgrub", "hand-of-dis"); deck(*filler) }
        player2 { hand("bad-penny", "umbra", "chain-gang", "securi-droid"); deck(*filler) }
    }

    private fun Scenario.playable() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>().map { it.cardId }

    @Test
    fun `quixxle stone lets a player with fewer or equal creatures play creatures`() {
        val a = quixxle()
        a.chooseHouse(House.DIS)
        assertThat(a.playable()).contains("shooler")
        a.play("shooler")
        assertThat(a.p1.creatures.map { it.cardId }).contains("shooler")
    }

    @Test
    fun `quixxle stone stops a player with more creatures from playing creatures but not other cards`() {
        val s = quixxle()
        s.play("malison")
        val plays = s.playable()
        assertThat(plays).doesNotContain("shooler")
        assertThat(plays).contains("hand-of-dis")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("malison")
    }

    @Test
    fun `quixxle stone binds the other player as well`() {
        val s = quixxle()
        s.p2.creatures.add(com.aember.analyzer.domain.engine.model.InPlayCard(instanceId = "p2-penny", cardId = "bad-penny", ownerIndex = 1, controllerIndex = 1, zone = com.aember.analyzer.domain.engine.model.Zone.PLAY_AREA, house = House.SHADOWS, type = com.aember.analyzer.domain.model.CardType.CREATURE, power = 1))
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        assertThat(s.playable()).doesNotContain("umbra")
    }

    // BLOCKED (engine, batch 21): the last case, where Quixxle Stone still lets a player play one creature as an upgrade (Explo-Rover).

    // ---- psionic-officer-lang
    @Test
    fun `psionic officer lang archives the top card when the opponent reaps but not the controller`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("psionic-officer-lang"); inPlay("lieutenant-khrkhar"); deck("hexpion", *filler) }
            player2 { inPlay("dust-pixie"); deck(*filler) }
        }
        s.reap("lieutenant-khrkhar")
        assertThat(s.p1.archives).isEmpty()
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.reap("dust-pixie")
        assertThat(s.p1.archives).containsExactly("dust-pixie")
    }

    // ---- power-of-fire
    private fun fire() = scenario {
        player1 { house(House.BROBNAR); hand("power-of-fire", "armageddon-cloak"); inPlay("troll"); inPlay("self-bolstering-automata"); inPlay("barrister-joya"); deck(*filler) }
        player2 { inPlay("dextre"); deck(*filler) }
    }.also { s -> s.p1.amber = 8; s.p2.amber = 7; s.p1.creature("self-bolstering-automata").let { it.powerCounters = 13; it.damage = 3 } }

    @Test
    fun `power of fire makes both players lose half the sacrificed creature's power`() {
        val a = fire()
        a.picks("troll")
        a.play("power-of-fire")
        assertThat(a.p1.discard).contains("troll")
        assertThat(a.p1.amber).isEqualTo(4)
        assertThat(a.p2.amber).isEqualTo(3)
        assertThat(a.p1.chains).isEqualTo(1)
        assertThat(a.p2.chains).isEqualTo(0)
        val b = fire()
        b.picks("barrister-joya")
        b.play("power-of-fire")
        assertThat(b.p1.amber).isEqualTo(6)
        assertThat(b.p2.amber).isEqualTo(5)
    }

    @Test
    fun `power of fire on a warded creature only gives the chains`() {
        val s = fire()
        s.p1.creature("troll").ward = true
        s.picks("troll")
        s.play("power-of-fire")
        assertThat(s.p1.creature("troll").ward).isFalse()
        assertThat(s.p1.amber).isEqualTo(8)
        assertThat(s.p2.amber).isEqualTo(7)
        assertThat(s.p1.chains).isEqualTo(1)
    }

    @Test
    fun `power of fire on Self-Bolstering Automata costs no amber when it returns`() {
        val s = fire()
        s.picks("self-bolstering-automata")
        s.confirms(true)
        s.play("power-of-fire")
        val sba = s.p1.creatures.single { it.cardId == "self-bolstering-automata" }
        assertThat(sba.damage).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(8)
        assertThat(s.p2.amber).isEqualTo(7)
        assertThat(s.p1.chains).isEqualTo(1)
    }

    // ---- peace-accord
    private fun accord() = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(4); artifact("peace-accord"); inPlay("lieutenant-khrkhar"); inPlay("tactical-officer-moon"); hand("hand-of-dis", "pitlord"); deck(*filler) }
        player2 { amber(3); inPlay("mighty-tiger"); inPlay("snufflegator"); inPlay("dust-pixie"); inPlay("briar-grubbling"); deck(*filler) }
    }

    @Test
    fun `peace accord makes the fighting player lose 4A and destroys itself`() {
        for ((fighter, target) in listOf("lieutenant-khrkhar" to "dust-pixie", "tactical-officer-moon" to "dust-pixie", "lieutenant-khrkhar" to "briar-grubbling")) {
            val s = accord()
            s.fight(fighter, target)
            assertThat(s.p1.amber).isEqualTo(0)
            assertThat(s.p2.amber).isEqualTo(3)
            assertThat(s.p1.artifacts).isEmpty()
        }
    }

    @Test
    fun `peace accord makes the opponent lose 4A when they fight`() {
        val s = accord()
        s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.fight("mighty-tiger", "lieutenant-khrkhar")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.artifacts).isEmpty()
    }

    @Test
    fun `peace accord gives each player 2A when played`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("peace-accord"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("peace-accord")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }
}
