package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.engine.SeededIdGenerator
import com.aember.analyzer.domain.engine.action.ActionExecutor
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class AbductionComboAITest {

    private val library = CoreCardLibrary.create()

    private fun settings(overrides: String) =
        AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) }

    /** The AI plays out the rest of the turn; returns the cards in the order it played them. */
    private fun Scenario.aiTurn(overrides: String = ""): List<String> {
        if (p1.activeHouse == null) chooseHouse(p1.deck.houses.first())
        val ai = TacticalAI(library, settings(overrides))
        val executor = ActionExecutor(library, SeededIdGenerator(2L))
        game.playBridge = executor
        val generator = ActionGenerator(library)
        for (step in 1..40) {
            val action = ai.choose(game, generator.generate(game))
            executor.execute(game, action)
            if (action is EndTurnAction) break
        }
        return game.log.map { it.message }.filter { it.startsWith("Player 1 plays ") }
            .map { it.removePrefix("Player 1 plays ") }
    }

    private val filler = Array(20) { "dust-pixie" }

    private fun comboTurn(vararg hand: String) = scenario {
        player1 {
            house(House.MARS)
            amber(5)
            hand(*hand)
            deck(*filler)
        }
        player2 { }
    }

    private fun houseScore(scenario: Scenario, house: House, overrides: String = "") =
        HouseScorer(AiContext(library, settings(overrides))).score(scenario.game, house)

    @Test
    fun `Martian Generosity goes first and both Key Abductions forge`() {
        val scenario = comboTurn("key-abduction", "key-abduction", "martian-generosity", "mindworm", "collector-worm")

        val played = scenario.aiTurn()

        assertThat(played.indexOf("Martian Generosity")).isLessThan(played.indexOf("Key Abduction"))
        assertThat(scenario.p1.keys).isEqualTo(2)
    }

    @Test
    fun `actions wait for the Key Abduction, since each card in hand takes one off its cost`() {
        val scenario = comboTurn("hypnotic-command", "key-abduction", "martian-generosity", "mindworm", "collector-worm")

        val played = scenario.aiTurn()

        assertThat(played.indexOf("Key Abduction")).isLessThan(played.indexOf("Hypnotic Command"))
        assertThat(scenario.p1.keys).isEqualTo(1)
    }

    @Test
    fun `the house that can forge gets the key cheat bonus`() {
        val scenario = comboTurn("key-abduction", "martian-generosity", "mindworm", "collector-worm")

        assertThat(houseScore(scenario, House.MARS).situation).contains("keyCheatForge")
        assertThat(houseScore(scenario, House.MARS, "houseKeyCheatBonus=0").situation).doesNotContain("keyCheatForge")
    }

    @Test
    fun `the archives wait until taking them makes a Key Abduction forge`() {
        fun pickup(amber: Int, overrides: String = ""): Boolean {
            val scenario = scenario {
                player1 {
                    house(House.MARS)
                    amber(amber)
                    hand("key-abduction", "mindworm")
                    archives("martian-generosity", "collector-worm", "hypnotic-command")
                    deck(*filler)
                }
                player2 { }
            }
            scenario.chooseHouse(House.MARS)
            return TacticalAI(library, settings(overrides)).chooseArchivePickup(scenario.game)
        }

        assertThat(pickup(amber = 0)).isFalse()
        assertThat(pickup(amber = 0, overrides = "comboArchiveHold=false")).isTrue()
        assertThat(pickup(amber = 5)).isTrue()
    }

    @Test
    fun `Flaxia waits for the creature that turns its amber on`() {
        val scenario = scenario {
            player1 {
                house(House.UNTAMED)
                hand("flaxia", "dust-pixie")
            }
            player2 { inPlay("urchin") }
        }

        val played = scenario.aiTurn()

        assertThat(played.last()).isEqualTo("Flaxia")
        // Dust Pixie's two bonus icons and Flaxia's two.
        assertThat(scenario.p1.amber).isEqualTo(4)
    }

    @Test
    fun `Soldiers to Flowers is worth more the more of our creatures it purges`() {
        fun note(vararg discarded: String): String {
            val scenario = scenario {
                player1 {
                    house(House.UNTAMED)
                    hand("soldiers-to-flowers")
                    discard(*discarded)
                }
                player2 { }
            }
            scenario.aiTurn()
            return scenario.game.log.joinToString("\n") { it.message }
        }

        assertThat(note()).contains("flowersGain=0")
        assertThat(note("dust-pixie", "dust-pixie", "dust-pixie")).contains("flowersGain=3")
    }

    @Test
    fun `Glimmer takes back the half of the combo we lack, even off house`() {
        fun returned(overrides: String = ""): List<String> {
            val scenario = scenario {
                player1 {
                    house(House.UNTAMED)
                    hand("glimmer", "key-abduction")
                    discard("flaxia", "martian-generosity")
                }
                player2 { }
            }
            val ai = TacticalAI(library, settings(overrides))
            scenario.game.recoverChooser = { p, options -> ai.chooseRecover(scenario.game, p, options) }
            scenario.play("glimmer")
            return scenario.p1.hand.toList()
        }

        assertThat(returned()).contains("martian-generosity")
        assertThat(returned("recoverComboPiece=false")).contains("flaxia")
    }
}
