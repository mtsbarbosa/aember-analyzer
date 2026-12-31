package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Targets keyteki prompts for that card scripts used to choose by printed power. */
class TargetPickAITest {

    private val library = CoreCardLibrary.create()

    private fun Scenario.withAI(overrides: String = ""): Scenario {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        game.damageTargetChooser = { p, options, amount, optional -> ai.chooseDamageTarget(game, p, options, amount, optional) }
        game.enemyTargetChooser = { p, options, purpose -> ai.chooseEnemyTarget(game, p, options, purpose) }
        game.discardArchiveChooser = { p, options -> ai.chooseDiscardArchive(game, p, options) }
        return this
    }

    private fun bombardment() = scenario {
        player1 {
            house(House.MARS)
            hand("orbital-bombardment", "mindworm", "collector-worm")
        }
        player2 {
            inPlay("tantadlin"); inPlay("dharna"); inPlay("dust-pixie")
        }
    }

    @Test
    fun `Orbital Bombardment moves on once a creature has lethal damage`() {
        val scenario = bombardment().withAI()

        scenario.play("orbital-bombardment")

        // Two hits of 2: the pixie and Dharna (power 1 and 2) die, instead of 4 damage on the power-9 Tantadlin.
        assertThat(scenario.p2.creatures.map { it.cardId }).containsExactly("tantadlin")
    }

    @Test
    fun `the old pick stays with the switch off`() {
        val scenario = bombardment().withAI("damageTargetSmart=false")

        scenario.play("orbital-bombardment")

        assertThat(scenario.p2.creatures.single { it.cardId == "tantadlin" }.damage).isEqualTo(4)
        assertThat(scenario.p2.creatures).hasSize(3)
    }

    @Test
    fun `Yxilo Bolter shoots what it can kill and purges it`() {
        val scenario = scenario {
            player1 {
                house(House.MARS)
                inPlay("yxilo-bolter")
            }
            player2 {
                inPlay("tantadlin"); inPlay("dharna")
            }
        }.withAI()

        scenario.reap("yxilo-bolter")

        assertThat(scenario.p2.purged).containsExactly("dharna")
    }

    private fun proliferator() = scenario {
        player1 {
            house(House.MARS)
            inPlay("glyxl-proliferator")
            discard("yxilx-dominator", "martian-generosity")
            deck("key-abduction")
        }
        player2 { }
    }

    @Test
    fun `Glyxl Proliferator archives the missing half of the combo`() {
        val scenario = proliferator().withAI()

        scenario.reap("glyxl-proliferator")

        assertThat(scenario.p1.archives).containsExactly("martian-generosity")
    }

    @Test
    fun `Neutron Shark may destroy an artifact while the enemy has a creature`() {
        val scenario = scenario {
            player1 {
                house(House.LOGOS)
                hand("neutron-shark")
                deck("library-access", "library-access")
            }
            player2 {
                inPlay("dust-pixie"); artifact("gauntlet-of-command")
            }
        }.withAI()

        scenario.play("neutron-shark")

        assertThat(scenario.p2.artifacts).isEmpty()
        assertThat(scenario.p2.creatures.map { it.cardId }).containsExactly("dust-pixie")
    }
}
