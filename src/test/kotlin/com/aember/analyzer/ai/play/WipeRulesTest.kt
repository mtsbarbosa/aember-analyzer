package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.play.WipeRules
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Piranha Monkeys (spread) with Save the Pack (destroys each damaged), Poison Wave with Finishing Blow. */
class WipeRulesTest {

    private val context = context()
    private val rules = WipeRules(AriseValuation(context), DamageComboPlanner(context))
    private val wipes = context.settings.wipes

    private fun pack(vararg hand: String) =
        board(House.UNTAMED, me = { hand(*hand) }) { repeat(3) { inPlay("troll") } }

    @Test
    fun `the pack waits for a spread source in hand`() {
        val s = pack("save-the-pack", "piranha-monkeys")
        val payoff = rules.damageCombo.evaluate(s.weighing(context, "save-the-pack"))!!
        assertThat(payoff.delta).isEqualTo(-wipes.comboWaitPenalty)
        val source = rules.damageCombo.evaluate(s.weighing(context, "piranha-monkeys"))!!
        assertThat(source.delta).isEqualTo(wipes.comboPlayBonus)
    }

    @Test
    fun `without a source the pack does not wait`() {
        val s = pack("save-the-pack")
        assertThat(rules.damageCombo.evaluate(s.weighing(context, "save-the-pack"))).isNull()
    }

    @Test
    fun `a single target payoff waits only while nothing is damaged`() {
        val s = board(House.SHADOWS, me = { hand("finishing-blow", "poison-wave") }) { inPlay("troll") }
        assertThat(rules.damageCombo.evaluate(s.weighing(context, "finishing-blow"))!!.delta).isNegative()
        s.p2.creatures.single().damage = 1
        assertThat(rules.damageCombo.evaluate(s.weighing(context, "finishing-blow"))).isNull()
    }
}
