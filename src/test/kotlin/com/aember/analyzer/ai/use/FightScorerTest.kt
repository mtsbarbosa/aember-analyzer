package com.aember.analyzer.ai.use

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.use.FightScorer
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.dsl.TurnTrigger
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class FightScorerTest {

    private val context = context()
    private val fights = FightScorer(context)
    private val core = context.settings.core

    private fun at(me: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit) = board(House.BROBNAR, me, opponent)

    private fun Scenario.fight(target: Int = 0) = UseCreatureAction(
        p1.creatures.first().instanceId, FightUse(p2.creatures[target].instanceId)
    )

    @Test
    fun `killing and surviving beats dying for nothing`() {
        val good = at({ inPlay("bumpsy") }) { inPlay("ember-imp") }
        val bad = at({ inPlay("ember-imp") }) { inPlay("troll") }

        assertThat(fights.score(good.game, good.fight()).score)
            .isGreaterThan(fights.score(bad.game, bad.fight()).score)
    }

    @Test
    fun `a missing attacker or target scores nothing`() {
        val s = at({ inPlay("bumpsy") }) { inPlay("ember-imp") }
        val attacker = s.p1.creatures.first().instanceId

        assertThat(fights.score(s.game, UseCreatureAction("gone", FightUse("gone"))).score).isZero()
        assertThat(fights.score(s.game, UseCreatureAction(attacker, FightUse("gone"))).score).isZero()
    }

    @Test
    fun `amber on a dying attacker goes back and costs`() {
        val s = at({ inPlay("dust-imp", capturedAmber = 2) }) { inPlay("troll") }

        assertThat(fights.score(s.game, s.fight()).rationale).contains("givesBack")
    }

    @Test
    fun `without the forecast printed power decides the kill`() {
        val s = at({ inPlay("bumpsy") }) { inPlay("ember-imp") }
        val byPower = FightScorer(context("fightForecast=false"))

        assertThat(byPower.score(s.game, s.fight()).rationale).contains("willKill=true")
    }

    @Test
    fun `amber paid for fighting is added`() {
        val s = at({ inPlay("bumpsy") }) { inPlay("ember-imp") }
        val plain = fights.scoreWithFightAmber(s.game, s.fight()).score
        s.p1.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_FIGHTS] = 1

        assertThat(fights.scoreWithFightAmber(s.game, s.fight()).score)
            .isCloseTo(plain + core.reapWeight, within(1e-9))
    }

    @Test
    fun `a creature has a worthwhile fight only with something to fight`() {
        val some = at({ inPlay("bumpsy") }) { inPlay("ember-imp") }
        val none = at({ inPlay("bumpsy") }) {}

        assertThat(fights.hasWorthwhileFight(some.game, some.p1.creatures.first(), 0)).isTrue()
        assertThat(fights.hasWorthwhileFight(none.game, none.p1.creatures.first(), 5)).isFalse()
    }
}
