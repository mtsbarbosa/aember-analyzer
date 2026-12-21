package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of `test/server/cards/03-WC`, parity batch 1 (the cards most used in the `wc` pool).
 * Cases that need a choice our fixed one does not make, Tachyon Manifold's extra turn or Mimic Gel are BLOCKED
 * (see verified-cards.txt).
 */
class WcParityBatch1Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun Scenario.keyCost(p: PlayerState) = ForgeRules.keyCost(CoreCardLibrary.create(), game, p)
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    // edai-edie-4x4
    @Test
    fun `edai edie archives a card when played`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("mother"); hand("archimedes", "edai-edie-4x4") }; player2 { amber(4) } }
        s.play("edai-edie-4x4")
        assertThat(s.p1.archives).containsExactly("archimedes")
        assertThat(s.p1.creatures.map { it.cardId }).contains("edai-edie-4x4")
    }

    @Test
    fun `edai edie raises the opponent's key cost by one per archived card of its owner`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(8); inPlay("edai-edie-4x4"); archives("archimedes", "imprinted-murmook") }
            player2 { amber(10); archives("dextre", "flaxia") }
        }
        assertThat(s.keyCost(s.p2)).isEqualTo(8)
        assertThat(s.keyCost(s.p1)).isEqualTo(6)
    }

    // wormhole-technician
    @Test
    fun `wormhole technician archives a top card that is not Logos`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician"); deck("virtuous-works", *filler) } }
        s.reap("wormhole-technician")
        assertThat(s.p1.archives).containsExactly("virtuous-works")
    }

    @Test
    fun `wormhole technician plays a Logos creature from the top`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician"); deck("hexpion", *filler) } }
        s.reap("wormhole-technician")
        assertThat(s.p1.creatures.map { it.cardId }).contains("hexpion")
    }

    @Test
    fun `wormhole technician does nothing with an empty deck`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician") } }
        s.p1.library.clear()
        s.reap("wormhole-technician")
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `wormhole technician leaves an Alpha Logos card on the deck`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician"); deck("eureka", *filler) } }
        s.reap("wormhole-technician")
        assertThat(s.p1.library.first()).isEqualTo("eureka")
    }

    @Test
    fun `wormhole technician archives a non-Logos Alpha card`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician"); deck("first-blood", *filler) } }
        s.reap("wormhole-technician")
        assertThat(s.p1.archives).containsExactly("first-blood")
    }

    // trust-no-one
    @Test
    fun `trust no one steals one with friendly creatures`() {
        val s = scenario { player1 { house(House.SHADOWS); amber(4); hand("trust-no-one"); inPlay("sequis"); inPlay("mindwarper") }; player2 { amber(5) } }
        s.play("trust-no-one")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `trust no one steals per enemy house when we have no creatures`() {
        fun steals(vararg enemy: String): Int {
            val s = scenario { player1 { house(House.SHADOWS); amber(4); hand("trust-no-one") }; player2 { amber(5); enemy.forEach { inPlay(it) } } }
            s.play("trust-no-one")
            return s.p1.amber - 4
        }
        assertThat(steals()).isEqualTo(0)
        assertThat(steals("mother")).isEqualTo(1)
        assertThat(steals("mother", "sequis")).isEqualTo(2)
        assertThat(steals("mother", "sequis", "rustgnawer")).isEqualTo(3)
    }

    // red-alert
    @Test
    fun `red alert deals damage equal to the creature count difference`() {
        val two = scenario { player1 { house(House.STAR_ALLIANCE); hand("red-alert") }; player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") } }
        two.play("red-alert")
        assertThat(two.p2.creatures.map { it.cardId }).containsExactly("mighty-tiger")
        assertThat(two.p2.creature("mighty-tiger").damage).isEqualTo(2)
        val one = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); hand("red-alert") }; player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") } }
        one.play("red-alert")
        assertThat(one.p2.creature("hunting-witch").damage).isEqualTo(1)
        assertThat(one.p2.creature("mighty-tiger").damage).isEqualTo(1)
        assertThat(one.p1.creature("lieutenant-khrkhar").damage).isEqualTo(0)
        val none = scenario { player1 { house(House.STAR_ALLIANCE); inPlay("lieutenant-khrkhar"); inPlay("first-officer-frane"); hand("red-alert") }; player2 { inPlay("mighty-tiger"); inPlay("hunting-witch") } }
        none.play("red-alert")
        assertThat(none.p2.creatures.sumOf { it.damage }).isEqualTo(0)
    }

    // hock
    @Test
    fun `hock destroys an artifact of either player and gains one`() {
        val own = scenario { player1 { house(House.SHADOWS); inPlay("flaxia"); artifact("lifeward"); hand("hock") }; player2 { inPlay("lamindra"); artifact("fetchdrones") } }
        own.play("hock")
        assertThat(own.p1.amber).isEqualTo(2)
        assertThat(own.p1.artifacts.size + own.p2.artifacts.size).isEqualTo(1)
    }

    @Test
    fun `hock without an artifact only gives the bonus icon`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("flaxia"); hand("hock") }; player2 { inPlay("lamindra") } }
        s.play("hock")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // information-exchange
    @Test
    fun `information exchange steals one when nothing was stolen from us`() {
        val s = scenario { player1 { house(House.LOGOS); amber(2); hand("information-exchange") }; player2 { amber(3) } }
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `information exchange steals two after the opponent stole from us`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(2); hand("information-exchange"); deck(*filler) }
            player2 { amber(3); hand("urchin"); deck(*filler) }
        }
        s.endTurn(); s.p1.amber = 4; s.p2.amber = 4
        s.chooseHouse(House.SHADOWS)
        s.play("urchin")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // tautau-vapors
    @Test
    fun `tautau vapors draws two cards and archives a card`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("sanitation-engineer"); inPlay("old-yurk"); hand("soulkeeper", "tautau-vapors"); deck(*filler) }; player2 { inPlay("nexus") } }
        s.play("tautau-vapors")
        assertThat(s.p1.archives).hasSize(1)
        assertThat(s.p1.hand).hasSize(2)
    }

    // festering-touch
    @Test
    fun `festering touch deals 1 to an undamaged creature and 3 to a damaged one`() {
        val a = scenario { player1 { house(House.DIS); inPlay("troll"); hand("festering-touch") }; player2 { inPlay("troll") } }
        a.play("festering-touch")
        assertThat(a.p1.creatures.sumOf { it.damage } + a.p2.creatures.sumOf { it.damage }).isEqualTo(1)
        val b = scenario { player1 { house(House.DIS); hand("festering-touch") }; player2 { inPlay("troll") } }
        b.p2.creature("troll").damage = 1
        b.play("festering-touch")
        assertThat(b.p2.creature("troll").damage).isEqualTo(4)
    }

    // praefectus-ludo
    @Test
    fun `praefectus ludo sends the amber of a dying friendly creature to the supply`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("praefectus-ludo"); inPlay("crassosaurus") }; player2 { inPlay("troll") } }
        s.p1.creature("crassosaurus").capturedAmber = 3
        s.fight("crassosaurus", "troll")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `praefectus ludo does not protect its own amber`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("praefectus-ludo"); inPlay("crassosaurus") }; player2 { inPlay("troll") } }
        s.p1.creature("praefectus-ludo").capturedAmber = 2
        s.fight("praefectus-ludo", "troll")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `two praefectus ludos cover each other`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("praefectus-ludo"); inPlay("praefectus-ludo") }; player2 { inPlay("troll") } }
        s.p1.creatures.first().capturedAmber = 2
        s.fight("praefectus-ludo", "troll")
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(0)
    }

    // the-evil-eye
    @Test
    fun `the evil eye stops the next forge`() {
        val s = scenario { player1 { house(House.DIS); amber(6); hand("the-evil-eye"); deck(*filler) }; player2 { amber(6); deck(*filler) } }
        s.play("the-evil-eye")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // rhetor-gallim
    @Test
    fun `rhetor gallim played stops the next forge`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(6); hand("rhetor-gallim"); inPlay("senator-shrix"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        s.play("rhetor-gallim")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `rhetor gallim after reap and exalt stops the next forge`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(0); inPlay("rhetor-gallim"); deck(*filler) }; player2 { amber(6); inPlay("dust-pixie"); deck(*filler) } }
        s.reap("rhetor-gallim")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creature("rhetor-gallim").capturedAmber).isEqualTo(1)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // inky-gloom
    @Test
    fun `inky gloom stops the opponent from reaping for one turn`() {
        val s = scenario { player1 { house(House.SHADOWS); inPlay("flaxia"); inPlay("bad-penny"); hand("inky-gloom"); deck(*filler) }; player2 { inPlay("lamindra"); deck(*filler) } }
        s.play("inky-gloom")
        s.reap("bad-penny")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        val uses = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>()
        assertThat(uses.filter { it.useType is ReapUse }).isEmpty()
        assertThat(uses).isNotEmpty()
    }

    // imperial-scutum
    @Test
    fun `imperial scutum gives armor that is spent in the fight`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("questor-jarta"); hand("imperial-scutum") }; player2 { amber(1); inPlay("groke"); inPlay("grovekeeper") } }
        s.play("imperial-scutum", target = s.p1.creature("questor-jarta").instanceId)
        assertThat(s.p1.creature("questor-jarta").armor).isEqualTo(2)
        s.fight("questor-jarta", "grovekeeper")
        assertThat(s.p1.creature("questor-jarta").damage).isEqualTo(1)
    }

    @Test
    fun `imperial scutum keeps captured amber from the opponent when its creature dies`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("questor-jarta"); hand("imperial-scutum") }; player2 { amber(1); inPlay("groke"); inPlay("grovekeeper") } }
        s.p1.creature("questor-jarta").capturedAmber = 5
        s.play("imperial-scutum", target = s.p1.creature("questor-jarta").instanceId)
        s.fight("questor-jarta", "groke")
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // babbling-bibliophile
    @Test
    fun `babbling bibliophile draws two when it reaps`() {
        val s = scenario { player1 { house(House.LOGOS); hand("alaka", "labwork"); inPlay("babbling-bibliophile"); deck(*filler) }; player2 { inPlay("nexus") } }
        s.reap("babbling-bibliophile")
        assertThat(s.p1.hand).hasSize(4)
        assertThat(s.p1.amber).isEqualTo(1)
    }
}
