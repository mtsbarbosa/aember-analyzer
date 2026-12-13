package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.dsl.EffectResolver
import com.aember.analyzer.domain.engine.dsl.GreedyTargetChooser
import com.aember.analyzer.domain.engine.dsl.StealAmber
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki: a card leaving play goes to its owner, and "your opponent" is relative to the ability's controller. */
class OwnerZoneTest {

    /** Player 1 takes control of player 2's creature. */
    private fun Scenario.takeControl(cardId: String) {
        val creature = p2.creatures.first { it.cardId == cardId }
        p2.creatures.remove(creature)
        creature.controllerIndex = 0
        p1.creatures.add(creature)
    }

    @Test
    fun `a destroyed creature goes to its owner's discard, not its controller's`() {
        val s = scenario {
            player1 { house(House.UNTAMED) }
            player2 { house(House.UNTAMED, House.BROBNAR); inPlay("dust-pixie"); inPlay("troll") }
        }
        s.takeControl("dust-pixie")
        s.run { fight("dust-pixie", "troll") }
        assertThat(s.p2.discard).containsExactly("dust-pixie")
        assertThat(s.p1.discard).isEmpty()
    }

    @Test
    fun `Destroyed loses amber for the controller's opponent on the opponent's turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("grenade-snib"); amber(4) }
            player2 { house(House.BROBNAR); inPlay("troll"); amber(4) }
        }
        s.run {
            endTurn()
            fight("troll", "grenade-snib", house = House.BROBNAR)
        }
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `a steal resolved off turn takes from the ability controller's opponent`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); amber(3) }
            player2 { house(House.BROBNAR); inPlay("troll"); amber(3) }
        }
        // Player 1 is active; the ability belongs to player 2.
        EffectResolver(GreedyTargetChooser()).resolve(s.game, s.p2, s.p2.creatures.single(), StealAmber(2))
        assertThat(s.p2.amber).isEqualTo(5)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `Vezyma archives a taken creature into its owner's archives`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("vezyma-thinkdrone") }
            player2 { house(House.UNTAMED); inPlay("dust-pixie") }
        }
        s.takeControl("dust-pixie")
        s.game.archiveFromPlayChooser = { _, candidates -> candidates.first { it.cardId == "dust-pixie" } }
        s.run { reap("vezyma-thinkdrone") }
        assertThat(s.p2.archives).containsExactly("dust-pixie")
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `Swap Widget returns the creature to hand once`() {
        val s = scenario {
            player1 { house(House.MARS); artifact("swap-widget"); inPlay("zorg") }
            player2 { house(House.BROBNAR) }
        }
        val ability = "Rotate a Mars creature out and another one in"
        s.run { useAbility("swap-widget", ability, house = House.MARS) }
        assertThat(s.p1.hand).containsExactly("zorg")
    }
}
