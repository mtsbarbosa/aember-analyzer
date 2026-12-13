package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Card-audit fixes from the Torsen vs Ingrid human games (keyteki comparison). */
class IngridCardFixesTest {

    @Test
    fun `truebaru costs 3 amber and cannot be played without it`() {
        val poor = scenario {
            player1 { house(House.DIS); hand("truebaru"); amber(2) }
            player2 { house(House.SHADOWS) }
        }
        poor.run {
            val plays = ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game).filterIsInstance<PlayCardAction>().map { it.cardId }
            assertThat(plays).doesNotContain("truebaru")
        }
        val rich = scenario {
            player1 { house(House.DIS); hand("truebaru"); amber(5) }
            player2 { house(House.SHADOWS) }
        }
        rich.run {
            play("truebaru")
            assertThat(p1.amber).isEqualTo(2)
            assertThat(p1.creatures.map { it.cardId }).contains("truebaru")
        }
    }

    @Test
    fun `treasure map locks further plays even when it gains nothing`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("urchin", "treasure-map", "dodger") }
            player2 { house(House.DIS); amber(3) }
        }
        s.run {
            play("urchin")
            play("treasure-map")
            val plays = ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game).filterIsInstance<PlayCardAction>()
            assertThat(plays).isEmpty()
        }
    }
}
