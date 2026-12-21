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
 * keyteki specs of 03-WC, parity batch 18: Walls' Blaster, Qincan's Blaster, Universal Keylock, Uncharted
 * Lands, The Floor is Lava, The Fittest, The Big One, Tactical Officer Moon, Spartasaur and Sow Salt.
 */
class WcParityBatch18Test {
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

    // ---- walls--blaster
    private fun walls(vararg friends: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("walls--blaster", "force-field", "explo-rover"); inPlay("techivore-pulpate"); friends.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(2); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
    }

    private fun Scenario.attach(card: String, host: String) = play(card, target = p1.creature(host).instanceId)

    @Test
    fun `walls blaster stuns a creature per upgrade when attached to Chief Engineer Walls`() {
        val a = walls("chief-engineer-walls")
        val offered = a.picks("lamindra")
        a.attach("walls--blaster", "chief-engineer-walls")
        assertThat(offered.single()).containsExactlyInAnyOrder("chief-engineer-walls", "techivore-pulpate", "lamindra", "krump")
        assertThat(a.p2.creature("lamindra").stun).isTrue()
        assertThat(a.p2.creature("krump").stun).isFalse()
        val b = walls("chief-engineer-walls")
        b.attach("force-field", "chief-engineer-walls")
        b.picks("techivore-pulpate", "krump")
        b.attach("walls--blaster", "chief-engineer-walls")
        assertThat(b.p1.creature("techivore-pulpate").stun).isTrue()
        assertThat(b.p2.creature("krump").stun).isTrue()
        assertThat(b.p2.creature("lamindra").stun).isFalse()
    }

    @Test
    fun `walls blaster stuns 3 creatures with Force Field and Explo-Rover as upgrades`() {
        val s = walls("chief-engineer-walls")
        val walls = s.p1.creature("chief-engineer-walls").instanceId
        s.attach("force-field", "chief-engineer-walls")
        s.playUpgrade("explo-rover", walls)
        val offered = s.picks("techivore-pulpate", "krump", "lamindra")
        s.attach("walls--blaster", "chief-engineer-walls")
        assertThat(offered).hasSize(3)
        assertThat(s.p1.creature("techivore-pulpate").stun).isTrue()
        assertThat(s.p2.creature("krump").stun).isTrue()
        assertThat(s.p2.creature("lamindra").stun).isTrue()
    }

    @Test
    fun `walls blaster does nothing on another creature`() {
        val s = walls("chief-engineer-walls")
        s.attach("walls--blaster", "techivore-pulpate")
        assertThat((s.p1.creatures + s.p2.creatures).none { it.stun }).isTrue()
    }

    @Test
    fun `walls blaster can be declined or deal damage on reap and fight`() {
        val a = walls("chief-engineer-walls")
        a.attach("walls--blaster", "techivore-pulpate")
        a.confirms(false)
        a.reap("techivore-pulpate")
        assertThat(a.p2.creatures.sumOf { it.damage }).isEqualTo(0)
        val b = walls("chief-engineer-walls")
        b.attach("walls--blaster", "techivore-pulpate")
        b.confirms(true, false)
        val offered = b.picks("krump")
        b.reap("techivore-pulpate")
        assertThat(offered.single()).containsExactlyInAnyOrder("chief-engineer-walls", "techivore-pulpate", "lamindra", "krump")
        assertThat(b.p2.creature("krump").damage).isEqualTo(2)
        val c = walls("chief-engineer-walls")
        c.attach("walls--blaster", "techivore-pulpate")
        c.confirms(true, false)
        c.picks("krump")
        c.fight("techivore-pulpate", "lamindra")
        assertThat(c.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `walls blaster moves to Chief Engineer Walls and stuns`() {
        for (reap in listOf(true, false)) {
            val s = walls("chief-engineer-walls")
            s.attach("walls--blaster", "techivore-pulpate")
            s.confirms(true, true)
            val offered = s.picks("chief-engineer-walls", "lamindra")
            if (reap) s.reap("techivore-pulpate") else s.fight("techivore-pulpate", "krump")
            assertThat(offered[0]).containsExactly("chief-engineer-walls")
            assertThat(s.p2.creature("lamindra").stun).isTrue()
            assertThat(s.p1.creature("chief-engineer-walls").upgrades).hasSize(1)
            assertThat(s.p1.creature("techivore-pulpate").upgrades).isEmpty()
        }
    }

    @Test
    fun `walls blaster without its officer can only deal damage`() {
        val a = walls()
        a.attach("walls--blaster", "techivore-pulpate")
        a.confirms(true, true)
        a.reap("techivore-pulpate")
        assertThat(a.p1.creature("techivore-pulpate").upgrades).hasSize(1)
        assertThat(a.p2.creatures.sumOf { it.damage }).isEqualTo(0)
    }

    @Test
    fun `walls blaster does not move between officers of the same name`() {
        val s = walls("chief-engineer-walls", "chief-engineer-walls")
        val first = s.p1.creatures.first { it.cardId == "chief-engineer-walls" }
        s.picks("techivore-pulpate")
        s.play("walls--blaster", target = first.instanceId)
        s.confirms(true, true)
        s.reap(first.cardId)
        assertThat(first.upgrades.map { it.cardId }).contains("walls--blaster")
        assertThat(s.p1.creatures.filter { it !== first }.flatMap { it.upgrades }).isEmpty()
    }

    // ---- qincan-s-blaster
    private fun qincan(vararg friends: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("qincan-s-blaster"); inPlay("techivore-pulpate"); friends.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(2); hand("troll"); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `qincan's blaster may archive any creature when attached to Sci Officer Qincan`() {
        val a = qincan("sci-officer-qincan")
        a.confirms(false)
        a.attach("qincan-s-blaster", "sci-officer-qincan")
        assertThat(a.p1.archives).isEmpty()
        val b = qincan("sci-officer-qincan")
        b.confirms(true)
        val offered = b.picks("techivore-pulpate")
        b.attach("qincan-s-blaster", "sci-officer-qincan")
        assertThat(offered.single()).containsExactlyInAnyOrder("sci-officer-qincan", "techivore-pulpate", "lamindra", "krump")
        assertThat(b.p1.archives).contains("techivore-pulpate")
        val c = qincan("sci-officer-qincan")
        c.confirms(true)
        c.picks("krump")
        c.attach("qincan-s-blaster", "sci-officer-qincan")
        assertThat(c.p2.archives).contains("krump")
    }

    @Test
    fun `qincan's blaster archives nothing on another creature and deals damage on reap`() {
        val a = qincan("sci-officer-qincan")
        a.attach("qincan-s-blaster", "techivore-pulpate")
        assertThat(a.p1.archives).isEmpty()
        assertThat(a.p2.archives).isEmpty()
        a.confirms(true, false)
        a.picks("krump")
        a.reap("techivore-pulpate")
        assertThat(a.p2.creature("krump").damage).isEqualTo(2)
    }

    // ---- universal-keylock
    private fun keylock(mine: Int, theirs: Int) = scenario {
        player1 { house(House.LOGOS); artifact("universal-keylock"); deck(*filler) }
        player2 { hand("mother"); deck(*filler) }
    }.also { it.p1.amber = mine; it.p2.amber = theirs }

    @Test
    fun `universal keylock raises the key cost by 3 for both players until a key is forged`() {
        val lib = CoreCardLibrary.create()
        val a = keylock(9, 6)
        assertThat(ForgeRules.keyCost(lib, a.game, a.p1)).isEqualTo(9)
        assertThat(ForgeRules.keyCost(lib, a.game, a.p2)).isEqualTo(9)
        a.endTurn()
        assertThat(a.p2.keys).isEqualTo(0)
        a.chooseHouse(House.LOGOS)
        a.endTurn()
        assertThat(a.p1.keys).isEqualTo(1)
        assertThat(a.p1.amber).isEqualTo(0)
        assertThat(a.p1.artifacts).isEmpty()
        assertThat(ForgeRules.keyCost(lib, a.game, a.p1)).isEqualTo(6)
        assertThat(ForgeRules.keyCost(lib, a.game, a.p2)).isEqualTo(6)
        val b = keylock(6, 9)
        b.endTurn()
        assertThat(b.p2.keys).isEqualTo(1)
        assertThat(b.p2.amber).isEqualTo(0)
        b.chooseHouse(House.LOGOS)
        assertThat(b.p1.artifacts).isEmpty()
        assertThat(ForgeRules.keyCost(lib, b.game, b.p1)).isEqualTo(6)
    }

    // ---- uncharted-lands
    private fun lands() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); inPlay("explo-rover"); inPlay("mother"); hand("uncharted-lands"); deck(*filler) }
        player2 { amber(3); inPlay("urchin"); inPlay("crash-muldoon"); deck(*filler) }
    }

    @Test
    fun `uncharted lands holds 6 amber and pays one per Star Alliance reap`() {
        val s = lands()
        s.play("uncharted-lands")
        val land = s.p1.artifacts.single()
        assertThat(land.capturedAmber).isEqualTo(6)
        s.reap("lieutenant-khrkhar")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(land.capturedAmber).isEqualTo(5)
    }

    @Test
    fun `uncharted lands pays at most the amber it holds`() {
        val s = lands()
        s.play("uncharted-lands")
        val land = s.p1.artifacts.single()
        repeat(6) { i ->
            s.reap("lieutenant-khrkhar")
            assertThat(s.p1.amber).isEqualTo((i + 1) * 2)
            s.p1.creature("lieutenant-khrkhar").exhausted = false
            assertThat(land.capturedAmber).isEqualTo(5 - i)
        }
        s.reap("explo-rover")
        assertThat(s.p1.amber).isEqualTo(13)
        assertThat(land.capturedAmber).isEqualTo(0)
    }

    @Test
    fun `uncharted lands pays the player of the reaping Star Alliance creature`() {
        val s = lands()
        s.play("uncharted-lands")
        val land = s.p1.artifacts.single()
        s.reap("lieutenant-khrkhar")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.reap("urchin")
        assertThat(land.capturedAmber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(4)
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        s.reap("crash-muldoon")
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(land.capturedAmber).isEqualTo(4)
    }

    // ---- the-floor-is-lava
    private fun lava(mine: List<String> = listOf("groke", "ganger-chieftain"), theirs: List<String> = listOf("mother", "troll", "dextre")) = scenario {
        player1 { house(House.BROBNAR); artifact("the-floor-is-lava"); artifact("dominator-bauble"); mine.forEach { inPlay(it) }; hand("igon-the-terrible", "igon-the-green"); deck(*filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }.also { sc -> (sc.p1.creatures + sc.p2.creatures).forEach { it.damage = 0 } } // the setup turn already triggered it once

    @Test
    fun `the floor is lava lets the player pick a friendly and an enemy creature`() {
        val s = lava()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        val offered = s.picks("groke", "dextre")
        s.endTurn()
        assertThat(offered[0]).containsExactlyInAnyOrder("groke", "ganger-chieftain")
        assertThat(offered[1]).containsExactlyInAnyOrder("mother", "troll", "dextre")
        assertThat(s.p1.creature("groke").damage).isEqualTo(1)
        assertThat(s.p2.creature("dextre").damage).isEqualTo(1)
    }

    @Test
    fun `the floor is lava with only one side asks for that side`() {
        val a = lava(mine = emptyList())
        a.endTurn()
        a.chooseHouse(House.LOGOS)
        val offered = a.picks("dextre")
        a.endTurn()
        assertThat(offered.single()).containsExactlyInAnyOrder("mother", "troll", "dextre")
        assertThat(a.p2.creature("dextre").damage).isEqualTo(1)
        val b = lava(theirs = emptyList())
        b.endTurn()
        b.chooseHouse(House.LOGOS)
        val offeredB = b.picks("groke")
        b.endTurn()
        assertThat(offeredB.single()).containsExactlyInAnyOrder("groke", "ganger-chieftain")
        assertThat(b.p1.creature("groke").damage).isEqualTo(1)
    }

    // ---- the-fittest
    @Test
    fun `the fittest gives each friendly creature a power counter`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("rustgnawer"); inPlay("snufflegator"); inPlay("duskwitch"); hand("the-fittest", "dew-faerie"); deck(*filler) }
            player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer"); deck(*filler) }
        }
        s.play("the-fittest")
        assertThat(s.p1.creatures.map { it.powerCounters }).containsOnly(1)
        assertThat(s.p2.creatures.map { it.powerCounters }).containsOnly(0)
    }

    // ---- the-big-one
    @Test
    fun `the big one destroys everything at 10 fuse counters`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("nexus"); artifact("spectral-tunneler"); hand("the-big-one", *Array(10) { "troll" }); deck(*filler) }
            player2 { artifact("the-sting"); hand("urchin"); deck(*filler) }
        }
        s.play("the-big-one")
        val big = s.p1.artifacts.single { it.cardId == "the-big-one" }
        repeat(6) { s.play("troll") }
        assertThat(big.counters["fuse"]).isEqualTo(6)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(big.counters["fuse"]).isEqualTo(7)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        repeat(2) { s.play("troll") }
        assertThat(big.counters["fuse"]).isEqualTo(9)
        assertThat(s.p1.artifacts.map { it.cardId }).contains("the-big-one")
        assertThat(s.p1.creatures.map { it.cardId }).contains("nexus")
        assertThat(s.p1.artifacts.map { it.cardId }).contains("spectral-tunneler")
        assertThat(s.p2.artifacts.map { it.cardId }).contains("the-sting")
        s.play("troll")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.artifacts).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.discard).contains("the-big-one", "nexus", "spectral-tunneler")
    }

    @Test
    fun `the big one ignores a creature played as an upgrade`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("explo-rover", "explo-rover", "explo-rover", "explo-rover"); deck(*filler) }
            player2 { artifact("the-big-one"); deck(*filler) }
        }
        s.play("explo-rover")
        val host = s.p1.creature("explo-rover").instanceId
        repeat(3) { s.playUpgrade("explo-rover", host) }
        assertThat(s.p1.creature("explo-rover").upgrades).hasSize(3)
        assertThat(s.p2.artifacts.single().counters["fuse"] ?: 0).isEqualTo(1)
    }

    // ---- tactical-officer-moon
    private fun moon() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("batdrone"); inPlay("troll"); inPlay("dextre"); inPlay("ganger-chieftain"); artifact("the-warchest"); hand("tactical-officer-moon", "brain-eater"); deck(*filler) }
        player2 { inPlay("sequis"); inPlay("zorg"); inPlay("commander-remiel"); inPlay("mindwarper"); deck(*filler) }
    }

    @Test
    fun `tactical officer moon rearranges the chosen battleline by swaps`() {
        val a = moon()
        a.confirms(false)
        val offered = a.picks("batdrone", "troll")
        a.play("tactical-officer-moon")
        assertThat(offered[0]).containsExactly("batdrone", "troll", "dextre", "ganger-chieftain", "tactical-officer-moon")
        assertThat(a.p1.creatures.map { it.cardId }.take(2)).containsExactly("troll", "batdrone")
        val b = moon()
        b.confirms(true)
        val offeredB = b.picks("sequis", "mindwarper")
        b.play("tactical-officer-moon")
        assertThat(offeredB[0]).containsExactly("sequis", "zorg", "commander-remiel", "mindwarper")
        assertThat(b.p2.creatures.map { it.cardId }).containsExactly("mindwarper", "zorg", "commander-remiel", "sequis")
    }

    @Test
    fun `tactical officer moon may leave the battleline alone`() {
        val s = moon()
        s.play("tactical-officer-moon")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("batdrone", "troll", "dextre", "ganger-chieftain", "tactical-officer-moon")
    }

    // ---- spartasaur
    private fun sparta() = scenario {
        player1 { house(House.SAURIAN); inPlay("spartasaur"); inPlay("dextre"); inPlay("troll"); inPlay("legatus-raptor"); inPlay("rhetor-gallim"); deck(*filler) }
        player2 { inPlay("bad-penny"); inPlay("brain-eater"); deck(*filler) }
    }

    @Test
    fun `spartasaur gains 2 when it fights and destroys non dinosaurs after a friendly creature dies`() {
        val s = sparta()
        s.fight("spartasaur", "bad-penny")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.hand).contains("bad-penny")
        s.fight("rhetor-gallim", "brain-eater")
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("dextre")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactlyInAnyOrder("spartasaur", "legatus-raptor")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `spartasaur ignores a creature that died under the opponent's control`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("spartasaur"); inPlay("legatus-raptor"); inPlay("troll"); hand("exile", "saury-about-that"); deck(*filler) }
            player2 { inPlay("brain-eater"); deck(*filler) }
        }
        s.picks("troll")
        s.confirms(false)
        s.play("exile")
        assertThat(s.p2.creatures.map { it.cardId }).contains("troll")
        s.play("saury-about-that", target = s.p2.creature("troll").instanceId)
        assertThat(s.p1.discard.plus(s.p2.discard)).contains("troll")
        assertThat(s.p2.creatures.map { it.cardId }).contains("brain-eater")
        assertThat(s.p1.creatures.map { it.cardId }).contains("spartasaur", "legatus-raptor")
    }

    // ---- sow-salt
    @Test
    fun `sow salt stops reaping until the start of the next turn`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("sow-salt"); inPlay("tribune-pompitus"); deck(*filler) }
            player2 { inPlay("batdrone"); inPlay("mother"); inPlay("zorg"); deck(*filler) }
        }
        val lib = CoreCardLibrary.create()
        fun reaps(who: PlayerState) = ActionGenerator(lib).generate(s.game).filterIsInstance<UseCreatureAction>().filter { it.useType is com.aember.analyzer.domain.engine.action.ReapUse }.count { a -> who.creatures.any { it.instanceId == a.instanceId } }
        s.play("sow-salt")
        assertThat(reaps(s.p1)).isEqualTo(0)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(reaps(s.p2)).isEqualTo(0)
        s.endTurn()
        s.chooseHouse(House.SAURIAN)
        assertThat(reaps(s.p1)).isEqualTo(1)
    }
}
