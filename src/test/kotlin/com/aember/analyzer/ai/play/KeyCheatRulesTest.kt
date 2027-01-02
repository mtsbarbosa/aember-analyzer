package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.play.KeyCheatRules
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class KeyCheatRulesTest {

    private val keys = context().settings.keys

    private fun at(amber: Int = 0, house: House? = null, me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(house, me, opponent).also { it.p1.amber = amber }

    @Test
    fun `a key cheat that forges now gets the bonus`() {
        assertThat(at(amber = 7).judge(KeyCheatRules.forgesNow, "key-charge")!!.delta).isEqualTo(keys.keyCheatPlayBonus)
        assertThat(at(amber = 3).judge(KeyCheatRules.forgesNow, "key-charge")!!.delta).isZero()
    }

    @Test
    fun `Chota Hazri is held until it can forge`() {
        assertThat(at().judge(KeyCheatRules.holdChota, "chota-hazri")!!.delta).isNegative()
        assertThat(at(amber = 7).judge(KeyCheatRules.holdChota, "chota-hazri")).isNull()
    }

    @Test
    fun `the draw goes before an Abduction that cannot forge yet`() {
        val s = at(house = House.MARS, me = { hand("key-abduction", "battle-fleet") })

        assertThat(s.judge(KeyCheatRules.drawBeforeCheat, "battle-fleet")!!.delta)
            .isEqualTo(keys.drawBeforeCheatBonus)
        assertThat(s.judge(KeyCheatRules.abductionWaitsForDraw, "key-abduction")!!.delta)
            .isEqualTo(-keys.drawBeforeCheatBonus)
    }

    @Test
    fun `an Abduction without a forge costs when it bounces more of ours than theirs`() {
        val ours = at(me = { inPlay("zorg"); inPlay("zorg") })
        val theirs = at(opponent = { inPlay("zorg") })

        assertThat(ours.judge(KeyCheatRules.abductionWithoutForge, "key-abduction")!!.delta).isEqualTo(-1.0)
        assertThat(theirs.judge(KeyCheatRules.abductionWithoutForge, "key-abduction")!!.delta).isZero()
    }

    @Test
    fun `paying our own amber costs more when it spoils a forge`() {
        val spoils = at(amber = 6).judge(KeyCheatRules.ownAmberCost, "truebaru")!!.delta
        val spare = at(amber = 12).judge(KeyCheatRules.ownAmberCost, "truebaru")!!.delta

        assertThat(spare).isNegative()
        assertThat(spoils).isLessThan(spare)
        assertThat(at().judge(KeyCheatRules.ownAmberCost, "troll")).isNull()
    }

    @Test
    fun `a Key Imp waits while only we are at the key it locks`() {
        val onlyUs = at().also { it.p2.keys = 1 }

        assertThat(onlyUs.judge(KeyCheatRules.keyImpSelfLock, "bronze-key-imp")!!.delta).isNegative()
        assertThat(at().judge(KeyCheatRules.keyImpSelfLock, "bronze-key-imp")).isNull()
    }
}
