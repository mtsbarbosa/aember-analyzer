package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** "For each ..." cards that the generator collapsed into a single fixed effect. */
class AnomalyBatch5Test {
    @Test
    fun `Routine Job steals one plus one per copy in the discard`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("routine-job"); discard("routine-job", "routine-job") }
            player2 { amber(6) }
        }
        s.run {
            play("routine-job")
            assertThat(p2.amber).isEqualTo(3)
        }
    }

    @Test
    fun `Routine Job alone steals exactly one`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("routine-job") }
            player2 { amber(6) }
        }
        s.run {
            play("routine-job")
            assertThat(p2.amber).isEqualTo(5)
        }
    }

    @Test
    fun `One Last Job purges friendly Shadows creatures and steals per creature`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("one-last-job"); inPlay("dodger"); inPlay("urchin"); inPlay("troll") }
            player2 { amber(6) }
        }
        s.run {
            play("one-last-job")
            assertThat(p1.creatures.map { it.cardId }).containsExactly("troll")
            assertThat(p1.purged).contains("dodger", "urchin")
            assertThat(p2.amber).isEqualTo(4)
        }
    }

    @Test
    fun `Phylyx drains one amber per other friendly Mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("phylyx-the-disintegrator"); inPlay("blypyp"); inPlay("zorg") }
            player2 { amber(5) }
        }
        s.run {
            useAbility("phylyx-the-disintegrator", "Your opponent loses 1A for each other friendly Mars creature")
            assertThat(p2.amber).isEqualTo(3)
        }
    }

    @Test
    fun `Psychic Network steals per ready Mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); hand("psychic-network"); inPlay("blypyp"); inPlay("zorg", exhausted = true); inPlay("tunk") }
            player2 { amber(5) }
        }
        s.run {
            play("psychic-network")
            assertThat(p2.amber).isEqualTo(3)
        }
    }

    @Test
    fun `Mothership Support deals 2D per ready Mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); hand("mothership-support"); inPlay("blypyp"); inPlay("tunk") }
            player2 { inPlay("troll") }
        }
        s.run {
            play("mothership-support")
            assertThat(p2.creatures.single().damage).isEqualTo(4)
        }
    }

    @Test
    fun `Uxlyx archives an enemy creature that returns to its owner's hand`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("uxlyx-the-zookeeper") }
            player2 { inPlay("troll") }
        }
        s.run {
            reap("uxlyx-the-zookeeper")
            assertThat(p2.creatures).isEmpty()
            assertThat(p1.archives).contains("troll")
            assertThat(p1.abductedCardIds).contains("troll")
        }
    }

    @Test
    fun `John Smyth readies a non-Agent Mars creature but not himself`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("john-smyth"); inPlay("blypyp", exhausted = true) }
        }
        s.run {
            reap("john-smyth")
            assertThat(p1.creatures.first { it.cardId == "blypyp" }.exhausted).isFalse()
            assertThat(p1.creatures.first { it.cardId == "john-smyth" }.exhausted).isTrue()
        }
    }

    @Test
    fun `Arise only returns creatures, not other cards of the house`() {
        val s = scenario {
            player1 { house(House.DIS); hand("arise"); discard("dust-imp", "ember-imp", "bumpsy", "punch") }
        }
        s.run {
            play("arise")
            assertThat(p1.hand).contains("dust-imp")
            assertThat(p1.discard).doesNotContain("dust-imp")
            assertThat(p1.chains).isEqualTo(1)
        }
    }

    @Test
    fun `Arise gains its chain even when the discard pile has no creature`() {
        val s = scenario {
            player1 { house(House.DIS); hand("arise"); discard("punch") }
        }
        s.run {
            play("arise")
            assertThat(p1.chains).isEqualTo(1)
        }
    }

    @Test
    fun `Masterplan does not crash when the stacked artifact cannot pay Customs Office`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("masterplan", "mighty-javelin"); amber(1) }
            player2 { artifact("customs-office") }
        }
        s.run {
            play("masterplan")
            p1.amber = 0
            useAbility("masterplan", "Omni")
            assertThat(p1.artifacts.map { it.cardId }).doesNotContain("mighty-javelin")
            assertThat(p1.discard).contains("mighty-javelin")
        }
    }
}
