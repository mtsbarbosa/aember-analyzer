package com.aember.analyzer.ai

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.blocksOwnForge
import com.aember.analyzer.domain.ai.tactical.completesGigantic
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.tactical.handCountOfHouse
import com.aember.analyzer.domain.ai.tactical.mostIconsToRepeat
import com.aember.analyzer.domain.ai.tactical.removalPenalty
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The small functions of the tactical package that every part shares. */
class TacticalHelpersTest {

    @Test
    fun `a forge is blocked only when the amber, with any extra, pays for a key`() {
        val s = board(me = {})
        s.p1.amber = 5

        assertThat(context().blocksOwnForge(s.game, s.p1)).isFalse()
        assertThat(context().blocksOwnForge(s.game, s.p1, extra = 1)).isTrue()
    }

    @Test
    fun `a gigantic half is complete with the other half held or archived`() {
        val held = board(me = { hand("deusillus", "deusillus2") })
        val archived = board(me = { hand("deusillus"); archives("deusillus2") })
        val alone = board(me = { hand("deusillus", "troll") })

        assertThat(completesGigantic(held.p1, "deusillus")).isTrue()
        assertThat(completesGigantic(archived.p1, "deusillus")).isTrue()
        assertThat(completesGigantic(alone.p1, "deusillus")).isFalse()
        assertThat(completesGigantic(alone.p1, "troll")).isFalse()
    }

    @Test
    fun `the most icons to repeat are counted on the active house only`() {
        val hand = arrayOf("urchin#aa", "urchin#a", "troll", "wild-bounty")
        val shadows = board(House.SHADOWS, me = { hand(*hand) })
        val dis = board(House.DIS, me = { hand(*hand) })

        assertThat(mostIconsToRepeat(library, shadows.p1)).isEqualTo(library.bonusIcons("urchin#aa").size)
        assertThat(mostIconsToRepeat(library, dis.p1)).isZero()
    }

    @Test
    fun `cards are counted by the house they have in this deck`() {
        val s = board(me = { hand("troll", "troll", "urchin") })

        assertThat(s.p1.handCountOfHouse(House.BROBNAR)).isEqualTo(2)
        assertThat(s.p1.effectiveHouseOf("urchin")).isEqualTo(House.SHADOWS)
        assertThat(s.p1.effectiveHouseOf("not-in-deck")).isNull()
    }

    @Test
    fun `removal is penalised on an empty board, a creature is not`() {
        val s = board(me = {})

        assertThat(removalPenalty(library.cardData("saury-about-that")!!, s.game)).isPositive()
        assertThat(removalPenalty(library.cardData("troll")!!, s.game)).isZero()
    }
}
