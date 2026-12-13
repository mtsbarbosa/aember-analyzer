package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Anomaly-fix batch 28: keyteki audit of the cards that ran on raw generator output. */
class GeneratedCardAuditTest {

    @Test
    fun `full moon pays for each creature played afterwards this turn`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("full-moon", "dew-faerie", "snufflegator") }
            player2 { house(House.DIS) }
        }
        s.run {
            play("full-moon")
            assertThat(p1.amber).isEqualTo(0)
            play("dew-faerie")
            play("snufflegator")
            assertThat(p1.amber).isEqualTo(2)
        }
    }

    @Test
    fun `crystal hive pays for each reap this turn`() {
        val s = scenario {
            player1 { house(House.MARS); artifact("crystal-hive"); inPlay("zorg"); inPlay("mindwarper") }
            player2 { house(House.DIS) }
        }
        s.run {
            useAbility("crystal-hive", "For the remainder of the turn gain 1A each time a creature reaps")
            assertThat(p1.amber).isEqualTo(0)
            reap("zorg")
            reap("mindwarper")
            assertThat(p1.amber).isEqualTo(4)
        }
    }

    @Test
    fun `grabber jammer raises the opponent's key cost and captures on itself`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("grabber-jammer"); inPlay("zorg") }
            player2 { house(House.DIS); amber(3) }
        }
        s.run {
            assertThat(ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), game, p2)).isEqualTo(7)
            assertThat(ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), game, p1)).isEqualTo(6)
            reap("grabber-jammer")
            assertThat(p1.creatures.first { it.cardId == "grabber-jammer" }.capturedAmber).isEqualTo(1)
        }
    }

    @Test
    fun `dominator bauble really uses the creature`() {
        val s = scenario {
            player1 { house(House.DIS); artifact("dominator-bauble"); inPlay("dew-faerie") }
            player2 { house(House.SHADOWS) }
        }
        s.run {
            useAbility("dominator-bauble", "Use a friendly creature")
            // Dew Faerie reaps off-house: 1 for the reap + 1 for its Reap ability.
            assertThat(p1.amber).isEqualTo(2)
            assertThat(p1.creatures.first().exhausted).isTrue()
        }
    }

    @Test
    fun `ulyq megamouth only uses a non-Mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("ulyq-megamouth"); inPlay("zorg"); inPlay("dew-faerie") }
            player2 { house(House.DIS) }
        }
        s.run {
            reap("ulyq-megamouth")
            assertThat(p1.creatures.first { it.cardId == "zorg" }.exhausted).isFalse()
            assertThat(p1.creatures.first { it.cardId == "dew-faerie" }.exhausted).isTrue()
            assertThat(p1.amber).isEqualTo(3)
        }
    }

    @Test
    fun `anger fights through the real fight path and respects taunt`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("anger"); inPlay("troll", exhausted = true) }
            player2 { house(House.SANCTUM); inPlay("dew-faerie"); inPlay("champion-anaphiel"); inPlay("urchin") }
        }
        s.run {
            play("anger")
            // Anaphiel's taunt protects its neighbors, so Troll (8) must fight Anaphiel (6): it dies.
            assertThat(p2.creatures.map { it.cardId }).doesNotContain("champion-anaphiel")
            assertThat(p2.creatures.map { it.cardId }).contains("dew-faerie", "urchin")
            assertThat(p1.creatures.first().exhausted).isTrue()
        }
    }

    @Test
    fun `wild wormhole plays the real top card`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("wild-wormhole"); deck("punch") }
            player2 { house(House.DIS); inPlay("dust-imp") }
        }
        s.run {
            play("wild-wormhole")
            // Wild Wormhole's pip + Punch's pip, and Punch kills Dust Imp (whose Destroyed gives the opponent 2).
            assertThat(p1.amber).isEqualTo(2)
            assertThat(p1.creatures).isEmpty()
            assertThat(p2.creatures).isEmpty()
            assertThat(p1.discard).contains("punch")
        }
    }

    @Test
    fun `lights out returns exactly two enemy creatures`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("lights-out") }
            player2 { house(House.DIS); inPlay("dust-imp"); inPlay("troll"); inPlay("zorg") }
        }
        s.run {
            play("lights-out")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("dust-imp")
            assertThat(p2.hand).contains("troll", "zorg")
        }
    }

    @Test
    fun `filtered removal respects power and flank`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("oubliette") }
            player2 { house(House.DIS); inPlay("troll"); inPlay("dust-imp") }
        }
        s.run {
            play("oubliette")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("troll")
            assertThat(p2.purged).contains("dust-imp")
        }
        val hand = scenario {
            player1 { house(House.DIS); hand("hand-of-dis") }
            player2 { house(House.SANCTUM); inPlay("troll"); inPlay("dust-imp"); inPlay("urchin") }
        }
        hand.run {
            play("hand-of-dis")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("troll", "urchin")
        }
    }

    @Test
    fun `master of 3 never destroys our own creature or a creature of other power`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("master-of-3"); inPlay("urchin") }
            player2 { house(House.SANCTUM); inPlay("troll") }
        }
        s.run {
            reap("master-of-3")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("troll")
            assertThat(p1.creatures).hasSize(2)
        }
    }

    @Test
    fun `conditional steals need their condition`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("lifeweb", "stampede") }
            player2 { house(House.DIS); amber(5) }
        }
        s.run {
            play("lifeweb")
            play("stampede")
            assertThat(p1.amber).isEqualTo(2) // only the two amber pips
            assertThat(p2.amber).isEqualTo(5)
        }
    }

    @Test
    fun `regrowth only returns creatures and mighty lance hits a neighbor`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("regrowth"); discard("dew-faerie", "punch") }
            player2 { house(House.DIS) }
        }
        s.run {
            play("regrowth")
            assertThat(p1.hand).contains("dew-faerie").doesNotContain("punch")
        }
        val lance = scenario {
            player1 { house(House.SANCTUM); hand("mighty-lance") }
            player2 { house(House.DIS); inPlay("dust-imp"); inPlay("urchin"); inPlay("troll") }
        }
        lance.run {
            play("mighty-lance")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("troll")
        }
    }
}
