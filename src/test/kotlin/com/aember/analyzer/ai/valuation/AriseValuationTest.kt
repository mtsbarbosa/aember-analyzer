package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class AriseValuationTest {

    private val context = context()
    private val arise = AriseValuation(context)
    private val picks = context.settings.picks

    @Test
    fun `a creature is worth more back with a play effect`() {
        assertThat(arise.replayValue("urchin")).isCloseTo(0.5 + picks.ariseReplayValue + 0.03, within(1e-9))
        assertThat(arise.replayValue("troll")).isCloseTo(0.5 + 8 * 0.03, within(1e-9))
        assertThat(arise.replayValue("no-such-card")).isZero()
    }

    @Test
    fun `creatures of another house count for less`() {
        val s = board(House.SHADOWS, me = { hand("urchin") })
        val active = arise.houseWorth(s.p1, House.SHADOWS, listOf("urchin"))
        val other = arise.houseWorth(s.p1, House.BROBNAR, listOf("urchin"))
        assertThat(other).isCloseTo(active * picks.ariseOffHouseShare, within(1e-9))
    }

    @Test
    fun `the richest discard is the best single house, creatures only`() {
        val s = board(me = { discard("urchin", "troll", "tunk", "too-much-to-protect") })
        assertThat(arise.richestDiscard(s.p1)).isCloseTo(arise.replayValue("urchin"), within(1e-9))
    }

    @Test
    fun `a full wipe in hand adds our creatures to what arise would return`() {
        fun worth(wipeInHand: Boolean): Pair<Double, Double> {
            val cards = if (wipeInHand) arrayOf("gateway-to-dis") else emptyArray()
            val s = board(House.DIS, me = { hand(*cards); repeat(3) { inPlay("ember-imp") } }) {
                repeat(3) { inPlay("troll") }
            }
            return arise.worth(s.game, s.p1)
        }
        assertThat(worth(wipeInHand = false)).isEqualTo(0.0 to 0.0)
        val (now, afterWipe) = worth(wipeInHand = true)
        assertThat(now).isZero()
        assertThat(afterWipe).isCloseTo(3 * arise.replayValue("ember-imp"), within(1e-9))
    }
}
