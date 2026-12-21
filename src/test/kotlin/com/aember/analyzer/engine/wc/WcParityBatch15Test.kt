package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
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
 * keyteki specs of 03-WC, parity batch 15: Lord Invidius, Logos Plant, Lesser Oxtet, Into the Night, Hyde, Helmsman
 * Spears, Harmonia, Gargantodon and Fyre Breath.
 */
class WcParityBatch15Test {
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

    // ---- lord-invidius
    private fun invidius(center: Boolean) = scenario {
        player1 {
            house(House.DIS)
            if (center) { inPlay("troll"); inPlay("lord-invidius"); inPlay("shooler") }
            else { inPlay("lord-invidius"); inPlay("troll"); inPlay("shooler") }
            deck(*filler)
        }
        player2 { inPlay("urchin"); inPlay("bad-penny"); inPlay("knoxx"); hand("collar-of-subordination"); deck(*filler) }
    }

    @Test
    fun `lord invidius gains no reap ability off the center`() {
        val s = invidius(false)
        val offered = s.picks("urchin")
        s.reap("lord-invidius")
        assertThat(offered).isEmpty()
        assertThat(s.p2.creatures).hasSize(3)
    }

    @Test
    fun `lord invidius takes control of an enemy flank creature and exhausts it`() {
        val s = invidius(true)
        val offered = s.picks("urchin")
        s.confirms(false) // the left flank
        s.reap("lord-invidius")
        assertThat(offered.single()).containsExactlyInAnyOrder("urchin", "knoxx")
        assertThat(s.p1.creatures.first().cardId).isEqualTo("urchin")
        val urchin = s.p1.creature("urchin")
        assertThat(urchin.controllerIndex).isEqualTo(0)
        assertThat(urchin.house).isEqualTo(House.DIS)
        assertThat(urchin.exhausted).isTrue()
    }

    @Test
    fun `lord invidius does not give the reap ability to other creatures`() {
        val s = invidius(true)
        val offered = s.picks("urchin")
        s.reap("shooler")
        assertThat(offered).isEmpty()
    }

    @Test
    fun `the taken creature keeps the Dis house across turns and loses it when control goes back`() {
        val s = invidius(true)
        s.picks("urchin")
        s.reap("lord-invidius")
        s.endTurn()
        assertThat(s.p1.creature("urchin").house).isEqualTo(House.DIS)
        s.chooseHouse(House.DIS)
        s.play("collar-of-subordination", target = s.p1.creature("urchin").instanceId)
        assertThat(s.p2.creatures.map { it.cardId }).contains("urchin")
        assertThat(s.p2.creature("urchin").house).isEqualTo(House.SHADOWS)
    }

    // ---- logos-plant
    private fun plant() = scenario {
        player1 { house(House.SHADOWS); inPlay("troll"); hand("logos-plant", "helper-bot"); deck(*filler) }
        player2 { inPlay("archimedes"); hand("dextre", "collar-of-subordination"); deck(*filler) }
    }

    @Test
    fun `logos plant gains 1A when either player chooses Logos`() {
        val s = plant()
        s.play("logos-plant")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `logos plant gains nothing for another house`() {
        val s = plant()
        s.play("logos-plant")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `logos plant gains for its new controller after control is taken`() {
        val s = plant()
        s.play("logos-plant")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("collar-of-subordination", target = s.p1.creature("logos-plant").instanceId)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // ---- lesser-oxtet
    private fun oxtet() = scenario {
        player1 { house(House.DIS); hand("lesser-oxtet", "phase-shift", "virtuous-works", "batdrone", "dextre", "batdrone"); deck(*filler) }
        player2 { amber(5); inPlay("zorg"); deck(*filler) }
    }

    @Test
    fun `lesser oxtet purges each card in hand when played`() {
        val s = oxtet()
        s.play("lesser-oxtet")
        assertThat(s.p1.hand).isEmpty()
        assertThat(s.p1.purged).hasSize(5)
    }

    @Test
    fun `lesser oxtet makes keys cost 3A more during the opponent's next turn`() {
        val s = oxtet()
        s.play("lesser-oxtet")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.endTurn()
        s.p2.amber = 6
        s.chooseHouse(House.DIS)
        s.reap("lesser-oxtet")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(CoreCardLibrary.create(), s.game, s.p2) + s.p2.keyCostNextTurnBonus).isEqualTo(9)
    }

    // ---- into-the-night. BLOCKED: the spec's Tachyon Manifold case (extra turn, later set).
    private fun night() = scenario {
        player1 { house(House.SHADOWS); inPlay("a-vinda"); inPlay("mooncurser"); inPlay("tantadlin"); hand("into-the-night"); deck(*filler) }
        player2 { inPlay("krump"); inPlay("bad-penny"); inPlay("urchin"); hand("troll"); deck(*filler) }
    }

    private fun Scenario.canFight(owner: PlayerState, id: String): Boolean {
        val creature = owner.creature(id)
        return ActionGenerator(CoreCardLibrary.create()).generate(game).filterIsInstance<UseCreatureAction>()
            .any { it.instanceId == creature.instanceId && it.useType is com.aember.analyzer.domain.engine.action.FightUse }
    }

    @Test
    fun `into the night stops enemy non-Shadows creatures from fighting`() {
        val s = night()
        s.play("into-the-night")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.canFight(s.p2, "krump")).isFalse()
    }

    @Test
    fun `into the night allows Shadows creatures to fight`() {
        val s = night()
        s.play("into-the-night")
        s.fight("a-vinda", "bad-penny")
        assertThat(s.p1.creature("a-vinda").damage).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.canFight(s.p2, "urchin")).isTrue()
    }

    // ---- hyde
    private fun hyde() = scenario {
        player1 { house(House.LOGOS); inPlay("hyde"); hand("velum", "dextre", "dextre", "dextre", "troll", "krump"); deck(*filler) }
        player2 { inPlay("groggins"); deck(*filler) }
    }

    @Test
    fun `hyde draws 1 card when Velum is not in play`() {
        val s = hyde()
        s.reap("hyde")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.hand).hasSize(7)
    }

    @Test
    fun `hyde draws 2 cards when Velum is in play`() {
        val s = hyde()
        s.play("velum")
        s.reap("hyde")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.hand).hasSize(7) // 6 - Velum + 2
    }

    @Test
    fun `hyde is destroyed when Velum is in hand or in play`() {
        val s = hyde()
        s.fight("hyde", "groggins")
        assertThat(s.p1.discard).contains("hyde")
        assertThat(s.p1.hand).contains("velum")
        val t = hyde()
        t.play("velum")
        t.fight("hyde", "groggins")
        assertThat(t.p1.discard).contains("hyde")
        assertThat(t.p1.creatures.map { it.cardId }).contains("velum")
    }

    @Test
    fun `hyde and Velum are archived when Velum is in the discard pile`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hyde"); discard("velum"); hand("dextre"); deck(*filler) }
            player2 { inPlay("groggins"); deck(*filler) }
        }
        s.fight("hyde", "groggins")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("hyde", "velum")
        assertThat(s.p1.creatures).isEmpty()
    }

    // ---- helmsman-spears. BLOCKED: the Scrap cases (Hazard Zerp, Brillix Ponder are later-set cards).
    private fun spears() = scenario {
        player1 { house(House.STAR_ALLIANCE); inPlay("helmsman-spears"); hand("soulkeeper", "tautau-vapors"); deck(*filler) }
        player2 { inPlay("nexus"); inPlay("troll"); inPlay("dodger"); deck(*filler) }
    }

    @Test
    fun `helmsman spears discards chosen cards and draws that many when reaping`() {
        val s = spears()
        val offered = s.chooses(listOf("soulkeeper"))
        s.reap("helmsman-spears")
        assertThat(offered.single()).containsExactly("soulkeeper", "tautau-vapors")
        assertThat(s.p1.discard).contains("soulkeeper")
        assertThat(s.p1.hand).contains("tautau-vapors")
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `helmsman spears discards and draws when fighting`() {
        val s = spears()
        s.chooses(listOf("soulkeeper", "tautau-vapors"))
        s.fight("helmsman-spears", "nexus")
        assertThat(s.p1.discard).contains("soulkeeper", "tautau-vapors")
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `helmsman spears may discard nothing`() {
        val s = spears()
        s.chooses(emptyList())
        s.reap("helmsman-spears")
        assertThat(s.p1.hand).containsExactly("soulkeeper", "tautau-vapors")
    }

    // ---- harmonia
    @Test
    fun `harmonia gains 1A for each creature played while there are more enemy creatures`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber(2); hand("rustgnawer", "dust-pixie", "dew-faerie", "duskwitch", "harmonia"); deck(*filler) }
            player2 { amber(2); inPlay("mother"); inPlay("brain-eater"); inPlay("dextre"); inPlay("daughter"); hand("remote-access"); deck(*filler) }
        }
        s.play("harmonia")
        assertThat(s.p1.amber).isEqualTo(3)
        s.play("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(6)
        s.play("rustgnawer")
        assertThat(s.p1.amber).isEqualTo(7)
        s.play("dew-faerie")
        assertThat(s.p1.amber).isEqualTo(7)
        s.play("duskwitch")
        assertThat(s.p1.amber).isEqualTo(7)
    }

    // ---- gargantodon. BLOCKED: Essence Entangler (a later-set card).
    @Test
    fun `gargantodon enters play stunned`() {
        val s = scenario {
            player1 { house(House.SAURIAN); amber(3); inPlay("eyegor"); inPlay("rustgnawer"); hand("gargantodon"); deck(*filler) }
            player2 { amber(4); inPlay("dextre"); inPlay("troll"); deck(*filler) }
        }
        s.play("gargantodon")
        assertThat(s.p1.creature("gargantodon").stun).isTrue()
    }

    @Test
    fun `gargantodon deals only 4 damage when fighting`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("gargantodon"); inPlay("rustgnawer"); deck(*filler) }
            player2 { inPlay("dextre"); inPlay("troll"); deck(*filler) }
        }
        s.p1.creature("gargantodon").stun = false
        s.fight("gargantodon", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
    }

    private fun gargOnP1() = scenario {
        player1 { house(House.SAURIAN); amber(3); inPlay("gargantodon"); inPlay("rustgnawer"); deck(*filler) }
        player2 { amber(4); hand("urchin", "magda-the-rat"); inPlay("dextre"); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `a steal is captured by a creature of the active player instead`() {
        val s = gargOnP1()
        val offered = s.picks("troll")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        assertThat(offered.single()).containsExactlyInAnyOrder("dextre", "troll", "urchin") // the active player's creatures, never Gargantodon
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `each amber of a steal is allocated to a creature of the active player`() {
        val s = gargOnP1()
        val offered = s.picks("troll", "troll")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.play("magda-the-rat")
        assertThat(offered).hasSize(2)
        assertThat(s.p2.creature("troll").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `a steal by the owner is captured by the owner's creatures`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(3); inPlay("gargantodon"); inPlay("rustgnawer"); hand("information-exchange", "cutthroat-research"); deck(*filler) }
            player2 { amber(8); hand("urchin", "magda-the-rat"); inPlay("dextre"); inPlay("troll"); deck(*filler) }
        }
        val offered = s.picks("gargantodon", "rustgnawer", "gargantodon")
        s.play("information-exchange")
        assertThat(offered.first()).containsExactlyInAnyOrder("gargantodon", "rustgnawer")
        assertThat(s.p1.creature("gargantodon").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(7)
    }

    @Test
    fun `each amber of a larger steal by the owner is allocated separately`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(3); inPlay("gargantodon"); inPlay("rustgnawer"); hand("cutthroat-research"); deck(*filler) }
            player2 { amber(8); inPlay("dextre"); inPlay("troll"); deck(*filler) }
        }
        s.picks("rustgnawer", "gargantodon")
        s.play("cutthroat-research")
        assertThat(s.p1.creature("rustgnawer").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("gargantodon").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // UNRESOLVED (Gargantodon stays unverified): the spec where Dodger fights Brend expects 3 captured amber and 3 left to the
    // opponent; ours also captures the 1A of Dodger's own Fight steal (4 and 2). keyteki cannot be run here to see why.

    @Test
    fun `amber stays with its owner when the active player has no creature to capture it`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(3); hand("life-for-a-life"); inPlay("dodger"); deck(*filler) }
            player2 { amber(3); hand("urchin", "magda-the-rat"); inPlay("gargantodon"); inPlay("brend-the-fanatic"); deck(*filler) }
        }
        s.picks("dodger", "brend-the-fanatic")
        s.play("life-for-a-life")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // ---- fyre-breath
    @Test
    fun `fyre breath gives +3 power and deals 2 damage to the neighbors of the creature it fights`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("fyre-breath"); inPlay("firespitter"); deck(*filler) }
            player2 { inPlay("valdr"); inPlay("troll"); inPlay("nexus"); deck(*filler) }
        }
        s.play("fyre-breath", target = s.p1.creature("firespitter").instanceId)
        assertThat(s.p1.creature("firespitter").power).isEqualTo(8)
        s.fight("firespitter", "troll")
        assertThat(s.p2.discard).contains("troll", "nexus")
        assertThat(s.p1.creature("firespitter").damage).isEqualTo(7)
        assertThat(s.p2.creature("valdr").damage).isEqualTo(3)
    }

    // BLOCKED: the spec where assault kills the defender before Fyre Breath's Before Fight (keyteki asks which interrupt goes first; ours resolves Before Fight first).
}
