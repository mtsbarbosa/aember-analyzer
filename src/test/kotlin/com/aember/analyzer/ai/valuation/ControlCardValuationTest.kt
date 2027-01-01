package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.ControlCardValuation.ConditionalCard
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ControlCardValuationTest {

    private fun tooMuch(opponentAmber: Int, overrides: String = ""): ConditionalCard {
        val s = board(House.SHADOWS, me = { hand("too-much-to-protect", "urchin") })
        s.p2.amber = opponentAmber
        return context(overrides).controlCards.conditionalCard("too-much-to-protect", s.game, s.p1)!!
    }

    @Test
    fun `too much to protect is useful from three stealable amber`() {
        assertThat(tooMuch(9).useful).isTrue()
        assertThat(tooMuch(8).useful).isFalse()
        assertThat(tooMuch(8).worthHolding).isTrue()
        assertThat(tooMuch(8, "tmtpHold=false").useful).isTrue()
    }

    @Test
    fun `a second steal in hand can make too much to protect deny the forge`() {
        // 8 amber: down to 6 by the steal all but, then Urchin's steal takes it under a key
        val combo = tooMuch(8, "tmtpComboDeny=true")
        assertThat(combo.useful).isTrue()
        assertThat(combo.playBonus).isPositive()
        assertThat(tooMuch(8).playBonus).isZero()
    }

    @Test
    fun `fogbank wants two enemy creatures and one of ours`() {
        fun fogbank(enemies: Int, overrides: String = ""): Boolean? {
            val s = board(House.UNTAMED, me = { hand("fogbank"); inPlay("urchin") }) { repeat(enemies) { inPlay("troll") } }
            return context(overrides).controlCards.conditionalCard("fogbank", s.game, s.p1)?.useful
        }
        assertThat(fogbank(2)).isTrue()
        assertThat(fogbank(1)).isFalse()
        assertThat(fogbank(2, "fogbankHold=false")).isNull()
    }

    @Test
    fun `shatter storm is useful once it takes three amber`() {
        fun storm(own: Int, opponent: Int, overrides: String = ""): ConditionalCard? {
            val s = board(House.MARS, me = { hand("shatter-storm") })
            s.p1.amber = own
            s.p2.amber = opponent
            return context(overrides).controlCards.conditionalCard("shatter-storm", s.game, s.p1)
        }
        assertThat(storm(0, 10)!!.useful).isFalse()
        assertThat(storm(4, 2)!!.useful).isFalse()
        assertThat(storm(1, 3)!!.useful).isTrue()
        assertThat(storm(1, 3, "shatterStormMinTaken=4")!!.useful).isFalse()
        assertThat(storm(0, 10)!!.ownSwitch).isTrue()
        assertThat(storm(0, 10, "shatterStormHold=false")).isNull()
    }

    @Test
    fun `cards without a condition are not judged`() {
        val s = board(me = { hand("urchin") })
        assertThat(context().controlCards.conditionalCard("urchin", s.game, s.p1)).isNull()
    }

    @Test
    fun `amber above what an enemy steal leaves is exposed`() {
        fun penalty(gain: Int, card: String = "too-much-to-protect"): Double {
            val s = board(me = { hand("urchin") }) { hand(card) }
            s.p1.amber = 6
            return context().controlCards.bankExposurePenalty(s.game, s.p1, gain)
        }
        assertThat(penalty(2)).isEqualTo(2.0)
        assertThat(penalty(0)).isZero()
        assertThat(penalty(2, card = "troll")).isZero()
    }
}
