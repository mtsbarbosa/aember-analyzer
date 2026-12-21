package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 6: Odoac the Patrician, Etaromme, Commander Chan, Chain Gang and Buzzle.
 * BLOCKED: Snag (its specs need a token creature, an upgrade that changes a house and Tachyon Manifold).
 */
class WcParityBatch6Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()
    private fun action(id: String) = CoreCardLibrary.create().scriptFor(id).actionAbilities().single()

    /** Answers the creature prompts in order and records the options. */
    private fun Scenario.pick(vararg ids: String): MutableList<List<String>> {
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

    // ---- odoac-the-patrician
    private fun odoac(p1Amber: Int) = scenario {
        player1 { house(House.LOGOS); hand("phase-shift", "bumpsy", "dextre", "urchin"); deck(*filler) }
        player2 { house(House.SAURIAN); amber(4); hand("odoac-the-patrician"); deck(*filler) }
    }.also { it.p1.amber = p1Amber }

    @Test
    fun `odoac does not stop a steal when it holds no amber`() {
        val s = odoac(0)
        s.endTurn(); s.chooseHouse(House.SAURIAN)
        s.play("odoac-the-patrician")
        assertThat(s.p2.amber).isEqualTo(4)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `odoac stops a steal while it holds amber`() {
        val s = odoac(1)
        s.endTurn(); s.chooseHouse(House.SAURIAN)
        s.play("odoac-the-patrician")
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.amber).isEqualTo(0)
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // ---- etaromme
    @Test
    fun `etaromme destroys itself when it is the only creature`() {
        val s = scenario { player1 { house(House.DIS); inPlay("etaromme"); hand("shooler"); deck(*filler) }; player2 { amber(3); deck(*filler) } }
        val offered = s.pick("etaromme")
        s.reap("etaromme")
        assertThat(offered[0]).containsExactly("etaromme")
        assertThat(s.p1.discard).contains("etaromme")
    }

    @Test
    fun `etaromme can pick any creature of the house with the most`() {
        val s = scenario { player1 { house(House.DIS); inPlay("etaromme"); hand("shooler"); deck(*filler) }; player2 { amber(3); deck(*filler) } }
        s.play("shooler")
        val offered = s.pick("shooler")
        s.reap("etaromme")
        assertThat(offered[0]).containsExactlyInAnyOrder("etaromme", "shooler")
        assertThat(s.p1.discard).contains("shooler")
        assertThat(s.p1.creatures.map { it.cardId }).contains("etaromme")
    }

    @Test
    fun `etaromme takes a Logos creature when Logos has the most`() {
        val s = scenario { player1 { house(House.DIS); inPlay("etaromme"); inPlay("archimedes"); inPlay("helper-bot"); inPlay("troll"); deck(*filler) }; player2 { amber(3); inPlay("lamindra"); deck(*filler) } }
        val offered = s.pick("archimedes")
        s.reap("etaromme")
        assertThat(offered[0]).containsExactlyInAnyOrder("archimedes", "helper-bot")
        assertThat(s.p1.discard).contains("archimedes")
    }

    @Test
    fun `etaromme with a tie offers every creature of the tied houses`() {
        val s = scenario { player1 { house(House.DIS); inPlay("etaromme"); inPlay("dextre"); inPlay("krump"); inPlay("troll"); deck(*filler) }; player2 { amber(3); inPlay("lamindra"); inPlay("shadow-self"); deck(*filler) } }
        val offered = s.pick("shadow-self")
        s.reap("etaromme")
        assertThat(offered[0]).containsExactlyInAnyOrder("krump", "troll", "lamindra", "shadow-self")
        assertThat(s.p2.discard).contains("shadow-self")
    }

    // ---- commander-chan
    private fun chan() = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(0); inPlay("commander-remiel"); inPlay("commander-chan"); inPlay("lieutenant-khrkhar"); deck(*filler) }
        player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer"); inPlay("dust-pixie"); deck(*filler) }
    }

    @Test
    fun `commander chan uses a ready friendly creature when it reaps`() {
        val s = chan()
        s.reap("lieutenant-khrkhar")
        val offered = s.pick("commander-remiel")
        s.reap("commander-chan")
        assertThat(offered[0]).containsExactly("commander-remiel")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `commander chan uses a ready friendly creature when it fights`() {
        val s = chan()
        s.reap("lieutenant-khrkhar")
        val offered = s.pick("commander-remiel")
        s.fight("commander-chan", "dust-pixie")
        assertThat(offered[0]).containsExactly("commander-remiel")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.discard).contains("dust-pixie")
    }

    // ---- chain-gang
    @Test
    fun `chain gang readies when subtle chain is played and shuffles it back with its action`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(4); hand("subtle-chain", "virtuous-works", "chuff-ape"); inPlay("chain-gang"); inPlay("mindwarper"); inPlay("blypyp"); deck(*filler) }
            player2 { amber(5); hand("mother"); deck(*filler) }
        }
        s.reap("chain-gang")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p1.creature("chain-gang").exhausted).isTrue()
        s.play("subtle-chain")
        assertThat(s.p2.discard).contains("mother")
        assertThat(s.p1.discard).contains("subtle-chain")
        assertThat(s.p1.creature("chain-gang").exhausted).isFalse()
        s.useAbility("chain-gang", action("chain-gang"))
        assertThat(s.p1.library).contains("subtle-chain")
        assertThat(s.p1.discard).doesNotContain("subtle-chain")
        assertThat(s.p1.amber).isEqualTo(7)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `chain gang steals even with no subtle chain`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(4); inPlay("chain-gang"); deck(*filler) }
            player2 { amber(5); deck(*filler) }
        }
        s.useAbility("chain-gang", action("chain-gang"))
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // ---- buzzle
    private fun buzzlePlay() = scenario {
        player1 { house(House.DIS); hand("buzzle"); inPlay("dust-imp"); discard("pitlord", "hand-of-dis"); deck(*filler) }
        player2 { inPlay("batdrone"); deck(*filler) }
    }

    private fun buzzleFight() = scenario {
        player1 { house(House.DIS); inPlay("dust-imp"); inPlay("buzzle"); inPlay("overlord-greking"); discard("pitlord", "hand-of-dis"); deck(*filler) }
        player2 { inPlay("batdrone"); deck(*filler) }
    }

    @Test
    fun `buzzle played may purge a neighbor and then readies`() {
        val s = buzzlePlay()
        s.confirms(true)
        val offered = s.pick("dust-imp")
        s.play("buzzle")
        assertThat(offered[0]).containsExactly("dust-imp")
        assertThat(s.p1.purged).contains("dust-imp")
        assertThat(s.p1.creature("buzzle").exhausted).isFalse()
    }

    @Test
    fun `buzzle played may decline to purge`() {
        val s = buzzlePlay()
        s.confirms(false)
        s.play("buzzle")
        assertThat(s.p1.creatures.map { it.cardId }).contains("dust-imp")
        assertThat(s.p1.creature("buzzle").exhausted).isTrue()
    }

    @Test
    fun `buzzle fighting may purge either neighbor`() {
        val s = buzzleFight()
        s.confirms(true)
        val offered = s.pick("overlord-greking")
        s.fight("buzzle", "batdrone")
        assertThat(offered[0]).containsExactlyInAnyOrder("dust-imp", "overlord-greking")
        assertThat(s.p1.purged).contains("overlord-greking")
        assertThat(s.p1.creature("buzzle").exhausted).isFalse()
        assertThat(s.p2.discard).contains("batdrone")
    }

    @Test
    fun `buzzle does not ready when it purges a warded creature`() {
        val s = buzzleFight()
        s.p1.creature("overlord-greking").ward = true
        s.confirms(true)
        s.pick("overlord-greking")
        s.fight("buzzle", "batdrone")
        assertThat(s.p1.creature("overlord-greking").ward).isFalse()
        assertThat(s.p1.creatures.map { it.cardId }).contains("overlord-greking")
        assertThat(s.p1.creature("buzzle").exhausted).isTrue()
        assertThat(s.p2.discard).contains("batdrone")
    }

    @Test
    fun `buzzle fighting may decline to purge`() {
        val s = buzzleFight()
        s.confirms(false)
        s.fight("buzzle", "batdrone")
        assertThat(s.p1.creature("buzzle").exhausted).isTrue()
        assertThat(s.p1.creatures).hasSize(3)
    }
}
