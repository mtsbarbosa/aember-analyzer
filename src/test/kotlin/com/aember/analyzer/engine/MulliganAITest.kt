package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.MulliganEvaluator
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MulliganAITest {

    private val library = CoreCardLibrary.create()
    private val evaluator = MulliganEvaluator(library, WipeValuation(library, AISettings.DEFAULT))

    // A plain Shadows/Untamed/Dis deck: bodies and amber pips.
    private val deck = List(4) { listOf("urchin", "silvertooth", "dodger", "dew-faerie", "dust-pixie", "hunting-witch", "dust-imp", "pit-demon") }.flatten()

    @Test
    fun `a split hand of dead opening cards is thrown back`() {
        val hand = listOf("gateway-to-dis", "key-charge", "shadow-of-dis", "lost-in-the-woods", "ammonia-clouds", "key-of-darkness")
        val v = evaluator.evaluate(hand, deck, margin = 0.0, seed = 1)
        assertThat(v.mulligan).isTrue()
        assertThat(v.handScore).isLessThan(v.expected)
    }

    @Test
    fun `a hand that plays a full house is kept`() {
        val hand = listOf("urchin", "silvertooth", "dodger", "silvertooth", "dew-faerie", "dust-pixie")
        assertThat(evaluator.evaluate(hand, deck, margin = 0.0, seed = 1).mulligan).isFalse()
    }

    @Test
    fun `best house weighs more than a spread`() {
        val focused = listOf("urchin", "silvertooth", "dodger")
        val spread = listOf("urchin", "dew-faerie", "dust-imp")
        assertThat(evaluator.handScore(focused)).isGreaterThan(evaluator.handScore(spread))
    }

    @Test
    fun `dead cards stacked in one house still count for cycling`() {
        // Five Dis cards, two of them dead in an opening, beat a spread of live cards.
        val stacked = listOf("gateway-to-dis", "key-of-darkness", "dust-imp", "pit-demon", "dust-imp")
        val spread = listOf("dust-imp", "urchin", "dew-faerie", "pit-demon", "silvertooth")
        assertThat(evaluator.handScore(stacked)).isGreaterThan(evaluator.handScore(spread))
    }
}
