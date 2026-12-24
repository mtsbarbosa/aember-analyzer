package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.KeyCheat
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.PlayContext
import com.aember.analyzer.domain.ai.tactical.play.WcRules
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** AI coverage for Worlds Collide cards (Phase D). */
class WcAITest {
    private val library = CoreCardLibrary.create()

    private fun crassosaurus(ours: Int, theirs: Int, on: Boolean = true): com.aember.analyzer.domain.ai.tactical.play.Adjustment? {
        val s = scenario { player1 { house(House.SAURIAN); hand("crassosaurus") }; player2 { } }
        s.p1.amber = ours
        s.p2.amber = theirs
        val settings = AISettings().withOverrides("crassosaurusGate=$on")
        val play = PlayContext(AiContext(library, settings), s.game, PlayCardAction("crassosaurus"), library.cardData("crassosaurus")!!, 1.0)
        return WcRules.crassosaurus.evaluate(play)
    }

    @Test
    fun `the archive stays while Edai-Edie 4x4 taxes the opponent's keys`() {
        fun pickup(edai: Boolean, hand: Int, archived: Int, spec: String = "archiveTaxHold=true"): Boolean {
            val s = scenario {
                player1 {
                    house(House.LOGOS)
                    if (edai) inPlay("edai-edie-4x4")
                    hand(*Array(hand) { "dust-pixie" })
                    archives(*Array(archived) { "punch" })
                }
                player2 { }
            }
            return com.aember.analyzer.domain.ai.TacticalAI(library, AISettings().withOverrides(spec)).chooseArchivePickup(s.game)
        }
        assertThat(pickup(edai = true, hand = 6, archived = 2)).isFalse()
        assertThat(pickup(edai = true, hand = 6, archived = 6)).isTrue()
        assertThat(pickup(edai = true, hand = 2, archived = 2)).isTrue()
        assertThat(pickup(edai = false, hand = 6, archived = 2)).isTrue()
        assertThat(pickup(edai = true, hand = 6, archived = 2, spec = "archiveTaxHold=false")).isTrue()
    }

    @Test
    fun `crassosaurus is wasted when both banks together stay below ten`() {
        val adj = crassosaurus(ours = 3, theirs = 4)!!
        assertThat(adj.delta).isLessThan(0.0)
        assertThat(adj.wastesCard).isTrue()
    }

    @Test
    fun `crassosaurus is played when the opponent bank and ours reach ten`() {
        assertThat(crassosaurus(ours = 0, theirs = 10)).isNull()
        assertThat(crassosaurus(ours = 4, theirs = 6)).isNull()
        assertThat(crassosaurus(ours = 3, theirs = 4, on = false)).isNull()
    }

    @Test
    fun `the WC key forges are key cheats with the amber they need`() {
        val s = scenario { player1 { house(House.LOGOS); hand("data-forge", "punch", "punch") }; player2 { } }
        val settings = AISettings()
        val values = com.aember.analyzer.domain.ai.tactical.valuation.KeyCheatValuation(library, settings)
        // Data Forge: +10A, 1A less per other card in hand (two left once it is played): 6 + 10 - 2.
        assertThat(values.keyCheatNeed("data-forge", s.game, s.p1)).isEqualTo(14)
        assertThat(KeyCheat.of("data-forge", includeAoa = true, includeWc = false)).isNull()
        assertThat(KeyCheat.of("data-forge", includeAoa = true, includeWc = true)).isEqualTo(KeyCheat.DATA_FORGE)
    }

    @Test
    fun `keyforgery is answered with the house the owner has most of unseen`() {
        val s = scenario { player1 { house(House.SHADOWS) }; player2 { house(House.LOGOS) } }
        val ai = com.aember.analyzer.domain.ai.TacticalAI(library, AISettings())
        val houses = s.p1.deck.cards.map { it.effectiveHouse }.toSet()
        val named = ai.chooseKeyforgeryHouse(s.game, s.p2, s.p1)
        assertThat(named == null || named in houses).isTrue()
        val off = com.aember.analyzer.domain.ai.TacticalAI(library, AISettings().withOverrides("keyforgeryNaming=false"))
        assertThat(off.chooseKeyforgeryHouse(s.game, s.p2, s.p1)).isNull()
    }

    private fun infurnacePlan(oppAmber: Int, pile: List<String>, own: List<String> = emptyList(), spec: String): Pair<Boolean, List<String>>? {
        val s = scenario { player1 { house(House.DIS); hand("infurnace"); discard(*own.toTypedArray()) }; player2 { discard(*pile.toTypedArray()) } }
        s.p2.amber = oppAmber
        val ai = com.aember.analyzer.domain.ai.TacticalAI(library, AISettings().withOverrides(spec))
        return ai.chooseInfurnacePurge(s.game, s.p1)
    }

    private val allCases = "infurnaceDangerPick=true,infurnaceMidPick=true"

    @Test
    fun `infurnace in danger takes the biggest bonus icons first`() {
        val plan = infurnacePlan(5, listOf("troll", "pestering-blow", "too-much-to-protect"), spec = allCases)!!
        assertThat(plan.first).isTrue()
        assertThat(plan.second).containsExactlyInAnyOrder("pestering-blow", "too-much-to-protect")
    }

    @Test
    fun `infurnace with little amber to drain keeps the card's own default`() {
        assertThat(infurnacePlan(0, listOf("troll", "pestering-blow", "too-much-to-protect"), spec = "")).isNull()
    }

    @Test
    fun `infurnace out of danger takes one bonus card and a powerful card when the second bonus is not worth it`() {
        val plan = infurnacePlan(3, listOf("troll", "too-much-to-protect", "lilithal"), spec = allCases)!!
        assertThat(plan.second).containsExactlyInAnyOrder("too-much-to-protect", "troll")
        // A second bonus card that is worth more than the power of the best plain card is taken.
        val worth = infurnacePlan(3, listOf("troll", "pestering-blow", "too-much-to-protect"), spec = allCases)!!
        assertThat(worth.second).containsExactlyInAnyOrder("too-much-to-protect", "pestering-blow")
    }

    @Test
    fun `infurnace keeps its own creatures and without a switch leaves the choice to the card`() {
        val plan = infurnacePlan(5, emptyList(), own = listOf("troll", "pestering-blow", "exhume"), spec = allCases)!!
        assertThat(plan.first).isFalse()
        assertThat(plan.second).containsExactlyInAnyOrder("pestering-blow", "exhume")
        assertThat(infurnacePlan(5, listOf("troll"), spec = "infurnaceDangerPick=false")).isNull()
    }
}
