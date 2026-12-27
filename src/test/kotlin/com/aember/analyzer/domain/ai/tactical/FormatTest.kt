package com.aember.analyzer.domain.ai.tactical

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FormatTest {

    private fun check(value: Double) = assertThat(format(value)).describedAs("$value").isEqualTo(String.format("%.2f", value))

    @Test
    fun `scores are written as Java writes them`() {
        listOf(0.0, -0.0, 0.005, -0.001, 0.125, 1.005, 2.675, 99.999, -3.4, 1e13, Double.NaN, Double.POSITIVE_INFINITY).forEach(::check)
        (-20_000..20_000).forEach { check(it / 1000.0); check(it / 997.0); check(it * 0.05 + 0.005) }
        val random = java.util.Random(7)
        repeat(100_000) { check((random.nextDouble() - 0.5) * 50) }
    }
}
