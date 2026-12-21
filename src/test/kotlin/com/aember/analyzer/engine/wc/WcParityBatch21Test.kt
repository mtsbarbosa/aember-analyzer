package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 21: the cards that "may be played as an upgrade instead of a creature", Calv-1N and
 * Explo-Rover. Securi-Droid (MM) is the same mechanic and is not in the catalog.
 */
class WcParityBatch21Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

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

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    private fun Scenario.upgradeTargets(cardId: String): List<String> =
        ActionGenerator(CoreCardLibrary.create()).generate(game).filterIsInstance<PlayCardAction>()
            .filter { it.cardId == cardId && it.asUpgrade }.map { it.targetCreatureId!! }

    private fun Scenario.creaturePlays(cardId: String): List<PlayCardAction> =
        ActionGenerator(CoreCardLibrary.create()).generate(game).filterIsInstance<PlayCardAction>()
            .filter { it.cardId == cardId && !it.asUpgrade }

    // ---- calv-1n
    @Test
    fun `calv-1n draws a card when it reaps or fights`() {
        fun board() = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("captain-val-jericho"); inPlay("calv-1n"); deck(*filler) }
            player2 { inPlay("urchin"); inPlay("lamindra"); deck(*filler) }
        }
        val a = board()
        a.reap("calv-1n")
        assertThat(a.p1.hand).hasSize(2)
        val b = board()
        b.fight("calv-1n", "lamindra")
        assertThat(b.p1.hand).hasSize(2)
    }

    private fun jericho() = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("calv-1n", "medic-ingram"); inPlay("captain-val-jericho"); deck(*filler) }
        player2 { inPlay("urchin"); inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `calv-1n can be played as an upgrade`() {
        val s = jericho()
        s.playUpgrade("calv-1n", s.p1.creature("captain-val-jericho").instanceId)
        assertThat(s.p1.creature("captain-val-jericho").upgrades.map { it.cardId }).containsExactly("calv-1n")
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("calv-1n")
    }

    @Test
    fun `calv-1n as an upgrade gives its host Fight and Reap draw`() {
        val reap = jericho()
        reap.playUpgrade("calv-1n", reap.p1.creature("captain-val-jericho").instanceId)
        reap.reap("captain-val-jericho")
        assertThat(reap.p1.hand).hasSize(2)
        val fight = jericho()
        fight.playUpgrade("calv-1n", fight.p1.creature("captain-val-jericho").instanceId)
        fight.fight("captain-val-jericho", "lamindra")
        assertThat(fight.p1.hand).hasSize(2)
    }

    // ---- explo-rover
    private fun rover() = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("niffle-ape", "explo-rover", "nature-s-call", "masterplan", "medic-ingram", "commander-chan"); inPlay("dust-pixie"); deck(*filler) }
        player2 { inPlay("umbra"); artifact("lifeward"); artifact("quixxle-stone"); deck(*filler) }
    }

    @Test
    fun `explo-rover is played as a creature that has skirmish`() {
        val s = rover()
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(s.creaturePlays("explo-rover")).isNotEmpty()
        s.play("explo-rover")
        val r = s.p1.creature("explo-rover")
        assertThat(r.type.name).isEqualTo("CREATURE")
        assertThat(r.keywords).containsKey("skirmish")
        s.endTurn(); s.chooseHouse(House.SHADOWS); s.endTurn(); s.chooseHouse(House.STAR_ALLIANCE)
        s.fight("explo-rover", "umbra")
        assertThat(r.damage).isEqualTo(0)
        assertThat(s.p2.discard).contains("umbra")
    }

    @Test
    fun `explo-rover as an upgrade grants skirmish to its host only`() {
        val s = rover()
        assertThat(s.p1.creature("dust-pixie").keywords).doesNotContainKey("skirmish")
        s.play("commander-chan")
        assertThat(s.p1.creature("commander-chan").keywords).doesNotContainKey("skirmish")
        s.playUpgrade("explo-rover", s.p1.creature("dust-pixie").instanceId)
        val pixie = s.p1.creature("dust-pixie")
        assertThat(pixie.upgrades.map { it.cardId }).containsExactly("explo-rover")
        assertThat(pixie.upgrades.single().type.name).isEqualTo("UPGRADE")
        assertThat(pixie.keywords).containsKey("skirmish")
        assertThat(s.p1.creature("commander-chan").keywords).doesNotContainKey("skirmish")
        s.endTurn(); s.chooseHouse(House.SHADOWS); s.endTurn(); s.chooseHouse(House.UNTAMED)
        s.fight("dust-pixie", "umbra")
        assertThat(s.p1.creature("dust-pixie").damage).isEqualTo(0)
        assertThat(s.p2.creature("umbra").damage).isEqualTo(1)
    }

    @Test
    fun `other creatures cannot be played as upgrades`() {
        val s = rover()
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(s.upgradeTargets("niffle-ape")).isEmpty()
        assertThat(s.upgradeTargets("explo-rover")).containsExactly(s.p1.creature("dust-pixie").instanceId)
    }

    @Test
    fun `explo-rover becomes a creature card again after the upgrade leaves play`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("explo-rover"); inPlay("troll"); inPlay("lieutenant-khrkhar"); deck(*filler) }
            player2 { inPlay("umbra"); deck(*filler) }
        }
        s.playUpgrade("explo-rover", s.p1.creature("troll").instanceId)
        s.p1.creature("troll").damage = 8
        s.reap("lieutenant-khrkhar")
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("troll")
        assertThat(s.p1.discard).contains("explo-rover")
        assertThat(CoreCardLibrary.create().cardData("explo-rover")!!.type.name).isEqualTo("CREATURE")
    }

    @Test
    fun `explo-rover can still be played as an upgrade when creatures cannot be played`() {
        val lifeward = rover()
        lifeward.endTurn(); lifeward.chooseHouse(House.DIS)
        lifeward.useAbility("lifeward", "Omni")
        lifeward.endTurn(); lifeward.chooseHouse(House.STAR_ALLIANCE)
        assertThat(lifeward.creaturePlays("medic-ingram")).isEmpty()
        assertThat(lifeward.creaturePlays("explo-rover")).isEmpty()
        assertThat(lifeward.upgradeTargets("explo-rover")).containsExactly(lifeward.p1.creature("dust-pixie").instanceId)
        lifeward.playUpgrade("explo-rover", lifeward.p1.creature("dust-pixie").instanceId)
        assertThat(lifeward.p1.creature("dust-pixie").upgrades.map { it.cardId }).containsExactly("explo-rover")
    }

    @Test
    fun `explo-rover can still be played as an upgrade under Quixxle Stone`() {
        val s = rover()
        s.play("medic-ingram")
        assertThat(s.creaturePlays("commander-chan")).isEmpty()
        assertThat(s.creaturePlays("explo-rover")).isEmpty()
        assertThat(s.upgradeTargets("explo-rover")).containsExactlyInAnyOrder(
            s.p1.creature("dust-pixie").instanceId, s.p1.creature("medic-ingram").instanceId)
        s.playUpgrade("explo-rover", s.p1.creature("dust-pixie").instanceId)
        assertThat(s.p1.creature("dust-pixie").upgrades.map { it.cardId }).containsExactly("explo-rover")
    }

    // BLOCKED (engine): the two Masterplan cases. A card played from beneath Masterplan is played as a creature here ('is not an
    // upgrade if played under masterplan' holds), but keyteki lets the player choose "Play this upgrade" there too.
    // Securi-Droid (MM) has the same upgrade mode and no card of ours: LATER-SET, see docs/fidelity/wc-later-set-notes.md.
}
