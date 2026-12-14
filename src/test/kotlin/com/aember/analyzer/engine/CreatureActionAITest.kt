package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** A creature "Action:" is weighed against reaping by what it does to both amber pools. */
class CreatureActionAITest {
    private val library = com.aember.analyzer.engine.support.CoreCardLibrary.create()

    private fun game(cardId: String, oppAmber: Int, myAmber: Int = 0): GameState {
        val g = EngineTestHelper.makeGame(activePlayerIndex = 0)
        g.activePlayer().activeHouse = House.SHADOWS
        g.activePlayer().amber = myAmber
        g.opponent().amber = oppAmber
        val c = EngineTestHelper.creature(cardId, 0, owner = 0, power = 2)
        c.house = House.SHADOWS
        c.exhausted = false
        g.activePlayer().creatures.add(c)
        val victim = EngineTestHelper.creature("urchin", 1, owner = 1, power = 1)
        victim.exhausted = true
        g.opponent().creatures.add(victim)
        return g
    }

    private fun use(g: GameState, settings: AISettings = AISettings.DEFAULT): Any {
        val uses = ActionGenerator(library).generate(g).filterIsInstance<UseCreatureAction>()
            .filter { it.useType is ReapUse || it.useType is ActionAbilityUse }
        return (TacticalAI(library, settings).choose(g, uses) as UseCreatureAction).useType
    }

    @Test
    fun `steals instead of reaping when the opponent has amber`() {
        assertThat(use(game("noddy-the-thief", oppAmber = 3))).isInstanceOf(ActionAbilityUse::class.java)
    }

    @Test
    fun `reaps when there is nothing to steal`() {
        assertThat(use(game("noddy-the-thief", oppAmber = 0))).isEqualTo(ReapUse)
    }

    @Test
    fun `captures instead of reaping only to stop a forge`() {
        assertThat(use(game("mindwarper", oppAmber = 6))).isInstanceOf(ActionAbilityUse::class.java)
        assertThat(use(game("mindwarper", oppAmber = 3))).isEqualTo(ReapUse)
    }

    @Test
    fun `the switch restores the flat score`() {
        val off = AISettings.DEFAULT.withOverrides("creatureActionByEffect=false")
        assertThat(use(game("noddy-the-thief", oppAmber = 3), off)).isEqualTo(ReapUse)
    }
}
