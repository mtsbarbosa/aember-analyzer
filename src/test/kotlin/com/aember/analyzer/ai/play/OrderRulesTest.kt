package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.play.BonusIconRules
import com.aember.analyzer.domain.ai.tactical.play.ConditionalHoldRule
import com.aember.analyzer.domain.ai.tactical.play.EngineOrderRules
import com.aember.analyzer.domain.ai.tactical.play.EpicQuestRules
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Rules about what goes before what, and what waits. */
class OrderRulesTest {

    private val settings = context().settings

    private fun at(house: House, me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(house, me, opponent)

    @Test
    fun `an off-flank engine goes before the creatures that cover it`() {
        val covered = at(House.LOGOS, me = { hand("titan-librarian", "mother") })
        val alone = at(House.LOGOS, me = { hand("titan-librarian") })

        assertThat(covered.judge(EngineOrderRules.rule, "titan-librarian")!!.delta)
            .isEqualTo(settings.combat.offFlankFirstBonus)
        assertThat(alone.judge(EngineOrderRules.rule, "titan-librarian")).isNull()
    }

    @Test
    fun `creatures of the house go down before the draw reap`() {
        val s = at(House.LOGOS, me = { inPlay("professor-sutterkin"); hand("mother") })

        assertThat(s.judge(EngineOrderRules.rule, "mother")!!.note).startsWith("beforeDrawReap")
    }

    @Test
    fun `Flaxia waits while creatures in hand would turn its count on`() {
        val waits = at(House.UNTAMED, me = { hand("flaxia", "snufflegator") }) { inPlay("troll") }
        val alreadyOn = at(House.UNTAMED, me = { hand("flaxia", "snufflegator") })

        assertThat(waits.judge(EngineOrderRules.countGatedLast, "flaxia")!!.delta).isNegative()
        assertThat(alreadyOn.judge(EngineOrderRules.countGatedLast, "flaxia")).isNull()
    }

    @Test
    fun `a repeat of icons goes before the card with icons, which then gains`() {
        val s = at(House.SHADOWS, me = { hand("wild-bounty", "urchin#aa") })

        assertThat(s.judge(BonusIconRules.repeatFirst, "wild-bounty")!!.delta).isPositive()
        assertThat(s.judge(BonusIconRules.repeatedCard, "urchin#aa")).isNull()

        s.p1.nextPlayIconRepeats = 1
        assertThat(s.judge(BonusIconRules.repeatedCard, "urchin#aa")!!.delta).isPositive()
    }

    @Test
    fun `a control card with an unmet condition is held`() {
        val rule = ConditionalHoldRule()
        val s = at(House.BROBNAR, me = { hand("shatter-storm") })
        s.p2.amber = 9
        val held = s.judge(rule, "shatter-storm")!!
        assertThat(held.delta).isEqualTo(-(1.0 + settings.keys.conditionalHoldKeep))
        assertThat(held.wastesCard).isTrue()

        s.p1.amber = 3
        assertThat(s.judge(rule, "shatter-storm")!!.wastesCard).isFalse()
        assertThat(s.judge(rule, "punch")).isNull()
    }

    @Test
    fun `Epic Quest goes down early, and the count is filled once it is ready`() {
        val loose = "epicQuestMinArchivers=0,epicQuestStartStock=1"
        val early = at(House.SANCTUM, me = { hand("epic-quest", "bulwark") })
        val big = at(House.SANCTUM, me = { artifact("epic-quest"); hand(*Array(8) { "bulwark" }) })

        assertThat(early.judge(EpicQuestRules.rule, "epic-quest", loose)!!.note).isEqualTo("epicQuestEarly")
        assertThat(big.judge(EpicQuestRules.rule, "bulwark", loose)!!.delta).isEqualTo(settings.keys.epicQuestPlayBonus)
        assertThat(big.judge(EpicQuestRules.rule, "punch", loose)).isNull()
    }
}
