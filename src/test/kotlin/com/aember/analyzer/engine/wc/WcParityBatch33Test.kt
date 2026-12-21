package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 33: Tachyon Pulse.
 */
class WcParityBatch33Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    private fun Scenario.canReap(creature: InPlayCard) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseCreatureAction>().any { it.instanceId == creature.instanceId && it.useType is ReapUse }

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    private fun Scenario.chooses(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            left.removeFirstOrNull()?.let { listOf(options.indexOf(it)) }
        }
        return offered
    }

    private fun board(emptied: Boolean) = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("nexus"); inPlay("techivore-pulpate")
            if (!emptied) artifact("uncharted-lands")
            hand("tachyon-pulse", "force-field", "disruption-field", "explo-rover"); deck(*filler)
        }
        player2 {
            artifact("the-sting"); if (!emptied) artifact("lifeward")
            inPlay("urchin"); inPlay("lamindra"); deck(*filler)
        }
    }.also { s ->
        s.chooseHouse(House.STAR_ALLIANCE)
        val nexus = s.p1.creature("nexus").instanceId
        s.play("force-field", target = nexus)
        s.playUpgrade("explo-rover", nexus)
        s.play("disruption-field", target = s.p2.creature("lamindra").instanceId)
    }

    private fun Scenario.exhausted() = listOf(
        p1.creature("nexus"), p1.creature("techivore-pulpate"), p2.creature("lamindra"), p2.creature("urchin")
    ).map { it.exhausted }

    @Test
    fun `tachyon pulse destroys each artifact and exhausts each creature with an upgrade`() {
        val s = board(emptied = false)
        s.play("tachyon-pulse")
        assertThat(s.p1.artifacts + s.p2.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("uncharted-lands")
        assertThat(s.p2.discard).contains("the-sting", "lifeward")
        assertThat(s.exhausted()).containsExactly(true, false, true, false)
    }

    @Test
    fun `creatures with upgrades are exhausted with hardly any artifact to destroy`() {
        // keyteki's case removes Uncharted Lands and Lifeward and leaves The Sting.
        val s = board(emptied = true)
        s.play("tachyon-pulse")
        assertThat(s.exhausted()).containsExactly(true, false, true, false)
    }
}
