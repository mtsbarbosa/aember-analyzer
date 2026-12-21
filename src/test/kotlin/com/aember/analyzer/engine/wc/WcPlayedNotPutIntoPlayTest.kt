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
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, review of "after a creature is played" reactions: a creature only put into play (Gebuk) does not count,
 * while "enters play" cards still react (keyteki onCardPlayed against onCardEntersPlay). */
class WcPlayedNotPutIntoPlayTest {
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

    /** Gebuk, destroyed by a fight, puts the Niffle Ape on top of our deck into play. */
    private fun gebukFalls(mine: List<String> = emptyList(), theirs: List<String> = emptyList(), before: Scenario.() -> Unit = {}): Scenario {
        val s = scenario {
            player1 { house(House.BROBNAR); mine.forEach { inPlay(it) }; inPlay("gebuk", damage = 4); deck("niffle-ape", "troll", "troll", "troll") }
            player2 { inPlay("troll"); theirs.forEach { if (it == "autocannon" || it == "the-big-one") artifact(it) else inPlay(it) }; deck(*filler) }
        }
        s.before()
        s.fight("gebuk", "troll")
        assertThat(s.p1.board()).contains("niffle-ape")
        return s
    }

    @Test
    fun `our reactions to playing a creature ignore one put into play`() {
        val s = gebukFalls(mine = listOf("hunting-witch", "fila-the-researcher", "stilt-kin", "harmonia"))
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.hand).isEmpty()
    }

    @Test
    fun `teliga and the big one ignore one put into play`() {
        val s = gebukFalls(theirs = listOf("teliga", "the-big-one"))
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p2.artifacts.single().counters["fuse"] ?: 0).isEqualTo(0)
    }

    @Test
    fun `entering play still counts for autocannon`() {
        val s = gebukFalls(theirs = listOf("autocannon"))
        assertThat(s.p1.creature("niffle-ape").damage).isEqualTo(1)
    }
}
