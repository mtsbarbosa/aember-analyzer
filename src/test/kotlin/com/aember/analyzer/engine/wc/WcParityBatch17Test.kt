package com.aember.analyzer.engine.wc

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
 * keyteki specs of 03-WC, parity batch 17: Favor of Rex, Fangtooth Cavern, Draco Praeco, Dr. Milli,
 * Cauldron Boil, Borr-Nit, Borr-Nit's Touch, Auto-Legionary, Weasand and We Can All Win.
 */
class WcParityBatch17Test {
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

    // ---- favor-of-rex
    private fun rex() = scenario {
        player1 { house(House.SAURIAN); inPlay("witch-of-the-wilds"); inPlay("chota-hazri"); inPlay("bumblebird"); hand("favor-of-rex"); deck(*filler) }
        player2 { amber(4); inPlay("flaxia"); inPlay("charette"); inPlay("shooler"); inPlay("drumble"); deck(*filler) }
    }.also { it.p1.amber = 10 }

    @Test
    fun `favor of rex without creatures asks for nothing`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("favor-of-rex"); deck(*filler) }
            player2 { amber(1); deck(*filler) }
        }
        s.play("favor-of-rex")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `favor of rex does nothing for a creature without a Play ability`() {
        val s = rex()
        val offered = s.picks("witch-of-the-wilds")
        s.play("favor-of-rex")
        assertThat(offered.single()).containsExactlyInAnyOrder("witch-of-the-wilds", "chota-hazri", "bumblebird", "flaxia", "charette", "shooler", "drumble")
        assertThat(s.p1.amber).isEqualTo(11)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.creature("chota-hazri").powerCounters).isEqualTo(0)
    }

    @Test
    fun `favor of rex repeats the play effect of a friendly creature`() {
        val s = rex()
        s.picks("chota-hazri")
        s.confirms(true)
        s.play("favor-of-rex")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `favor of rex resolves an enemy creature for its own player`() {
        val a = rex()
        a.picks("flaxia")
        a.play("favor-of-rex")
        assertThat(a.p1.amber).isEqualTo(11)
        assertThat(a.p2.amber).isEqualTo(4)
        val b = rex()
        b.picks("charette")
        b.play("favor-of-rex")
        assertThat(b.p2.creature("charette").capturedAmber).isEqualTo(3)
        assertThat(b.p1.amber).isEqualTo(11)
        assertThat(b.p2.amber).isEqualTo(1)
        val c = rex()
        c.picks("shooler")
        c.play("favor-of-rex")
        assertThat(c.p1.amber).isEqualTo(12)
        assertThat(c.p2.amber).isEqualTo(3)
        val d = rex()
        d.picks("drumble")
        d.play("favor-of-rex")
        assertThat(d.p2.creature("drumble").capturedAmber).isEqualTo(0)
        assertThat(d.p1.amber).isEqualTo(11)
        assertThat(d.p2.amber).isEqualTo(4)
    }

    @Test
    fun `favor of rex repeats the play effect of an alpha creature`() {
        val s = rex()
        s.picks("bumblebird")
        s.play("favor-of-rex")
        assertThat(s.p1.creature("witch-of-the-wilds").powerCounters).isEqualTo(2)
        assertThat(s.p1.creature("chota-hazri").powerCounters).isEqualTo(2)
        assertThat(s.p1.creature("bumblebird").powerCounters).isEqualTo(0)
        assertThat(s.p2.creature("flaxia").powerCounters).isEqualTo(0)
    }

    // ---- fangtooth-cavern
    @Test
    fun `fangtooth cavern destroys the least powerful creature at the end of the turn`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("fangtooth-cavern"); inPlay("dust-pixie"); inPlay("dextre"); deck(*filler) }
            player2 { inPlay("dust-imp"); inPlay("mighty-tiger"); deck(*filler) }
        }
        s.picks("dust-pixie")
        s.endTurn()
        assertThat(s.p1.discard).contains("dust-pixie")
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("dust-imp")
        s.endTurn()
        assertThat(s.p2.discard).contains("dust-imp")
    }

    @Test
    fun `fangtooth cavern lets the player choose among tied creatures`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("fangtooth-cavern"); inPlay("dextre"); deck(*filler) }
            player2 { inPlay("mighty-tiger"); inPlay("tocsin"); deck(*filler) }
        }
        val offered = s.picks("tocsin")
        s.endTurn()
        assertThat(offered.single()).containsExactlyInAnyOrder("dextre", "tocsin")
        assertThat(s.p2.discard).contains("tocsin")
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("dextre")
        s.endTurn()
        assertThat(s.p1.library).contains("dextre")
    }

    // ---- draco-praeco
    private fun draco() = scenario {
        player1 { house(House.SAURIAN); inPlay("draco-praeco"); inPlay("lamindra"); inPlay("troll"); deck(*filler) }
        player2 { inPlay("redlock"); inPlay("krump"); deck(*filler) }
    }.also { it.p1.amber = 4 }

    @Test
    fun `draco praeco may decline to exalt`() {
        val s = draco()
        s.confirms(false)
        s.reap("draco-praeco")
        assertThat(s.p1.creature("draco-praeco").capturedAmber).isEqualTo(0)
        assertThat((s.p1.creatures + s.p2.creatures).none { it.enraged }).isTrue()
    }

    @Test
    fun `draco praeco exalts and enrages the creatures of the chosen house`() {
        val s = draco()
        s.confirms(true)
        val offered = s.chooses(listOf("SHADOWS"))
        s.reap("draco-praeco")
        assertThat(s.p1.creature("draco-praeco").capturedAmber).isEqualTo(1)
        assertThat(offered.single()).contains("SHADOWS")
        assertThat(s.p1.creature("draco-praeco").enraged).isFalse()
        assertThat(s.p1.creature("lamindra").enraged).isTrue()
        assertThat(s.p1.creature("troll").enraged).isFalse()
        assertThat(s.p2.creature("redlock").enraged).isTrue()
        assertThat(s.p2.creature("krump").enraged).isFalse()
    }

    // ---- dr-milli
    private fun milli(vararg hand: String, theirs: List<String> = listOf("stealer-of-souls", "overlord-greking", "dust-imp", "streke")) = scenario {
        player1 { house(House.LOGOS); hand("dr-milli", *hand); deck(*filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `dr milli archives nothing when the creature counts are even or ahead`() {
        val a = milli("eyegor", "doc-bookton", "brain-eater", "mother", "babbling-bibliophile", "groupthink-tank", "jargogle")
        listOf("mother", "doc-bookton", "brain-eater", "groupthink-tank").forEach { a.play(it) }
        val offered = a.chooses()
        a.play("dr-milli")
        assertThat(offered).isEmpty()
        assertThat(a.p1.archives).isEmpty()
        val b = milli("eyegor", "doc-bookton", "brain-eater", "mother", "babbling-bibliophile", "groupthink-tank", "jargogle")
        listOf("mother", "doc-bookton", "brain-eater", "groupthink-tank", "babbling-bibliophile").forEach { b.play(it) }
        val offeredB = b.chooses()
        b.play("dr-milli")
        assertThat(offeredB).isEmpty()
        assertThat(b.p1.archives).isEmpty()
    }

    @Test
    fun `dr milli archives one card per creature the opponent has in excess`() {
        val a = milli("eyegor", "doc-bookton", "brain-eater", "mother")
        val offered = a.chooses(listOf("eyegor", "doc-bookton", "brain-eater", "mother"))
        a.play("dr-milli")
        assertThat(offered.single()).containsExactlyInAnyOrder("eyegor", "doc-bookton", "brain-eater", "mother")
        assertThat(a.p1.archives).containsExactlyInAnyOrder("eyegor", "doc-bookton", "brain-eater", "mother")
        val b = milli("eyegor", "doc-bookton", "brain-eater", "mother")
        b.play("mother")
        b.chooses(listOf("eyegor", "doc-bookton", "brain-eater"))
        b.play("dr-milli")
        assertThat(b.p1.archives).containsExactlyInAnyOrder("eyegor", "doc-bookton", "brain-eater")
        val c = milli("eyegor", "mother")
        c.chooses(listOf("eyegor", "mother"))
        c.play("dr-milli")
        assertThat(c.p1.archives).containsExactlyInAnyOrder("eyegor", "mother")
        val d = milli("eyegor", "mother")
        d.play("mother")
        d.chooses(listOf("eyegor"))
        d.play("dr-milli")
        assertThat(d.p1.archives).containsExactly("eyegor")
    }

    // ---- cauldron-boil
    @Test
    fun `cauldron boil deals each creature as much damage as it already has`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("silvertooth"); inPlay("rustgnawer"); inPlay("brain-eater"); hand("cauldron-boil"); deck(*filler) }
            player2 { inPlay("dextre"); inPlay("sequis"); inPlay("mother"); deck(*filler) }
        }
        s.p1.creature("silvertooth").damage = 1
        s.p2.creature("dextre").damage = 1
        s.p2.creature("sequis").damage = 1
        s.p1.creature("brain-eater").damage = 2
        s.play("cauldron-boil")
        assertThat(s.p2.creature("dextre").damage).isEqualTo(2)
        assertThat(s.p2.creature("mother").damage).isEqualTo(0)
        assertThat(s.p2.creature("sequis").damage).isEqualTo(1)
        assertThat(s.p1.creature("brain-eater").damage).isEqualTo(4)
    }

    // ---- borr-nit and borr-nit's touch
    private fun borr(inPlay: Boolean) = scenario {
        player1 {
            house(House.DIS)
            if (inPlay) inPlay("borr-nit") else hand("borr-nit-s-touch")
            deck("spyyyder", "archimedes", "dextre", "gub", "shooler", "lamindra", *filler)
        }
        player2 { deck("troll", "groggins", "krump", "smith", "bad-penny", "swindle", "urchin", *filler) }
    }.also { it.p1.amber = 5; it.p2.amber = 5 }

    private fun Scenario.use(inPlay: Boolean) = if (inPlay) reap("borr-nit") else play("borr-nit-s-touch")

    @Test
    fun `borr nit reveals the top 5 of the chosen deck and purges one`() {
        for (inPlay in listOf(true, false)) {
            val a = borr(inPlay)
            a.confirms(false)
            val offered = a.chooses(listOf("archimedes"))
            a.use(inPlay)
            assertThat(offered.single()).containsExactly("spyyyder", "archimedes", "dextre", "gub", "shooler")
            assertThat(a.p1.purged).containsExactly("archimedes")
            assertThat(a.p1.library).contains("spyyyder", "dextre", "gub", "shooler", "lamindra")
            val b = borr(inPlay)
            b.confirms(true)
            val offeredB = b.chooses(listOf("smith"))
            b.use(inPlay)
            assertThat(offeredB.single()).containsExactly("troll", "groggins", "krump", "smith", "bad-penny")
            assertThat(b.p2.purged).containsExactly("smith")
            assertThat(b.p2.library).contains("troll", "groggins", "krump", "bad-penny", "swindle", "urchin")
        }
    }

    // ---- auto-legionary
    private val becomeCreature = "Put Auto-Legionary on a flank of your battleline. While there, it is a creature with 5 power and belongs to all houses"

    private fun legionary() = scenario {
        player1 { house(House.SAURIAN); inPlay("legatus-raptor"); inPlay("mooncurser"); inPlay("tantadlin"); artifact("auto-legionary"); deck(*filler) }
        player2 { hand("troll", "groggins"); deck(*filler) }
    }

    @Test
    fun `auto legionary becomes a 5 power creature on the chosen flank and is usable in any house`() {
        val s = legionary()
        s.confirms(false)
        s.useAbility("auto-legionary", becomeCreature)
        val creature = s.p1.creatures.first()
        assertThat(creature.cardId).isEqualTo("auto-legionary")
        assertThat(creature.power).isEqualTo(5)
        assertThat(s.p1.artifacts).isEmpty()
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.reap("auto-legionary")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `auto legionary may take the right flank`() {
        val s = legionary()
        s.confirms(true)
        s.useAbility("auto-legionary", becomeCreature)
        assertThat(s.p1.creatures.last().cardId).isEqualTo("auto-legionary")
    }

    @Test
    fun `auto legionary used through nexus is only exhausted`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("nexus"); deck(*filler) }
            player2 { artifact("auto-legionary"); inPlay("legatus-raptor"); deck(*filler) }
        }
        s.reap("nexus")
        assertThat(s.p2.artifacts.single().exhausted).isTrue()
        assertThat(s.p2.artifacts.single().cardId).isEqualTo("auto-legionary")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("nexus")
    }

    @Test
    fun `auto legionary is an ordinary artifact again after it was destroyed and replayed`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("legatus-raptor"); inPlay("mooncurser"); inPlay("tantadlin"); artifact("auto-legionary"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.confirms(false)
        s.useAbility("auto-legionary", becomeCreature)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.fight("troll", "auto-legionary")
        assertThat(s.p1.discard).contains("auto-legionary")
        s.endTurn()
        s.chooseHouse(House.SAURIAN)
        s.p1.discard.remove("auto-legionary")
        s.p1.hand.add("auto-legionary")
        s.play("auto-legionary")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        val uses = ActionGenerator(CoreCardLibrary.create()).generate(s.game)
        assertThat(uses.none { it is UseCreatureAction && it.instanceId == s.p1.artifacts.single().instanceId }).isTrue()
        assertThat(s.p1.artifacts.single().type.name).isEqualTo("ARTIFACT")
    }

    // ---- weasand
    private fun weasand() = scenario {
        player1 { house(House.SHADOWS); inPlay("dodger"); inPlay("redlock"); hand("weasand"); deck(*filler) }
        player2 { inPlay("drummernaut"); hand("thorium-plasmate"); deck(*filler) }
    }

    private fun Scenario.deployWeasand() = play("weasand", flank = 1)

    @Test
    fun `weasand pays 2 when a player forges`() {
        val a = weasand()
        a.deployWeasand()
        a.endTurn()
        a.chooseHouse(House.BROBNAR)
        assertThat(a.p1.amber).isEqualTo(0)
        a.endTurn()
        a.chooseHouse(House.SHADOWS)
        assertThat(a.p1.amber).isEqualTo(0)
        val b = weasand()
        b.p2.amber = 6
        b.deployWeasand()
        b.endTurn()
        b.chooseHouse(House.BROBNAR)
        assertThat(b.p1.amber).isEqualTo(2)
        assertThat(b.p2.amber).isEqualTo(0)
        val c = weasand()
        c.p1.amber = 6
        c.deployWeasand()
        c.endTurn()
        c.chooseHouse(House.BROBNAR)
        c.endTurn()
        c.chooseHouse(House.SHADOWS)
        assertThat(c.p1.amber).isEqualTo(2)
        assertThat(c.p2.amber).isEqualTo(0)
    }

    @Test
    fun `weasand is destroyed on a flank at once and after a fight`() {
        val a = weasand()
        a.play("weasand")
        assertThat(a.p1.discard).contains("weasand")
        val b = weasand()
        b.deployWeasand()
        assertThat(b.p1.creatures.map { it.cardId }).contains("weasand")
        b.endTurn()
        b.chooseHouse(House.BROBNAR)
        b.fight("drummernaut", "redlock")
        assertThat(b.p1.discard).contains("redlock", "weasand")
    }

    @Test
    fun `weasand is destroyed even when warded`() {
        val s = weasand()
        s.deployWeasand()
        s.p1.creature("weasand").ward = true
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.fight("drummernaut", "redlock")
        assertThat(s.p1.discard).contains("redlock", "weasand")
    }

    @Test
    fun `weasand is destroyed when a move leaves it on a flank`() {
        val s = weasand()
        s.deployWeasand()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("dodger", "weasand")
        s.confirms(false)
        s.play("thorium-plasmate")
        assertThat(s.p1.discard).contains("weasand")
        assertThat(s.p1.creature("dodger").damage).isEqualTo(2)
    }

    @Test
    fun `weasand is destroyed even with armageddon cloak`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("lamindra"); inPlay("redlock"); hand("weasand"); deck(*filler) }
            player2 { inPlay("bulwark"); hand("armageddon-cloak"); deck(*filler) }
        }
        s.deployWeasand()
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        s.play("armageddon-cloak", target = s.p1.creature("weasand").instanceId)
        s.fight("bulwark", "redlock")
        assertThat(s.p1.discard).contains("redlock", "weasand")
        assertThat(s.p2.discard).contains("armageddon-cloak")
    }

    @Test
    fun `weasand is destroyed when taken control of and put on a flank`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("dodger"); inPlay("redlock"); hand("weasand"); deck(*filler) }
            player2 { hand("shooler", "collar-of-subordination"); deck(*filler) }
        }
        s.deployWeasand()
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("shooler")
        s.play("collar-of-subordination", target = s.p1.creature("weasand").instanceId)
        assertThat(s.p1.discard).contains("weasand")
    }

    @Test
    fun `weasand resolves before interdimensional graft`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("dodger"); inPlay("redlock"); hand("weasand"); deck(*filler) }
            player2 { hand("interdimensional-graft"); deck(*filler) }
        }
        s.p1.amber = 9
        s.deployWeasand()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("interdimensional-graft")
        s.endTurn()
        // keyteki's "resolving Weasand before Interdimensional Graft": Weasand's 2A are taken by the Graft too.
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // ---- we-can-all-win
    @Test
    fun `we can all win lowers both players key cost by 2 until the end of the next turn`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("we-can-all-win", "spartasaur", "saurus-rex"); inPlay("lamindra"); deck(*filler) }
            player2 { inPlay("shooler"); deck(*filler) }
        }
        s.p1.amber = 5
        s.p2.amber = 9
        s.play("we-can-all-win")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(5)
        s.chooseHouse(House.DIS)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
        s.chooseHouse(House.STAR_ALLIANCE)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(5)
    }
}
