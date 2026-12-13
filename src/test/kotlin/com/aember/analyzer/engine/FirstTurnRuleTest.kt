package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki SetupPhase.firstPlayerEffects: the first player plays or discards one card on their first turn. */
class FirstTurnRuleTest {

    private val library = CoreCardLibrary.create()

    @Test
    fun `after one card the first player can neither play nor discard`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("urchin", "silvertooth", "dodger") }
            player2 { house(House.DIS) }
        }
        s.game.firstTurnRule = true
        s.p1.activeHouse = House.SHADOWS
        val before = ActionGenerator(library).generate(s.game)
        assertThat(before.filterIsInstance<PlayCardAction>()).isNotEmpty()
        s.run { play("silvertooth") }
        val after = ActionGenerator(library).generate(s.game)
        assertThat(after.filterIsInstance<PlayCardAction>()).isEmpty()
        assertThat(after.filterIsInstance<DiscardAction>()).isEmpty()
        // Uses stay legal: Silvertooth entered ready and may still reap.
        assertThat(after.filterIsInstance<UseCreatureAction>()).isNotEmpty()
    }

    @Test
    fun `the rule ends with the first main phase`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("urchin", "silvertooth") }
            player2 { house(House.DIS) }
        }
        s.game.firstTurnRule = true
        s.run { play("silvertooth"); endTurn() }
        assertThat(s.game.firstTurnRule).isFalse()
    }
}
