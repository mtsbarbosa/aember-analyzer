package com.aember.analyzer.ai

import com.aember.analyzer.domain.ai.tactical.format
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import kotlin.math.abs

/**
 * `format` writes the rationale scores, so its text must stay exactly `String.format("%.2f", value)`:
 * a mismatch would look like an AI behaviour change in every log. It also memoizes per raw bits
 * (batch 151's profile had the near-tie `String.format` fallback at ~4% of compute samples); the
 * memo must be invisible: same bits in, same text out, every time.
 */
class FormatTextTest {

    @Test
    fun `the text is String format's text for ordinary values`() {
        val values = listOf(0.0, -0.0, 1.0, -1.0, 0.5, 0.005, 1.005, 2.675, 1.245, 1.255,
            0.125, -0.125, 3.14159, -3.14159, 12.345, 99.999, -99.995, 0.001, 0.004999)
        values.forEach { v ->
            assertThat(format(v)).isEqualTo(String.format("%.2f", v))
        }
    }

    @Test
    fun `the text is String format's text across a random sweep`() {
        val rng = java.util.Random(12345)
        repeat(20000) {
            val v = when (it % 4) {
                0 -> rng.nextDouble() * 40 - 20          // the score range
                1 -> rng.nextDouble()                     // fractions, many near ties
                2 -> rng.nextDouble() * 1e6               // large
                else -> (rng.nextLong() % 100000).toDouble() / 1000.0
            }
            val fast = format(v)
            val reference = String.format("%.2f", v)
            assertThat(fast).isEqualTo(reference)
        }
    }

    @Test
    fun `special doubles keep their text and never collide in the memo`() {
        assertThat(format(Double.NaN)).isEqualTo(String.format("%.2f", Double.NaN))
        assertThat(format(Double.POSITIVE_INFINITY)).isEqualTo(String.format("%.2f", Double.POSITIVE_INFINITY))
        assertThat(format(Double.NEGATIVE_INFINITY)).isEqualTo(String.format("%.2f", Double.NEGATIVE_INFINITY))
        // 0.0 and -0.0 differ in text and in raw bits: the memo must not mix them.
        assertThat(format(0.0)).isEqualTo("0${decimalSeparator()}00")
        assertThat(format(-0.0)).isEqualTo("-0${decimalSeparator()}00")
        assertThat(format(-0.0)).isEqualTo(String.format("%.2f", -0.0))
        assertThat(format(0.0)).isEqualTo(String.format("%.2f", 0.0))
    }

    @Test
    fun `the memo returns the same text on repeated reads`() {
        val rng = java.util.Random(7)
        val values = List(200) { rng.nextDouble() * 30 - 15 }
        val first = values.map { format(it) }
        // A second pass over the same values goes through the memo.
        repeat(3) {
            values.forEachIndexed { i, v -> assertThat(format(v)).isEqualTo(first[i]) }
        }
        // And the memo agrees with a fresh computation of the same values.
        values.forEach { v -> assertThat(format(v)).isEqualTo(String.format("%.2f", v)) }
    }

    private fun decimalSeparator(): Char =
        java.text.DecimalFormatSymbols.getInstance(java.util.Locale.getDefault(java.util.Locale.Category.FORMAT))
            .decimalSeparator
}
