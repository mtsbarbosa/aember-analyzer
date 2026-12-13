package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Batch 51 (Procione audit): John Smyth readies an exhausted creature, Deep Probe names a house from public information. */
class Batch51Test {

    @Test
    fun `John Smyth readies an exhausted Mars creature instead of the strongest ready one`() {
        val scenario = scenario {
            player1 {
                house(House.MARS)
                inPlay("john-smyth")
                inPlay("yxili-marauder", power = 6)
                inPlay("zorg", exhausted = true)
            }
            player2 { }
        }
        scenario.run {
            reap("john-smyth")
            assertThat(p1.creatures.first { it.cardId == "zorg" }.exhausted).isFalse()
        }
    }

    @Test
    fun `Deep Probe names the house with the most unseen creatures, not the one in the hidden hand`() {
        val scenario = scenario {
            player1 {
                house(House.MARS)
                hand("deep-probe")
            }
            player2 {
                // decklist: 4 Brobnar creatures, 4 Dis creatures; two Brobnar creatures already in the discard pile
                deck("valdr", "bumpsy", "troll", "krump", "dust-imp", "ember-imp", "tocsin", "pit-demon")
                discard("valdr", "bumpsy")
                // the hidden hand holds a Brobnar creature: must not influence the guess
                hand("krump")
            }
        }
        scenario.run {
            play("deep-probe")
            // Dis has 4 unseen creatures, Brobnar 2: the probe names Dis, so the Brobnar creature stays in hand
            assertThat(p2.hand).contains("krump")
        }
    }

    @Test
    fun `Deep Probe switches house when the other house has been seen more`() {
        val scenario = scenario {
            player1 {
                house(House.MARS)
                hand("deep-probe")
            }
            player2 {
                deck("valdr", "bumpsy", "troll", "krump", "dust-imp", "ember-imp", "tocsin", "pit-demon")
                discard("dust-imp", "ember-imp", "tocsin")
                hand("krump")
            }
        }
        scenario.run {
            play("deep-probe")
            // Brobnar now has the most unseen creatures: the Brobnar creature in hand is discarded
            assertThat(p2.hand).doesNotContain("krump")
        }
    }
}
