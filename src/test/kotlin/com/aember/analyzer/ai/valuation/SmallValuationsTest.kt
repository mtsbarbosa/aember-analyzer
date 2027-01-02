package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo
import com.aember.analyzer.domain.ai.tactical.valuation.FlowersValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ForcedHouseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.HouseBanValuation
import com.aember.analyzer.domain.ai.tactical.valuation.StunValuation
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SmallValuationsTest {

    private val context = context()

    @Test
    fun `Flowers gains our Untamed creatures in the discard less theirs`() {
        val s = board(me = { discard("snufflegator", "snufflegator", "troll") }) { discard("snufflegator") }

        assertThat(FlowersValuation.gain(library, s.p1, s.p2)).isEqualTo(1)
    }

    @Test
    fun `the stunned house is the one that costs them most`() {
        val stun = StunValuation(context.settings)
        val s = board(me = { inPlay("urchin") }) { inPlay("troll"); inPlay("troll") }

        val pick = stun.best(s.game, s.p1)

        assertThat(pick.house).isEqualTo(House.BROBNAR)
        assertThat(pick.net).isPositive()
    }

    @Test
    fun `with only our own creatures a house nobody has is named`() {
        val s = board(me = { inPlay("urchin") })

        val pick = StunValuation(context.settings).best(s.game, s.p1)

        assertThat(pick.house).isNotEqualTo(House.SHADOWS)
        assertThat(pick.net).isZero()
    }

    @Test
    fun `the forced house is the one they get the least out of`() {
        val s = board(me = {}) { inPlay("troll"); inPlay("troll"); inPlay("troll"); hand("urchin") }

        assertThat(ForcedHouseValuation(context).choose(s.game, s.p1)).isEqualTo(House.SHADOWS)
        assertThat(ForcedHouseValuation(context("forcedHouseSmart=false")).choose(s.game, s.p1)).isNull()
    }

    @Test
    fun `the banned house is the one they would lose most by`() {
        val s = board(me = {}) { inPlay("troll"); inPlay("troll"); hand("urchin") }
        val ban = HouseBanValuation(context)
        assertThat(ban.choose(s.game, s.p1)).isEqualTo(House.BROBNAR)

        s.p2.deniedHousesNextTurn.add(House.BROBNAR)
        assertThat(ban.choose(s.game, s.p1)).isEqualTo(House.SHADOWS)
        assertThat(HouseBanValuation(context("houseBanSmart=false")).choose(s.game, s.p1)).isNull()
    }

    @Test
    fun `the Abduction combo is on with both halves in the deck`() {
        val combo = context.abduction
        val s = board(me = { hand("key-abduction", "martian-generosity"); deck(*Array(14) { "troll" }) })
        s.p1.amber = 6

        assertThat(combo.active(s.p1)).isTrue()
        assertThat(combo.forgesNow(s.game, s.p1)).isFalse()
        assertThat(combo.generosityForges(s.game, s.p1)).isTrue()
        assertThat(combo.ready(s.game, s.p1)).isTrue()
        assertThat(combo.generosityForges(s.game, s.p1, listOf(AbductionCombo.ABDUCTION))).isFalse()

        s.p1.amber = 20
        assertThat(combo.forgesNow(s.game, s.p1)).isTrue()
    }
}
