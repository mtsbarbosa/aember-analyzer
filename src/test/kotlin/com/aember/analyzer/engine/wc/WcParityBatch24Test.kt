package com.aember.analyzer.engine.wc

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
 * keyteki specs of 03-WC, parity batch 24: Nogi Smartfist, Operations Officer Yshi, Primus Unguis, Special Agent Fingers,
 * Techivore Pulpate, Terrordactyl, Academy Training, Barn Razing, Crash Muldoon and Doctor Driscoll.
 */
class WcParityBatch24Test {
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

    // Nogi Smartfist

    @Test
    fun `nogi smartfist draws 2 cards and discards 2 when it fights`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("nogi-smartfist"); deck(*filler) }
            player2 { inPlay("duskwitch"); hand("foggify") }
        }
        s.fight("nogi-smartfist", "duskwitch")
        assertThat(s.p1.discard).hasSize(2)
        assertThat(s.p1.hand).isEmpty()
    }

    // LATER-SET: the second Nogi Smartfist spec needs Hazard Zerp (random discard with a Scrap ability), see docs/fidelity/wc-later-set-notes.md

    // Operations Officer Yshi

    private fun yshi() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); inPlay("operations-officer-yshi"); inPlay("sensor-chief-garcia") }
        player2 { amber(4); inPlay("mighty-tiger"); inPlay("snufflegator"); inPlay("dust-pixie") }
    }

    @Test
    fun `yshi grants its neighbors reap capture 1`() {
        val s = yshi()
        s.reap("lieutenant-khrkhar")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(3)
        assertThat(s.p1.creature("lieutenant-khrkhar").capturedAmber).isEqualTo(1)
        s.reap("sensor-chief-garcia")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.creature("sensor-chief-garcia").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `yshi grants its neighbors fight capture 1`() {
        val s = yshi()
        s.fight("lieutenant-khrkhar", "dust-pixie")
        assertThat(s.p2.amber).isEqualTo(3)
        assertThat(s.p1.creature("lieutenant-khrkhar").capturedAmber).isEqualTo(1)
    }

    // Primus Unguis

    @Test
    fun `primus unguis exalts after a reap`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("primus-unguis"); inPlay("questor-jarta") }; player2 { inPlay("troll") } }
        s.reap("primus-unguis")
        assertThat(s.p1.creature("primus-unguis").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `primus unguis gives friendly creatures 2 power per amber on itself`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("primus-unguis", capturedAmber = 3); inPlay("questor-jarta", capturedAmber = 2) }
            player2 { inPlay("troll", capturedAmber = 1) }
        }
        s.reap("primus-unguis")
        assertThat(s.p1.creature("primus-unguis").capturedAmber).isEqualTo(4)
        assertThat(s.p1.creature("primus-unguis").power).isEqualTo(13)
        assertThat(s.p1.creature("questor-jarta").power).isEqualTo(11)
        assertThat(s.p2.creature("troll").power).isEqualTo(8)
    }

    // Special Agent Fingers

    @Test
    fun `special agent fingers steals 1 amber`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("special-agent-fingers") }; player2 { amber(3) } }
        s.action("special-agent-fingers")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `special agent fingers steals nothing from an empty bank`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("special-agent-fingers") }; player2 { amber(0) } }
        s.action("special-agent-fingers")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    // Techivore Pulpate

    private fun techivore(): Scenario = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("techivore-pulpate"); artifact("memory-chip"); artifact("skeleton-key")
            hand("yantzee-gang", "dextre", "doc-bookton"); deck(*filler)
        }
        player2 { artifact("speed-sigil"); hand("nexus", "snufflegator", "inka-the-spider"); deck(*filler) }
    }

    @Test
    fun `techivore pulpate leaves artifacts of other houses`() {
        val s = techivore()
        assertThat(s.p1.artifacts.map { it.cardId }).contains("memory-chip")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactlyInAnyOrder("memory-chip", "skeleton-key")
        assertThat(s.p2.artifacts.map { it.cardId }).containsExactly("speed-sigil")
    }

    @Test
    fun `techivore pulpate destroys the artifacts of the called house`() {
        val s = techivore()
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.p2.artifacts).isEmpty()
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("memory-chip")
        assertThat(s.p2.discard).contains("speed-sigil")
        assertThat(s.p1.discard).contains("skeleton-key")
    }

    // Terrordactyl

    @Test
    fun `terrordactyl enters play stunned`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("terrordactyl") }; player2 { inPlay("redlock"); inPlay("krump") } }
        s.play("terrordactyl")
        assertThat(s.p1.creature("terrordactyl").stun).isTrue()
    }

    @Test
    fun `terrordactyl deals 4 to the defender and each neighbor`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("terrordactyl") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("groggins") }
        }
        s.fight("terrordactyl", "krump")
        assertThat(s.p1.creature("terrordactyl").damage).isEqualTo(6)
        assertThat(s.p2.creature("krump").damage).isEqualTo(4)
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
        assertThat(s.p2.creature("groggins").damage).isEqualTo(4)
    }

    // Academy Training

    private fun academy() = scenario {
        player1 { house(House.LOGOS); inPlay("eyegor"); inPlay("rustgnawer"); hand("academy-training"); deck(*filler) }
        player2 { amber(4); inPlay("archimedes"); hand("urchin", "dextre", "harland-mindlock"); deck(*filler) }
    }

    @Test
    fun `academy training makes the creature Logos and not its own house`() {
        val s = academy()
        s.play("academy-training", target = s.p1.creature("rustgnawer").instanceId)
        s.reap("rustgnawer")
        assertThat(s.p1.amber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        assertThat(s.canReap(s.p1.creature("rustgnawer"))).isFalse()
    }

    @Test
    fun `academy training adds a draw to the reap`() {
        val s = academy()
        s.play("academy-training", target = s.p1.creature("rustgnawer").instanceId)
        val hand = s.p1.hand.size
        s.reap("rustgnawer")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
    }

    @Test
    fun `academy training is not Logos once the opponent takes control`() {
        val s = academy()
        s.play("academy-training", target = s.p1.creature("rustgnawer").instanceId)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("harland-mindlock", target = s.p1.creature("rustgnawer").instanceId)
        val taken = s.p2.creature("rustgnawer")
        taken.exhausted = false
        assertThat(s.canReap(taken)).isFalse()
    }

    // Barn Razing

    private fun barn() = scenario {
        player1 {
            amber(0); house(House.BROBNAR); hand("barn-razing")
            inPlay("ganger-chieftain"); inPlay("brammo"); inPlay("troll"); inPlay("shorty"); discard("tocsin", "batdrone")
        }
        player2 { amber(4); inPlay("duskwitch"); inPlay("dew-faerie"); inPlay("kindrith-longshot"); inPlay("briar-grubbling"); discard("flaxia", "nexus") }
    }

    @Test
    fun `barn razing makes the opponent lose 1 amber per friendly fight`() {
        val s = barn()
        s.p1.amber = 4
        s.play("barn-razing")
        s.fight("ganger-chieftain", "duskwitch")
        assertThat(s.p2.amber).isEqualTo(3)
        s.fight("troll", "dew-faerie")
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `barn razing counts a fight where assault kills the defender`() {
        val s = barn()
        s.play("barn-razing")
        s.fight("shorty", "duskwitch")
        assertThat(s.p2.amber).isEqualTo(3)
        s.fight("troll", "dew-faerie")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `barn razing counts a fight where the attacker dies of hazardous`() {
        val s = barn()
        s.play("barn-razing")
        s.fight("brammo", "briar-grubbling")
        assertThat(s.p2.amber).isEqualTo(3)
        s.fight("troll", "dew-faerie")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // Crash Muldoon

    @Test
    fun `crash muldoon enters play ready`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("crash-muldoon") }; player2 { inPlay("batdrone"); inPlay("dextre") } }
        s.play("crash-muldoon")
        s.reap("crash-muldoon")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `crash muldoon uses a neighboring non Star Alliance creature`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("mother"); inPlay("crash-muldoon"); inPlay("lieutenant-khrkhar") }
            player2 { inPlay("batdrone"); inPlay("dextre") }
        }
        val offered = s.picks("mother")
        s.game.cardChooser = { _, options -> listOf(options.indexOf("reap")) }
        s.action("crash-muldoon")
        assertThat(offered.flatten()).contains("mother").doesNotContain("lieutenant-khrkhar")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `crash muldoon cannot use a Star Alliance neighbor`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("crash-muldoon"); inPlay("lieutenant-khrkhar") }
            player2 { inPlay("batdrone"); inPlay("dextre") }
        }
        s.action("crash-muldoon")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.creature("lieutenant-khrkhar").exhausted).isFalse()
    }

    // Doctor Driscoll

    private fun driscoll(): Scenario {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("doctor-driscoll"); inPlay("crash-muldoon") }
            player2 { inPlay("dust-pixie"); inPlay("flaxia") }
        }
        return s
    }

    @Test
    fun `doctor driscoll gains nothing when an undamaged creature is chosen`() {
        val s = driscoll()
        s.fight("crash-muldoon", "dust-pixie")
        s.picks("doctor-driscoll")
        s.action("doctor-driscoll")
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `doctor driscoll gains 1 when only 1 damage can be healed`() {
        val s = driscoll()
        s.fight("crash-muldoon", "dust-pixie")
        s.picks("crash-muldoon")
        s.action("doctor-driscoll")
        assertThat(s.p1.creature("crash-muldoon").damage).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `doctor driscoll gains 2 when 2 damage is healed`() {
        val s = driscoll()
        s.fight("crash-muldoon", "flaxia")
        s.picks("flaxia")
        s.action("doctor-driscoll")
        assertThat(s.p2.creature("flaxia").damage).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }
}
