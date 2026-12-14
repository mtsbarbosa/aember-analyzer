package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.action.FightRules
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Armor is used up as it blocks damage and comes back each turn (keyteki `armorUsed`, `Card.endRound`). */
class ArmorTest {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }

    // Sequis: power 4, armor 2.

    @Test
    fun `armor blocks each point only once a turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("bumpsy"); inPlay("troll") }
            player2 { inPlay("sequis", power = 20) }
        }
        s.fight("bumpsy", "sequis")
        assertThat(s.p2.creature("sequis").damage).isEqualTo(3)
        s.fight("troll", "sequis")
        assertThat(s.p2.creature("sequis").damage).isEqualTo(11)
    }

    @Test
    fun `armor comes back on the next turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("bumpsy") }
            player2 { house(House.SANCTUM); inPlay("sequis", power = 20) }
        }
        s.fight("bumpsy", "sequis")
        s.endTurn()
        assertThat(s.p2.creature("sequis").armorLeft).isEqualTo(2)
    }

    @Test
    fun `ability damage uses up armor before a fight`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("whistling-darts", "whistling-darts"); inPlay("urchin") }
            player2 { inPlay("sequis") }
        }
        s.play("whistling-darts")
        assertThat(s.p2.creature("sequis").damage).isZero()
        assertThat(s.p2.creature("sequis").armorLeft).isEqualTo(1)
        s.play("whistling-darts")
        assertThat(s.p2.creature("sequis").damage).isZero()
        s.fight("urchin", "sequis")
        assertThat(s.p2.creature("sequis").damage).isEqualTo(1)
    }

    @Test
    fun `tendrils of pain uses up armor`() {
        val s = scenario { player1 { house(House.DIS); hand("tendrils-of-pain") }; player2 { inPlay("sequis") } }
        s.play("tendrils-of-pain")
        assertThat(s.p2.creature("sequis").armorLeft).isEqualTo(1)
    }

    @Test
    fun `the fight forecast sees armor that is already used up`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("bumpsy") }
            player2 { inPlay("sequis") }
        }
        val rules = FightRules(CoreCardLibrary.create())
        val sequis = s.p2.creature("sequis")
        val bumpsy = s.p1.creature("bumpsy")
        assertThat(rules.preview(s.game, bumpsy, sequis).dealt).isEqualTo(3)
        sequis.armorUsedThisTurn = 2
        assertThat(rules.preview(s.game, bumpsy, sequis).dealt).isEqualTo(5)
        assertThat(sequis.armorUsedThisTurn).isEqualTo(2)
    }
}
