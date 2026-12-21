package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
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
 * keyteki specs of 03-WC, parity batch 27: Mogghunter, the four Mega creatures, Plasma Nozzle, Wild Spirit, Moor Wolf, Nepeta Gigantica
 * and Toad. */
class WcParityBatch27Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    private fun Scenario.canReap(creature: InPlayCard) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseCreatureAction>().any { it.instanceId == creature.instanceId && it.useType is ReapUse }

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

    private fun Scenario.chooses(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            left.removeFirstOrNull()?.let { listOf(options.indexOf(it)) }
        }
        return offered
    }

    // Mogghunter and Mega Mogghunter

    private fun flankPing(id: String) {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay(id) }
            player2 { inPlay("looter-goblin"); inPlay("nexus"); inPlay("troll") }
        }
        val offered = s.picks("troll")
        s.fight(id, "nexus")
        assertThat(offered.first()).contains("looter-goblin", "troll").doesNotContain("nexus")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("looter-goblin").damage).isEqualTo(0)
    }

    @Test
    fun `mogghunter deals 2 to a flank creature`() = flankPing("mogghunter")

    @Test
    fun `mega mogghunter deals 2 to a flank creature`() = flankPing("mega-mogghunter")

    // Mega Groke

    @Test
    fun `mega groke makes the opponent lose 1 after a fight`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("mega-groke") }
            player2 { amber(2); inPlay("nexus"); inPlay("bad-penny"); inPlay("tolas") }
        }
        s.fight("mega-groke", "nexus")
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // Mega Gron Nine-Toes

    @Test
    fun `mega gron nine-toes gets 4 power while damaged`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("mega-gron-nine-toes"); hand("ballcano") } }
        val base = s.p1.creature("mega-gron-nine-toes").power
        s.play("ballcano")
        assertThat(s.p1.creature("mega-gron-nine-toes").damage).isEqualTo(4)
        assertThat(s.p1.creature("mega-gron-nine-toes").power).isEqualTo(base + 4)
    }

    // Mega Narp

    @Test
    fun `mega narp stops its neighbors from reaping`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("mega-narp"); inPlay("drummernaut") }
            player2 { amber(7) }
        }
        s.reap("mega-narp")
        assertThat(s.p1.amber).isEqualTo(1)
        val reapers = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>()
            .filter { it.useType == ReapUse }.map { a -> s.p1.creatures.first { it.instanceId == a.instanceId }.cardId }
        assertThat(reapers).doesNotContain("troll", "drummernaut")
    }

    // Plasma Nozzle

    @Test
    fun `plasma nozzle deals 2 with 2 splash before the fight`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); inPlay("mother"); inPlay("tactical-officer-moon"); hand("plasma-nozzle") }
            player2 { inPlay("nexus"); inPlay("sequis"); inPlay("abond-the-armorsmith") }
        }
        s.play("plasma-nozzle", target = s.p1.creature("lieutenant-khrkhar").instanceId)
        s.fight("lieutenant-khrkhar", "sequis")
        assertThat(s.p2.creature("nexus").damage).isEqualTo(1)
        assertThat(s.p2.creature("abond-the-armorsmith").damage).isEqualTo(2)
        assertThat(s.p1.creature("lieutenant-khrkhar").damage).isEqualTo(4)
        assertThat(s.p2.discard).contains("sequis")
    }

    // Wild Spirit

    @Test
    fun `wild spirit captures 1 on a reap`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("wild-spirit"); inPlay("flaxia") }
            player2 { amber(3); inPlay("dexus"); inPlay("brain-eater") }
        }
        s.p1.amber = 3
        s.play("wild-spirit", target = s.p1.creature("flaxia").instanceId)
        s.reap("flaxia")
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // Moor Wolf

    @Test
    fun `moor wolf readies each other wolf`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("mighty-tiger"); inPlay("dextre"); inPlay("moor-wolf"); hand("moor-wolf", "nocturnal-maneuver") }
            player2 { inPlay("moor-wolf") }
        }
        s.reap("moor-wolf")
        val first = s.p1.creature("moor-wolf")
        val theirs = s.p2.creature("moor-wolf")
        assertThat(first.exhausted).isTrue()
        theirs.exhausted = true
        s.play("moor-wolf")
        assertThat(first.exhausted).isFalse()
        assertThat(theirs.exhausted).isFalse()
        assertThat(s.p1.creatures.filter { it.cardId == "moor-wolf" && it !== first }.single().exhausted).isTrue()
    }

    // Nepeta Gigantica

    @Test
    fun `nepeta gigantica stuns a creature of power 5 or a giant, either side`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("nepeta-gigantica"); listOf("tantadlin", "dextre", "moor-wolf", "brammo").forEach { inPlay(it) } }
            player2 { inPlay("drummernaut") }
        }
        val offered = s.picks("tantadlin")
        s.action("nepeta-gigantica")
        assertThat(offered.first()).contains("tantadlin", "drummernaut", "brammo").doesNotContain("moor-wolf", "dextre")
        assertThat(s.p1.creature("tantadlin").stun).isTrue()
    }

    // Toad

    @Test
    fun `toad cannot reap`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("toad") }
            player2 { inPlay("nexus") }
        }
        s.chooseHouse(House.UNTAMED)
        val uses = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>().map { it.useType }
        assertThat(uses).isNotEmpty().doesNotContain(ReapUse)
    }
}
