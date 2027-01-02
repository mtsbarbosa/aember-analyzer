package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.play.AmberRules
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class AmberRulesTest {

    private val settings = context().settings

    /** Amber is set after the setup, whose forge step would spend it. */
    private fun at(mine: Int = 0, theirs: Int = 0, me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(me = me, opponent = opponent).also { it.p1.amber = mine; it.p2.amber = theirs }

    private fun Scenario.active(house: House) = apply { p1.activeHouse = house }

    @Test
    fun `a steal from an empty pool is wasted`() {
        val wasted = at().judge(AmberRules.wastedOnEmptyPool, "nerve-blast")!!
        val useful = at(theirs = 3).judge(AmberRules.wastedOnEmptyPool, "nerve-blast")!!

        assertThat(wasted.delta).isNegative()
        assertThat(wasted.wastesCard).isTrue()
        assertThat(useful.delta).isZero()
        assertThat(useful.wastesCard).isFalse()
    }

    @Test
    fun `bank risk is only weighed with bank restraint on`() {
        assertThat(at(mine = 5).judge(AmberRules.bankRisk, "punch")).isNull()
        assertThat(at(mine = 5).judge(AmberRules.bankRisk, "punch", "bankRestraint=true")).isNotNull()
    }

    @Test
    fun `halving is worth taking their forge, unless it costs ours early`() {
        fun denial(s: Scenario) = AmberRules.halvingDenial(context(), s.game, s.p1, s.p2)

        assertThat(denial(at(theirs = 8))).isEqualTo(settings.cards.halvingDenyForge)
        assertThat(denial(at(theirs = 3))).isZero()
        assertThat(denial(at(mine = 7, theirs = 8))).isZero()
        assertThat(denial(at(mine = 7, theirs = 8).also { it.p2.keys = 2 })).isEqualTo(settings.cards.halvingDenyForge)
    }

    @Test
    fun `Doorstep pays for each point it takes more from them, up to a cap`() {
        fun swing(mine: Int, theirs: Int) = at(mine, theirs).judge(AmberRules.capBoth, "doorstep-to-heaven")

        assertThat(swing(mine = 2, theirs = 7)!!.delta).isEqualTo(2 * settings.keys.doorstepBonusPerPoint)
        assertThat(swing(mine = 2, theirs = 20)!!.delta)
            .isEqualTo(settings.keys.doorstepSwingCap * settings.keys.doorstepBonusPerPoint)
        assertThat(swing(mine = 9, theirs = 9)).isNull()
    }

    @Test
    fun `a mutual capture that costs us more is pointless`() {
        val theirBoard = at(mine = 5, theirs = 5, opponent = { repeat(3) { inPlay("troll") } })
        val ourBoard = at(mine = 5, theirs = 5, me = { repeat(3) { inPlay("troll") } })

        assertThat(theirBoard.judge(AmberRules.mutualCapture, "pandemonium")!!.wastesCard).isTrue()
        assertThat(ourBoard.judge(AmberRules.mutualCapture, "pandemonium")).isNull()
    }

    @Test
    fun `Soul Snatcher waits when their deck has more creatures`() {
        val more = at(opponent = { inPlay("troll") })
        val fewer = at(me = { inPlay("troll") })

        assertThat(more.judge(AmberRules.soulSnatcher, "soul-snatcher")!!.wastesCard).isTrue()
        assertThat(fewer.judge(AmberRules.soulSnatcher, "soul-snatcher")).isNull()
    }

    @Test
    fun `Grump Buggy stays in hand against a Banner deck full of big creatures`() {
        val big: PlayerSpec.() -> Unit = {
            artifact("banner-of-battle"); inPlay("troll"); inPlay("bumpsy"); inPlay("zorg")
        }
        val held = at(me = { hand("grump-buggy", "urchin") }, opponent = big)
        val noOtherControl = at(me = { hand("grump-buggy") }, opponent = big)
        val noBanner = at(me = { hand("grump-buggy", "urchin") }, opponent = { inPlay("troll") })

        assertThat(held.judge(AmberRules.grumpBuggy, "grump-buggy")!!.wastesCard).isTrue()
        assertThat(noOtherControl.judge(AmberRules.grumpBuggy, "grump-buggy")).isNull()
        assertThat(noBanner.judge(AmberRules.grumpBuggy, "grump-buggy")).isNull()
    }

    @Test
    fun `Jammer Pack is timed by their amber`() {
        val s = at(theirs = 6)

        assertThat(s.judge(AmberRules.jammer, "jammer-pack")!!.delta)
            .isEqualTo(ScoringFormulas.jammerAdjust(6, 6, settings.keys))
        assertThat(s.judge(AmberRules.jammer, "punch")).isNull()
    }

    @Test
    fun `a steal handed back later costs while they do not lead by enough`() {
        assertThat(at(theirs = 1).judge(AmberRules.leaveSteal, "magda-the-rat")!!.delta).isNegative()
        assertThat(at(theirs = 12).judge(AmberRules.leaveSteal, "magda-the-rat")!!.delta).isZero()
    }

    @Test
    fun `a ready-count card is judged by the creatures of its house still ready`() {
        val card = library.cardData("psychic-network")!!
        val creature = creatureOf(card.house)
        val ready = at(theirs = 5, me = { repeat(3) { inPlay(creature) } })
        val spent = at(theirs = 5, me = { repeat(3) { inPlay(creature, exhausted = true) } })
        fun delta(s: Scenario) = s.judge(AmberRules.readyCount, card.id)!!.delta
        fun expected(count: Int) = ScoringFormulas.readyCountAdjust(count, 5, card.type, settings.cards)

        assertThat(delta(ready)).isEqualTo(expected(3))
        assertThat(delta(spent)).isEqualTo(expected(0))
        assertThat(ready.judge(AmberRules.readyCount, "punch")).isNull()
    }

    private fun creatureOf(house: House) =
        CoreCardLibrary.cards.first { it.house == house && it.type == CardType.CREATURE }.id

    @Test
    fun `Dimension Door is worth it once their bank covers every reaper`() {
        fun door(theirs: Int) = at(theirs = theirs, me = { inPlay("mother"); inPlay("mother") })
            .active(House.LOGOS).judge(AmberRules.reapSteal, "dimension-door")!!.delta

        assertThat(door(theirs = 2)).isGreaterThan(door(theirs = 1))
    }

    @Test
    fun `Soldiers to Flowers loses value while there is nothing to purge`() {
        val adjust = at().judge(AmberRules.flowersByGain, "soldiers-to-flowers")!!

        assertThat(adjust.delta).isCloseTo(-settings.keys.flowersGainWeight, within(1e-9))
    }
}
