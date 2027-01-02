package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.domain.ai.tactical.play.TargetRules
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class TargetRulesTest {

    private fun at(me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(me = me, opponent = opponent)

    private val Scenario.mine get() = p1.creatures.first().instanceId
    private val Scenario.theirs get() = p2.creatures.first().instanceId

    @Test
    fun `removal with no target is wasted`() {
        val adjust = at().judge(TargetRules.removalWithoutTargets, "saury-about-that")!!

        assertThat(adjust.delta).isNegative()
        assertThat(adjust.wastesCard).isTrue()
    }

    @Test
    fun `a destroy that can only hit our creatures is wasted`() {
        val own = at(me = { inPlay("troll") })
        val enemy = at(opponent = { inPlay("troll") })

        assertThat(own.judge(TargetRules.onlyOwnTargets, "saury-about-that")!!.wastesCard).isTrue()
        assertThat(enemy.judge(TargetRules.onlyOwnTargets, "saury-about-that")).isNull()
    }

    @Test
    fun `a forced buff is wasted when only the enemy can take it`() {
        val enemy = at(opponent = { inPlay("troll") })
        val own = at(me = { inPlay("troll") }) { inPlay("troll") }

        assertThat(enemy.judge(TargetRules.forcedBuff, "alaka-s-brew")!!.wastesCard).isTrue()
        assertThat(own.judge(TargetRules.forcedBuff, "alaka-s-brew")).isNull()
    }

    @Test
    fun `giving a creature away costs, and nothing to give costs nothing`() {
        assertThat(at(me = { inPlay("troll") }).judge(TargetRules.givesCreature, "exile")!!.delta).isNegative()
        assertThat(at().judge(TargetRules.givesCreature, "exile")).isNull()
    }

    @Test
    fun `The Sting waits while our forge is close and is wanted while theirs is`() {
        val ourForge = at().also { it.p1.amber = 6 }
        val theirForge = at().also { it.p2.amber = 6 }

        assertThat(ourForge.judge(TargetRules.skipsOwnForge, "the-sting")!!.wastesCard).isTrue()
        assertThat(theirForge.judge(TargetRules.skipsOwnForge, "the-sting")!!.delta).isPositive()
        assertThat(at().judge(TargetRules.skipsOwnForge, "the-sting")).isNull()
    }

    @Test
    fun `a harmful upgrade goes on the enemy, not on us`() {
        val s = at(me = { inPlay("troll") }) { inPlay("troll") }
        fun delta(target: String) = s.judge(TargetRules.upgradeHost, "painmail", targetId = target)!!.delta

        assertThat(delta(s.theirs)).isPositive()
        assertThat(delta(s.mine)).isNegative()
    }

    @Test
    fun `a control upgrade is worth the creature it takes`() {
        val s = at(me = { inPlay("troll") }) { inPlay("troll") }
        fun delta(target: String) =
            s.judge(TargetRules.upgradeHost, "collar-of-subordination", targetId = target)!!.delta

        assertThat(delta(s.theirs)).isPositive()
        assertThat(delta(s.mine)).isNegative()
    }

    @Test
    fun `purging our own creatures costs`() {
        val s = at(me = { inPlay("urchin"); inPlay("urchin") })

        assertThat(s.judge(TargetRules.purgesOwn, "one-last-job", "purgeOwnDecks=*")!!.delta).isNegative()
        assertThat(s.judge(TargetRules.purgesOwn, "one-last-job")).isNull()
    }

    @Test
    fun `an avoided card is pushed out of the way`() {
        assertThat(at().judge(TargetRules.avoided, "troll", "avoidPlays=punch|troll")!!.delta).isNegative()
        assertThat(at().judge(TargetRules.avoided, "troll")).isNull()
    }
}
