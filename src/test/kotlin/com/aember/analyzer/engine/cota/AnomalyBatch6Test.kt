package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Previously PARTIAL/APPROXIMATED cards brought to their full text. */
class AnomalyBatch6Test {
    @Test
    fun `Longfused Mines spares flank creatures`() {
        val s = scenario {
            player1 { house(House.DIS); artifact("longfused-mines") }
            player2 { inPlay("dodger"); inPlay("bumpsy"); inPlay("urchin") }
        }
        s.run {
            useAbility("longfused-mines", "Omni")
            assertThat(p2.creatures.first { it.cardId == "bumpsy" }.damage).isEqualTo(3)
            assertThat(p2.creatures.first { it.cardId == "dodger" }.damage).isEqualTo(0)
            assertThat(p2.creatures.first { it.cardId == "urchin" }.damage).isEqualTo(0)
        }
    }

    @Test
    fun `Custom Virus purges a hand creature and destroys creatures sharing a trait`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("custom-virus"); hand("dodger"); inPlay("troll") }
            player2 { inPlay("urchin"); inPlay("bumpsy") }
        }
        s.run {
            useAbility("custom-virus", "Omni")
            assertThat(p1.purged).contains("dodger")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("bumpsy")
            assertThat(p1.creatures.map { it.cardId }).containsExactly("troll")
        }
    }

    @Test
    fun `Giant Sloth cannot be used until an Untamed card was discarded`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("giant-sloth"); hand("niffle-ape") }
        }
        s.run {
            chooseHouse(House.UNTAMED)
            val before = p1.amber
            val sloth = p1.creatures.single()
            assertThat(game.let { com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(it) }
                .filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()).isEmpty()
            discard("niffle-ape")
            assertThat(com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game)
                .filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()).isNotEmpty()
            assertThat(sloth).isNotNull
            assertThat(p1.amber).isEqualTo(before)
        }
    }

    @Test
    fun `Finishing Blow destroys a damaged creature and steals`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("finishing-blow") }
            player2 { inPlay("troll", damage = 2); inPlay("bumpsy"); amber(3) }
        }
        s.run {
            play("finishing-blow")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("bumpsy")
            assertThat(p2.amber).isEqualTo(2)
        }
    }

    @Test
    fun `Finishing Blow does nothing without a damaged creature`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("finishing-blow") }
            player2 { inPlay("troll"); amber(3) }
        }
        s.run {
            play("finishing-blow")
            assertThat(p2.creatures).hasSize(1)
            assertThat(p2.amber).isEqualTo(3)
        }
    }

    @Test
    fun `Master of 1 only destroys power-1 creatures`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("master-of-1") }
            player2 { inPlay("urchin"); inPlay("troll") }
        }
        s.run {
            reap("master-of-1")
            assertThat(p2.creatures.map { it.cardId }).containsExactly("troll")
        }
    }

    @Test
    fun `Glorious Few gains per excess enemy creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("glorious-few"); inPlay("troll") }
            player2 { inPlay("dodger"); inPlay("bumpsy"); inPlay("urchin") }
        }
        s.run {
            val before = p1.amber
            play("glorious-few")
            assertThat(p1.amber - before).isEqualTo(2)
        }
    }

    @Test
    fun `Troop Call returns Niffle creatures from play and discard`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("troop-call"); inPlay("niffle-ape"); inPlay("snufflegator"); discard("niffle-queen") }
        }
        s.run {
            play("troop-call")
            assertThat(p1.hand).contains("niffle-ape", "niffle-queen")
            assertThat(p1.creatures.map { it.cardId }).containsExactly("snufflegator")
        }
    }

    @Test
    fun `Martians Make Bad Allies purges non-Mars creatures from hand`() {
        val s = scenario {
            player1 { house(House.MARS); hand("martians-make-bad-allies", "troll", "tunk", "dodger") }
        }
        s.run {
            val before = p1.amber
            play("martians-make-bad-allies")
            assertThat(p1.purged).contains("troll", "dodger")
            assertThat(p1.hand).containsExactly("tunk")
            assertThat(p1.amber - before).isGreaterThanOrEqualTo(2)
        }
    }

    @Test
    fun `Total Recall gains per ready creature and returns them`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("total-recall"); inPlay("dodger"); inPlay("troll", exhausted = true) }
        }
        s.run {
            val before = p1.amber
            play("total-recall")
            assertThat(p1.creatures).isEmpty()
            assertThat(p1.hand).contains("dodger", "troll")
            assertThat(p1.amber).isGreaterThan(before)
        }
    }

    @Test
    fun `Clear Mind unstuns every friendly creature`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("clear-mind"); inPlay("dodger", stunned = true); inPlay("troll", stunned = true) }
        }
        s.run {
            play("clear-mind")
            assertThat(p1.creatures.none { it.stun }).isTrue()
        }
    }

    @Test
    fun `Key Hammer unforges the opponent key and gives them 6 amber`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("key-hammer") }
            player2 { keys(1); amber(0) }
        }
        s.run {
            p2.forgedKeyLastTurn = true
            play("key-hammer")
            assertThat(p2.keys).isEqualTo(0)
            assertThat(p2.amber).isEqualTo(6)
        }
    }

    @Test
    fun `Gongoozle makes the owner discard when the target survives`() {
        val s = scenario {
            player1 { house(House.DIS); hand("gongoozle") }
            player2 { inPlay("troll"); hand("dodger") }
        }
        s.run {
            play("gongoozle")
            assertThat(p2.creatures.single().damage).isEqualTo(3)
            assertThat(p2.hand).isEmpty()
        }
    }

    @Test
    fun `Duma heals friends and draws when destroyed`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("duma-the-martyr"); inPlay("troll", damage = 5); deck("dodger", "urchin", "bumpsy") }
            player2 { inPlay("krump") }
        }
        s.run {
            fight("duma-the-martyr", "krump")
            assertThat(p1.creatures.single { it.cardId == "troll" }.damage).isEqualTo(0)
            assertThat(p1.hand).hasSize(2)
        }
    }

    @Test
    fun `Oath of Poverty trades artifacts for amber`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("oath-of-poverty"); artifact("mighty-javelin"); artifact("screechbomb") }
        }
        s.run {
            val before = p1.amber
            play("oath-of-poverty")
            assertThat(p1.artifacts).isEmpty()
            assertThat(p1.amber - before).isGreaterThanOrEqualTo(4)
        }
    }

    @Test
    fun `One Stood Against Many fights three different creatures with one attacker`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("one-stood-against-many"); inPlay("troll") }
            player2 { inPlay("dodger"); inPlay("dust-imp"); inPlay("ember-imp"); inPlay("snufflegator") }
        }
        s.run {
            play("one-stood-against-many")
            assertThat(p2.creatures).hasSize(1)
        }
    }

    @Test
    fun `Experimental Therapy is stunned and exhausted on play`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("experimental-therapy"); inPlay("troll") }
        }
        s.run {
            play("experimental-therapy", target = "troll#0-1")
            val c = p1.creatures.single()
            assertThat(c.stun).isTrue()
            assertThat(c.exhausted).isTrue()
        }
    }

    @Test
    fun `Anger really fights`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("anger"); inPlay("troll", exhausted = true) }
            player2 { inPlay("dodger") }
        }
        s.run {
            play("anger")
            assertThat(p2.creatures).isEmpty()
        }
    }
}
