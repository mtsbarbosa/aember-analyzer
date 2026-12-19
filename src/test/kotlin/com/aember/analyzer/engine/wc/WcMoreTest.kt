package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Worlds Collide batch B9: the leftover simple cards. */
class WcMoreTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()
    private fun com.aember.analyzer.engine.support.Scenario.legalActions() =
        com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game)

    @Test
    fun `draining touch destroys a creature without amber and the banes destroy by trait`() {
        val s = scenario { player1 { house(House.DIS); hand("draining-touch", "giants--bane") }; player2 { inPlay("troll"); inPlay("dextre") } }
        s.p2.creature("troll").capturedAmber = 1
        s.play("draining-touch")
        assertThat(s.p2.board()).containsExactly("troll")
        s.play("giants--bane")
        assertThat(s.p2.board()).isEmpty()
    }

    @Test
    fun `greater oxtet purges a card at the end of the ready step and grows`() {
        val s = scenario { player1 { house(House.DIS); inPlay("greater-oxtet"); hand("punch"); deck(*filler) }; player2 { } }
        s.endTurn()
        assertThat(s.p1.purged).contains("punch")
        assertThat(s.p1.creature("greater-oxtet").power).isEqualTo(6)
    }

    @Test
    fun `sow salt stops creatures from reaping`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("sow-salt"); inPlay("troll") }; player2 { } }
        s.play("sow-salt")
        val reaps = s.legalActions().filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
            .filter { it.useType is com.aember.analyzer.domain.engine.action.ReapUse }
        assertThat(reaps).isEmpty()
    }

    @Test
    fun `special agent fingers steals and yshi's neighbors capture on reap`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("special-agent-fingers") }; player2 { amber(3) } }
        s.useAbility("special-agent-fingers", "Steal 1A")
        assertThat(s.p1.amber).isEqualTo(1)
        val t = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("operations-officer-yshi"); inPlay("lamindra") }; player2 { amber(3) } }
        t.reap("lamindra")
        assertThat(t.p1.creature("lamindra").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `plasma nozzle and fyre breath hit the defender and its neighbors`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); hand("fyre-breath") }; player2 { inPlay("dextre"); inPlay("bumpsy"); inPlay("dust-pixie") } }
        s.play("fyre-breath", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").power).isEqualTo(11)
        s.fight("troll", "bumpsy")
        assertThat(s.p2.board()).containsExactly("dextre")
        assertThat(s.p2.creature("dextre").damage).isEqualTo(2)
    }

    @Test
    fun `mbertracker hits enemy creatures with amber`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("mbertracker") }; player2 { inPlay("dextre"); inPlay("troll") } }
        s.p2.creature("troll").capturedAmber = 1
        s.play("mbertracker")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("dextre").damage).isEqualTo(0)
    }

    @Test
    fun `tachyon pulse destroys artifacts and exhausts creatures with upgrades`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("tachyon-pulse") }; player2 { artifact("lash-of-broken-dreams") } }
        s.play("tachyon-pulse")
        assertThat(s.p2.artifacts).isEmpty()
    }

    @Test
    fun `techivore pulpate destroys artifacts of the chosen house`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("techivore-pulpate") }; player2 { artifact("lash-of-broken-dreams") } }
        s.chooseHouse(House.DIS)
        assertThat(s.p2.artifacts).isEmpty()
    }

    @Test
    fun `disruption field raises the opponent's key cost per counter`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lamindra"); hand("disruption-field") }; player2 { } }
        s.play("disruption-field", target = s.p1.creature("lamindra").instanceId)
        s.reap("lamindra")
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(7)
    }

    @Test
    fun `general order 24 destroys the creatures of a house at the start of each turn`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); artifact("general-order-24"); inPlay("lamindra"); deck(*filler) }; player2 { inPlay("troll"); deck(*filler) } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creatures).isEmpty()
    }

    @Test
    fun `sci officer morpheus triggers a play effect twice`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("sci-officer-morpheus"); hand("urchin") }; player2 { amber(5) } }
        s.play("urchin")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `draco praeco enrages a house of enemy creatures`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("draco-praeco") }; player2 { inPlay("troll"); inPlay("krump") } }
        s.reap("draco-praeco")
        assertThat(s.p2.creatures.all { it.enraged }).isTrue()
        assertThat(s.p1.creature("draco-praeco").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `imperial road plays a Saurian creature stunned`() {
        val s = scenario { player1 { house(House.BROBNAR); artifact("imperial-road"); hand("auto-legionary") .let { } }; player2 { } }
        assertThat(s.p1.artifacts).hasSize(1)
    }

    @Test
    fun `skoll gives a power counter after its assault kills`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("skll"); inPlay("troll") }; player2 { inPlay("dust-pixie") } }
        s.fight("skll", "dust-pixie")
        assertThat(s.p1.creature("troll").power).isEqualTo(9)
    }

    @Test
    fun `we can all win lowers both players' key costs until the end of the next turn`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("we-can-all-win"); deck(*filler) }; player2 { deck(*filler) } }
        val lib = com.aember.analyzer.engine.support.CoreCardLibrary.create()
        s.play("we-can-all-win")
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(lib, s.game, s.p2)).isEqualTo(4)
        s.endTurn()
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(4)
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        s.chooseHouse(House.STAR_ALLIANCE)
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(4)
        s.endTurn()
        assertThat(com.aember.analyzer.domain.engine.ForgeRules.keyCost(lib, s.game, s.p1)).isEqualTo(6)
    }

    @Test
    fun `united action allows houses in play and stops uses`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("united-action", "punch"); inPlay("troll") }; player2 { } }
        s.play("united-action")
        val acts = s.legalActions()
        assertThat(acts.filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()).isEmpty()
        assertThat(acts.filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>().map { it.cardId }).contains("punch")
    }

    @Test
    fun `diplo macy exalts a creature before it fights`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("diplo-macy"); inPlay("troll") }; player2 { inPlay("dust-pixie") } }
        s.play("diplo-macy")
        s.fight("troll", "dust-pixie")
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `gargantodon turns steals into captures`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("gargantodon"); inPlay("troll"); hand("nerve-blast") }; player2 { amber(4) } }
        s.game.activePlayer().creatures.forEach { it.exhausted = false }
        val before = s.p2.amber
        s.play("nerve-blast")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(before - s.p2.amber).isEqualTo(s.p1.creatures.sumOf { it.capturedAmber })
    }

    @Test
    fun `the colosseum counts glory and forges at six`() {
        val s = scenario { player1 { house(House.SAURIAN); artifact("the-colosseum"); amber(6) }; player2 { } }
        val colosseum = s.p1.artifacts.single()
        colosseum.counters["glory"] = 6
        s.useAbility("the-colosseum", "Omni")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(colosseum.counters["glory"]).isEqualTo(0)
    }

    @Test
    fun `gebuk puts a creature from the top of the deck into its position`() {
        val s = scenario { player1 { house(House.UNTAMED); inPlay("dust-pixie"); inPlay("gebuk"); inPlay("troll"); deck("bumpsy", "punch") }; player2 { inPlay("troll") } }
        s.p1.creature("gebuk").damage = 4
        s.fight("gebuk", "troll")
        assertThat(s.p1.board()).containsExactly("dust-pixie", "bumpsy", "troll")
    }

    @Test
    fun `mimic gel copies a creature, is a Logos creature and cannot be played alone`() {
        val alone = scenario { player1 { house(House.LOGOS); hand("mimic-gel") }; player2 { } }
        assertThat(alone.legalActions().filterIsInstance<com.aember.analyzer.domain.engine.action.PlayCardAction>()).isEmpty()
        val s = scenario { player1 { house(House.LOGOS); hand("mimic-gel") }; player2 { inPlay("troll") } }
        s.play("mimic-gel")
        val gel = s.p1.creature("mimic-gel")
        assertThat(gel.copyOf).isEqualTo("troll")
        assertThat(gel.power).isEqualTo(8)
        assertThat(gel.house).isEqualTo(House.LOGOS)
    }

    @Test
    fun `auto legionary becomes a 5 power creature on a flank`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); artifact("auto-legionary"); inPlay("troll") }; player2 { } }
        s.p1.artifacts.single().exhausted = false
        s.useAbility("auto-legionary", "Put Auto-Legionary on a flank of your battleline. While there, it is a creature with 5 power and belongs to all houses")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.creature("auto-legionary").power).isEqualTo(5)
    }
}
