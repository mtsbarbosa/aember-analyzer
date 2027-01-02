package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.domain.ai.tactical.play.AbductionRules
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** With 6 amber and 14 cards to draw, only Martian Generosity makes the Abduction in hand forge. */
class AbductionRulesTest {

    private fun combo(amber: Int = 6, me: PlayerSpec.() -> Unit = {}): Scenario =
        board(House.MARS, me = {
            hand("martian-generosity", "key-abduction", "punch")
            deck(*Array(14) { "troll" })
            me()
        }).also { it.p1.amber = amber }

    @Test
    fun `Generosity goes first when it makes the Abduction forge`() {
        val adjust = combo().judge(AbductionRules.generosityFirst, "martian-generosity")!!

        assertThat(adjust.delta).isPositive()
        assertThat(adjust.note).isEqualTo("generositySetsUpAbduction")
    }

    @Test
    fun `it waits for the Mars creatures that can still reap`() {
        val adjust = combo { inPlay("ulyq-megamouth") }
            .judge(AbductionRules.generosityFirst, "martian-generosity")!!

        assertThat(adjust.delta).isNegative()
        assertThat(adjust.note).isEqualTo("generosityAfterReaps")
    }

    @Test
    fun `the Abduction waits for Generosity`() {
        assertThat(combo().judge(AbductionRules.abductionWaitsForGenerosity, "key-abduction")!!.delta).isNegative()
        assertThat(combo(amber = 0).judge(AbductionRules.abductionWaitsForGenerosity, "key-abduction")).isNull()
    }

    @Test
    fun `other non-creature cards stay in hand for the discount`() {
        val s = combo()

        assertThat(s.judge(AbductionRules.keepsHandForAbduction, "punch")!!.delta).isNegative()
        assertThat(s.judge(AbductionRules.keepsHandForAbduction, "troll")).isNull()
        assertThat(s.judge(AbductionRules.keepsHandForAbduction, "key-abduction")).isNull()
        assertThat(combo(amber = 0).judge(AbductionRules.keepsHandForAbduction, "punch")).isNull()
    }
}
