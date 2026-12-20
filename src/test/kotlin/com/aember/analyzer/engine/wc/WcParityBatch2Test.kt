package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC`, parity batch 2. Tachyon Manifold's extra-turn cases are BLOCKED. */
class WcParityBatch2Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()
    private fun Scenario.playable() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<PlayCardAction>().map { it.cardId }

    // sensor-chief-garcia
    @Test
    fun `garcia played makes the next opponent forge cost two more`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); amber(6); hand("sensor-chief-garcia"); inPlay("armsmaster-molina"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        s.play("sensor-chief-garcia")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `garcia does not stop a forge in the round it was played`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); amber(6); hand("sensor-chief-garcia"); inPlay("armsmaster-molina"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        s.fight("armsmaster-molina", "dust-pixie")
        assertThat(ForgeRules.keyCost(CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(6)
    }

    @Test
    fun `garcia reaping and fighting both stop the forge`() {
        val reap = scenario { player1 { house(House.STAR_ALLIANCE); amber(0); inPlay("sensor-chief-garcia"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        reap.reap("sensor-chief-garcia")
        assertThat(reap.p1.amber).isEqualTo(1)
        reap.endTurn()
        assertThat(reap.p2.keys).isEqualTo(0)
        assertThat(reap.p2.amber).isEqualTo(6)
        val fight = scenario { player1 { house(House.STAR_ALLIANCE); amber(0); inPlay("sensor-chief-garcia"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        fight.fight("sensor-chief-garcia", "dust-pixie")
        fight.endTurn()
        assertThat(fight.p2.keys).isEqualTo(0)
    }

    // subtle-chain
    @Test
    fun `subtle chain makes both players discard a random card`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("a-vinda"); inPlay("mooncurser"); hand("subtle-chain", "lamindra", "lamindra", "lamindra", "lamindra", "lamindra") }
            player2 { inPlay("krump"); hand("troll", "groggins", "groggins", "groggins", "groggins", "groggins") }
        }
        s.play("subtle-chain")
        assertThat(s.p1.hand).hasSize(5)
        assertThat(s.p2.hand).hasSize(5)
    }

    // impspector
    @Test
    fun `impspector purges a random card from the opponent's hand when destroyed`() {
        val s = scenario { player1 { house(House.DIS); inPlay("impspector") }; player2 { hand("mind-barb"); inPlay("mother") } }
        s.fight("impspector", "mother")
        assertThat(s.p2.purged).contains("mind-barb")
    }

    @Test
    fun `impspector with an empty opposing hand purges nothing`() {
        val s = scenario { player1 { house(House.DIS); inPlay("impspector") }; player2 { inPlay("mother") } }
        s.fight("impspector", "mother")
        assertThat(s.p2.purged).isEmpty()
    }

    // rotgrub
    @Test
    fun `rotgrub makes the opponent lose one amber when played`() {
        val s = scenario { player1 { house(House.DIS); hand("rotgrub"); discard("tocsin", "batdrone") }; player2 { amber(2); hand("mighty-tiger", "snufflegator") } }
        s.play("rotgrub")
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `rotgrub archives itself when it reaps`() {
        val s = scenario { player1 { house(House.DIS); inPlay("rotgrub") }; player2 { amber(2) } }
        s.reap("rotgrub")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.archives).contains("rotgrub")
        assertThat(s.p1.creatures).isEmpty()
    }

    // sanitation-engineer
    @Test
    fun `sanitation engineer discards a card when it reaps`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("sanitation-engineer"); inPlay("old-yurk"); hand("soulkeeper") }; player2 { inPlay("nexus"); inPlay("troll"); inPlay("dodger") } }
        s.reap("sanitation-engineer")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.discard).contains("soulkeeper")
    }

    // quant
    @Test
    fun `quant lets a non-Logos action but not a creature be played`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("quant"); inPlay("troll"); hand("anger", "wild-wormhole", "shadow-self"); deck(*filler) }; player2 { inPlay("lamindra"); deck(*filler) } }
        s.reap("quant")
        val ok = s.playable()
        assertThat(ok).contains("anger")
        assertThat(ok).doesNotContain("shadow-self")
    }

    // stealth-mode
    @Test
    fun `stealth mode stops actions but not other cards on the opponent's next turn`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("stealth-mode"); deck(*filler) }; player2 { inPlay("dust-pixie"); hand("virtuous-works", "sequis", "gorm-of-omm", "shoulder-armor"); deck(*filler) } }
        s.play("stealth-mode")
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        val ok = s.playable()
        assertThat(ok).contains("sequis", "gorm-of-omm", "shoulder-armor")
        assertThat(ok).doesNotContain("virtuous-works")
    }
}
