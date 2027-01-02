package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.play.TargetRules
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Exile as an amber cash-in: the creature carrying amber is the one to give. */
class GiveAmberTest {

    private fun ai(overrides: String) = TacticalAI(library, AISettings().withOverrides(overrides))

    @Test
    fun `a creature carrying amber is worth giving away`() {
        val s = board(me = { inPlay("troll", capturedAmber = 3) })

        assertThat(s.judge(TargetRules.givesCreature, "exile")!!.delta).isPositive()
        assertThat(s.judge(TargetRules.givesCreature, "exile", "giveAwayAmberValue=0")!!.delta).isNegative()
    }

    @Test
    fun `the creature with amber is the one given`() {
        val s = board(me = { inPlay("troll", capturedAmber = 2); inPlay("urchin") })
        val mine = s.p1.creatures

        assertThat(ai("").chooseCreature(s.game, s.p1, "exile", mine)).isSameAs(mine.first())
        assertThat(ai("giveAwayAmberValue=0").chooseCreature(s.game, s.p1, "exile", mine)).isNull()
    }

    @Test
    fun `amber we can spend off a creature is not given away`() {
        val s = board(me = { inPlay("senator-shrix", capturedAmber = 2); inPlay("troll") })
        val mine = s.p1.creatures

        assertThat(ai("").chooseCreature(s.game, s.p1, "exile", mine)).isNull()
        assertThat(ai("giveAwayKeepsSpendable=false").chooseCreature(s.game, s.p1, "exile", mine)).isSameAs(mine.first())
        assertThat(s.judge(TargetRules.givesCreature, "exile")!!.delta).isNegative()
    }
}
