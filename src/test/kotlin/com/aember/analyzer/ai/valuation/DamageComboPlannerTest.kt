package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Piranha Monkeys (spread) with Save the Pack (destroys each damaged), Poison Wave with Finishing Blow. */
class DamageComboPlannerTest {

    private val context = context()
    private val planner = DamageComboPlanner(context)
    private val wipes = context.settings.wipes

    private fun pack(vararg hand: String) =
        board(House.UNTAMED, me = { hand(*hand) }) { repeat(3) { inPlay("troll") } }

    @Test
    fun `the pack waits for a spread source in hand`() {
        val s = pack("save-the-pack", "piranha-monkeys")
        assertThat(planner.bestNet(s.game, s.p1, "save-the-pack")).isGreaterThan(DamageComboPlanner.MIN_NET)
        assertThat(planner.adjust(s.game, s.p1, "save-the-pack")!!.first).isEqualTo(-wipes.comboWaitPenalty)
        assertThat(planner.firstBonus(s.game, s.p1, "piranha-monkeys")).isEqualTo(wipes.comboPlayBonus)
    }

    @Test
    fun `without a source there is no combo`() {
        val s = pack("save-the-pack")
        assertThat(planner.bestNet(s.game, s.p1, "save-the-pack")).isNull()
        assertThat(planner.adjust(s.game, s.p1, "save-the-pack")).isNull()
        assertThat(planner.firstBonus(s.game, s.p1, "urchin")).isNull()
    }

    @Test
    fun `a single target payoff waits for damage only while nothing is damaged`() {
        val s = board(House.SHADOWS, me = { hand("finishing-blow", "poison-wave") }) { inPlay("troll") }
        assertThat(planner.adjust(s.game, s.p1, "finishing-blow")!!.first).isNegative()
        assertThat(planner.firstBonus(s.game, s.p1, "poison-wave")).isEqualTo(wipes.comboPlayBonus * 0.75)
        s.p2.creatures.single().damage = 1
        assertThat(planner.adjust(s.game, s.p1, "finishing-blow")).isNull()
        assertThat(planner.firstBonus(s.game, s.p1, "poison-wave")).isNull()
    }
}
