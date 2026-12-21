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
 * keyteki specs of 03-WC, parity batch 32: Gargantodon.
 */
class WcParityBatch32Test {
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

    private fun Scenario.p1Creature(id: String) = p1.creature(id)
    private fun Scenario.p2Creature(id: String) = p2.creature(id)

    private fun herd(house: House, own: Int = 3, other: Int = 4, vararg hand: String) = scenario {
        player1 { house(house); amber(own); inPlay("gargantodon"); inPlay("rustgnawer"); hand(*hand); deck(*filler) }
        player2 { amber(other); hand("urchin", "magda-the-rat"); inPlay("dextre"); inPlay("troll"); deck(*filler) }
    }.also { it.chooseHouse(house) }

    @Test
    fun `gargantodon enters play stunned`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("eyegor"); inPlay("rustgnawer"); hand("gargantodon"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.chooseHouse(House.SAURIAN)
        s.play("gargantodon")
        assertThat(s.p1Creature("gargantodon").stun).isTrue()
    }

    @Test
    fun `gargantodon only deals 4 damage when fighting`() {
        val s = herd(House.SAURIAN)
        s.fight("gargantodon", "troll")
        assertThat(s.p2Creature("troll").damage).isEqualTo(4)
    }

    private fun opponentsTurn(): Scenario = herd(House.SAURIAN).also {
        it.endTurn()
        it.chooseHouse(House.SHADOWS)
    }

    @Test
    fun `an opponent's steal is captured by one of their creatures instead`() {
        val s = opponentsTurn()
        val offered = s.picks("troll")
        s.play("urchin")
        assertThat(offered.single()).contains("troll").doesNotContain("gargantodon")
        assertThat(s.p2Creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(2 to 4)
    }

    @Test
    fun `each amber of a bigger steal is captured`() {
        val s = opponentsTurn()
        s.picks("troll", "troll")
        s.play("magda-the-rat")
        assertThat(s.p2Creature("troll").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(1 to 4)
    }

    @Test
    fun `our own steal is captured by our creature, gargantodon included`() {
        val s = herd(House.LOGOS, 3, 8, "information-exchange")
        val offered = s.picks("gargantodon")
        s.play("information-exchange")
        assertThat(offered.single()).contains("gargantodon").doesNotContain("dextre")
        assertThat(s.p1Creature("gargantodon").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(3 to 7)

        val two = herd(House.LOGOS, 3, 8, "cutthroat-research")
        two.picks("rustgnawer", "gargantodon")
        two.play("cutthroat-research")
        assertThat(two.p1Creature("rustgnawer").capturedAmber).isEqualTo(1)
        assertThat(two.p1Creature("gargantodon").capturedAmber).isEqualTo(1)
        assertThat(two.p1.amber to two.p2.amber).isEqualTo(4 to 6)
    }

    @Test
    fun `a captured steal does not count as stealing`() {
        val s = herd(House.LOGOS, 3, 3, "information-exchange")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.picks("dextre")
        s.play("urchin")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("gargantodon")
        s.play("information-exchange")
        assertThat(s.p1Creature("gargantodon").capturedAmber).isEqualTo(1)
    }

    private fun brend() = scenario {
        player1 { house(House.SHADOWS); amber(3); hand("life-for-a-life"); inPlay("dodger"); deck(*filler) }
        player2 { amber(3); inPlay("gargantodon"); inPlay("brend-the-fanatic"); deck(*filler) }
    }.also { it.chooseHouse(House.SHADOWS) }

    @Test
    fun `the victim of the active player's own ability captures their own amber`() {
        val s = brend()
        val seen = mutableListOf<Pair<Int, Int>>()
        var offered = emptyList<String>()
        s.game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered = options.map { it.cardId }
            val dodger = options.single { it.cardId == "dodger" }
            seen += dodger.capturedAmber to s.p1.amber
            dodger
        }
        s.fight("dodger", "brend-the-fanatic")
        assertThat(offered).containsExactly("dodger")
        // keyteki's spec stops here: three picks for Brend's steal, with Dodger's own Fight steal still to be picked.
        assertThat(seen[3]).isEqualTo(3 to 0)
        assertThat(seen).hasSize(4)
        assertThat(s.p1Creature("dodger").capturedAmber).isEqualTo(4)
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(0 to 2)
    }

    @Test
    fun `with no creature to capture it the amber stays`() {
        val s = brend()
        s.picks("dodger", "brend-the-fanatic")
        s.play("life-for-a-life")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(4 to 3)
    }
}
