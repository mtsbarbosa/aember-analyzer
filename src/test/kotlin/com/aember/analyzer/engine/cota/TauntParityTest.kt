package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki `keywords.spec.js`, Taunt: it protects the taunt creature's neighbors, not its whole line. */
class TauntParityTest {

    private fun Scenario.targetsOf(attacker: String): List<String> {
        val id = active.creatures.single { it.cardId == attacker }.instanceId
        return ActionGenerator(CoreCardLibrary.create()).generate(game).filterIsInstance<UseCreatureAction>()
            .filter { it.instanceId == id }
            .mapNotNull { (it.useType as? FightUse)?.targetInstanceId }
            .map { target -> game.opponent().creatures.single { it.instanceId == target }.cardId }
    }

    private fun board(vararg enemies: String, attacker: String = "francus") = scenario {
        player1 { house(House.SANCTUM); inPlay(attacker); hand("protect-the-weak") }
        player2 { enemies.forEach { inPlay(it) } }
    }.also { it.chooseHouse(House.SANCTUM) }

    @Test
    fun `neighbors of a taunt creature without taunt cannot be attacked`() {
        val s = board("bulwark", "ganymede-archivist", "champion-anaphiel", "inka-the-spider")
        assertThat(s.targetsOf("francus")).containsExactlyInAnyOrder("bulwark", "champion-anaphiel")
    }

    @Test
    fun `a creature with taunt next to a creature with taunt can be attacked`() {
        val s = board("bulwark", "ganymede-archivist", "champion-anaphiel", "inka-the-spider")
        val inka = s.p2.creatures.single { it.cardId == "inka-the-spider" }
        s.play("protect-the-weak", target = inka.instanceId)
        assertThat(s.targetsOf("francus"))
            .containsExactlyInAnyOrder("bulwark", "champion-anaphiel", "inka-the-spider")
    }

    @Test
    fun `a creature that is not a neighbor of the taunt creature stays open`() {
        val s = board("champion-anaphiel", "inka-the-spider", "ganymede-archivist")
        assertThat(s.targetsOf("francus")).containsExactlyInAnyOrder("champion-anaphiel", "ganymede-archivist")
    }

    @Test
    fun `an attacker with taunt does not get past taunt`() {
        val s = board("champion-anaphiel", "inka-the-spider", attacker = "champion-anaphiel")
        assertThat(s.targetsOf("champion-anaphiel")).containsExactly("champion-anaphiel")
    }

    // lady-loreena (MM)

    @Test
    fun `lady loreena's taunt also covers her neighbors' neighbors`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("gub") }
            player2 {
                listOf("grey-monk", "lamindra", "champion-anaphiel", "bulwark", "lady-loreena", "francus", "redlock",
                    "gamgee").forEach { inPlay(it) }
            }
        }
        s.chooseHouse(House.DIS)
        assertThat(s.targetsOf("gub"))
            .containsExactlyInAnyOrder("grey-monk", "champion-anaphiel", "lady-loreena", "gamgee")
    }
}
