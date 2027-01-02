package com.aember.analyzer.ai.use

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.use.ArtifactScorer
import com.aember.analyzer.domain.ai.tactical.use.CreatureActionScorer
import com.aember.analyzer.domain.ai.tactical.use.ReapScorer
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.ai.tactical.valuation.ReturnValuation
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class UseScorersTest {

    private val context = context()
    private val settings = context.settings
    private val cardValue = CardPlayValuation(context, AriseValuation(context))
    private val reaps = ReapScorer(context, DamageComboPlanner(context))
    private val actions = CreatureActionScorer(context, reaps)
    private val artifacts = ArtifactScorer(context, cardValue, ReturnValuation(context, cardValue))
    private val weight = settings.core.actionAbilityWeight

    private fun Scenario.reap() = reaps.score(game, UseCreatureAction(p1.creatures.first().instanceId, ReapUse))

    private fun Scenario.action(ability: String) =
        actions.score(game, UseCreatureAction(p1.creatures.first().instanceId, ActionAbilityUse(ability)))

    private fun Scenario.artifact(ability: String = "Action") =
        artifacts.score(game, UseArtifactAction(p1.artifacts.single().instanceId, ability))

    private fun Scenario.cannon() = artifact("Deal 2D to a creature")

    private fun with(house: House, me: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit = {}) =
        board(house, me, opponent)

    @Test
    fun `a reap is worth its amber, and more when a key is near`() {
        val s = with(House.BROBNAR, { inPlay("troll") })
        assertThat(s.reap().score).isCloseTo(settings.core.reapWeight, within(1e-9))

        s.p1.amber = 5
        assertThat(s.reap().score).isGreaterThan(settings.core.reapWeight)
    }

    @Test
    fun `a captured reap is worth less`() {
        val s = with(House.BROBNAR, { inPlay("troll") }) { inPlay("ether-spider") }

        assertThat(reaps.isCaptured(s.game)).isTrue()
        assertThat(s.reap().score).isCloseTo(settings.combat.capturedReapValue * settings.core.reapWeight, within(1e-9))
        assertThat(s.reap().rationale).contains("captured")
    }

    @Test
    fun `under Dimension Door a reap from an empty bank pays nothing`() {
        val s = with(House.BROBNAR, { inPlay("troll") })
        s.p1.reapAmberStolenFromOpponent = true

        assertThat(s.reap().score).isZero()
    }

    @Test
    fun `an ability that moves no amber has a flat score, Omni above Action`() {
        val s = with(House.BROBNAR, { inPlay("troll") })

        assertThat(s.action("Action").score).isCloseTo(0.9 * weight, within(1e-9))
        assertThat(s.action("Omni").score).isCloseTo(1.2 * weight, within(1e-9))
    }

    @Test
    fun `a stealing action is worth what there is to steal`() {
        fun score(opponentAmber: Int): Double {
            val s = with(House.SHADOWS, { inPlay("yantzee-gang") })
            s.p2.amber = opponentAmber
            return s.action("Steal 1A").score
        }

        assertThat(score(0)).isEqualTo(0.1)
        assertThat(score(3)).isGreaterThan(score(0))
        // Taking their forge is worth more again.
        assertThat(score(6)).isGreaterThan(score(3))
    }

    @Test
    fun `a plain artifact has the ability weight`() {
        val s = with(House.SANCTUM, { artifact("hallowed-shield") })

        assertThat(s.artifact().score).isCloseTo(weight, within(1e-9))
    }

    @Test
    fun `mandatory damage with only our own creatures to take it is pointless`() {
        val own = with(House.BROBNAR, { artifact("cannon"); inPlay("troll") })
        val enemy = with(House.BROBNAR, { artifact("cannon"); inPlay("troll") }) { inPlay("troll") }

        assertThat(own.cannon().rationale).contains("pointless")
        assertThat(own.cannon().score).isLessThan(enemy.cannon().score)
    }

    @Test
    fun `Masterplan waits until the cheat beneath it forges`() {
        val s = with(House.SHADOWS, { artifact("masterplan") })
        s.p1.artifacts.single().beneathCardIds.add("key-charge")
        assertThat(s.artifact("Omni").score).isNegative()

        s.p1.amber = 7
        assertThat(s.artifact("Omni").score).isGreaterThan(weight)
    }

    @Test
    fun `The Sting goes only when it stops a forge of ours`() {
        val s = with(House.SHADOWS, { artifact("the-sting") })
        assertThat(s.artifact().score).isNegative()

        s.p1.amber = 6
        assertThat(s.artifact().score).isCloseTo(2.0 * weight, within(1e-9))
    }
}
