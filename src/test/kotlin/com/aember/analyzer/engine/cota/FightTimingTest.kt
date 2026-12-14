package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Fight allowances grant fighting only, and the cards that pay for fights are played before them. */
class FightTimingTest {
    private val library = CoreCardLibrary.create()
    private val generator = ActionGenerator(library)

    private fun board(card: String, enemy: Boolean = true, offHouse: Boolean = true): Scenario = scenario {
        player1 {
            house(House.BROBNAR)
            hand(card)
            inPlay(if (offHouse) "doc-bookton" else "bumpsy", power = 5)
        }
        player2 {
            house(House.DIS)
            if (enemy) inPlay("snufflegator", power = 4)
        }
    }

    private fun choice(s: Scenario, settings: AISettings = AISettings.DEFAULT): Action {
        if (s.game.activePlayer().activeHouse == null) s.chooseHouse(House.BROBNAR)
        return TacticalAI(library, settings).choose(s.game, generator.generate(s.game))
    }

    @Test
    fun `Follow the Leader grants off-house creatures the fight only`() {
        val s = board("follow-the-leader")
        s.play("follow-the-leader")
        val uses = generator.generate(s.game).filterIsInstance<UseCreatureAction>()
        assertThat(uses).isNotEmpty()
        assertThat(uses).allMatch { it.useType is FightUse }
    }

    @Test
    fun `Follow the Leader is played when it opens a fight`() {
        assertThat((choice(board("follow-the-leader")) as PlayCardAction).cardId).isEqualTo("follow-the-leader")
    }

    @Test
    fun `Follow the Leader is not played without a fight to open`() {
        assertThat(choice(board("follow-the-leader", enemy = false))).isNotInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `Warsong goes before the fight it pays for`() {
        val s = board("warsong", offHouse = false)
        assertThat((choice(s) as PlayCardAction).cardId).isEqualTo("warsong")
        val off = AISettings.DEFAULT.withOverrides("fightTiming=false")
        assertThat(choice(s, off)).isNotInstanceOf(PlayCardAction::class.java)
    }
}
