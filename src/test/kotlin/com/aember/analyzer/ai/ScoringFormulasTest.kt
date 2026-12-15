package com.aember.analyzer.ai

import com.aember.analyzer.engine.support.CardTagSuggester
import com.aember.analyzer.domain.ai.settings.CardRuleSettings
import com.aember.analyzer.domain.ai.settings.ChoiceSettings
import com.aember.analyzer.domain.ai.settings.CombatSettings
import com.aember.analyzer.domain.ai.settings.CoreWeights
import com.aember.analyzer.domain.ai.settings.KeyRaceSettings
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.Rarity
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class ScoringFormulasTest {

    private val core = CoreWeights()
    private val keys = KeyRaceSettings()
    private val cards = CardRuleSettings()
    private val combat = CombatSettings()
    private val picks = ChoiceSettings()

    private fun card(text: String, type: CardType = CardType.ACTION, id: String = "test-card") = CatalogCard(
        id = id, name = id, number = "1", image = "", expansion = 341, house = House.SHADOWS, type = type,
        rarity = Rarity.COMMON, amber = 0, armor = null, power = null, text = text, tags = CardTagSuggester.tags(text),
        keywords = emptyList(), traits = emptyList()
    )

    private fun host(
        power: Int = 0, armor: Int = 0, damage: Int = 0, stun: Boolean = false,
        exhausted: Boolean = false, keywords: Map<String, Int> = emptyMap()
    ) = InPlayCard(
        instanceId = "h", cardId = "host", ownerIndex = 0, controllerIndex = 0, zone = Zone.PLAY_AREA,
        house = House.SHADOWS, type = CardType.CREATURE, exhausted = exhausted, power = power, armor = armor,
        damage = damage, stun = stun, keywords = keywords
    )

    @Test
    fun `forge urgency peaks just below a key and drops once a key is affordable`() {
        assertThat(listOf(3, 4, 5, 6, 9).map { ScoringFormulas.forgeUrgency(it, core) })
            .containsExactly(0.0, core.secondKeyUrgencyBonus, core.forgeUrgencyBonus, 0.0, 0.0)
    }

    @Test
    fun `pips count toward a forge only when close to one`() {
        assertThat(ScoringFormulas.forgeBonus(4, 2, core)).isZero()
        assertThat(ScoringFormulas.forgeBonus(5, 0, core)).isZero()
        assertThat(ScoringFormulas.forgeBonus(5, 2, core)).isCloseTo(2 * core.forgeUrgencyBonus * 0.2, within(1e-9))
    }

    @Test
    fun `halving is penalised below the minimum swing and rewarded from it, up to a cap`() {
        assertThat(ScoringFormulas.halvingAdjust(2, 2, keys)).isCloseTo(2 * keys.halvingPenaltyPerPoint, within(1e-9))
        assertThat(ScoringFormulas.halvingAdjust(6, 4, keys)).isCloseTo(keys.halvingPenaltyPerPoint, within(1e-9))
        assertThat(ScoringFormulas.halvingAdjust(4, 0, keys)).isCloseTo(-keys.halvingBonusPerPoint, within(1e-9))
        assertThat(ScoringFormulas.halvingAdjust(12, 0, keys)).isEqualTo(-keys.halvingBonusCap)
    }

    @Test
    fun `halving rounds each bank down before comparing`() {
        // 5 loses 2 and 3 loses 1, the same swing as 4 against 2
        assertThat(ScoringFormulas.halvingAdjust(5, 3, keys)).isEqualTo(ScoringFormulas.halvingAdjust(4, 2, keys))
    }

    @Test
    fun `jammer pack is for an opponent at the door of a forge`() {
        val byAmber = listOf(0, 3, 4, 5, 6, 7, 8).map { ScoringFormulas.jammerAdjust(it, 6, keys) }
        val early = -keys.jammerEarlyPenalty
        val deny = keys.jammerDenyBonus
        assertThat(byAmber).containsExactly(early, early, 0.0, deny, deny, deny, 0.0)
    }

    @Test
    fun `a ready-count card gains from the smaller of ready creatures and opponent amber`() {
        fun adjust(ready: Int, amber: Int, type: CardType) = ScoringFormulas.readyCountAdjust(ready, amber, type, cards)
        assertThat(adjust(4, 2, CardType.ACTION)).isEqualTo(cards.readyCountBonus + 1.0)
        assertThat(adjust(1, 9, CardType.ACTION)).isEqualTo(cards.readyCountBonus + 0.5)
        assertThat(adjust(0, 9, CardType.ACTION)).isEqualTo(-cards.readyCountWastePenalty)
        // a creature still keeps its body
        assertThat(adjust(3, 0, CardType.CREATURE)).isZero()
    }

    @Test
    fun `reap stealing grows with the reapers, and is a waste when not worth it`() {
        assertThat(ScoringFormulas.reapStealAdjust(true, 3, combat)).isEqualTo(combat.reapStealBonus + 1.5)
        assertThat(ScoringFormulas.reapStealAdjust(false, 3, combat)).isEqualTo(-combat.reapStealWastePenalty)
    }

    @Test
    fun `an upgrade prefers the host that lives longest`() {
        fun score(host: InPlayCard) = ScoringFormulas.upgradeHostScore(host, grantsReap = false, picks)
        val plain = score(host(power = 3))
        assertThat(score(host(power = 5))).isGreaterThan(plain)
        assertThat(score(host(power = 3, armor = 1))).isGreaterThan(plain)
        assertThat(score(host(power = 3, keywords = mapOf("elusive" to 1)))).isGreaterThan(plain)
        assertThat(score(host(power = 3, damage = 2))).isLessThan(plain)
        assertThat(score(host(power = 3, stun = true))).isLessThan(plain)
        assertThat(score(host(power = 20))).isEqualTo(score(host(power = 9)))
    }

    @Test
    fun `a reap upgrade also wants a host that can reap now`() {
        fun score(host: InPlayCard) = ScoringFormulas.upgradeHostScore(host, grantsReap = true, picks)
        assertThat(score(host(power = 3)) - score(host(power = 3, exhausted = true)))
            .isCloseTo(picks.upgradeReadyBonus, within(1e-9))
    }

    @Test
    fun `placement takes the flank beside the protector`() {
        assertThat(ScoringFormulas.preferredPlacement(listOf(0), 3)).isEqualTo(0)
        assertThat(ScoringFormulas.preferredPlacement(listOf(2), 3)).isEqualTo(3)
        assertThat(ScoringFormulas.preferredPlacement(emptyList(), 3)).isEqualTo(3)
        assertThat(ScoringFormulas.preferredPlacement(listOf(1), 3)).isEqualTo(3)
        assertThat(ScoringFormulas.preferredPlacement(listOf(0, 1), 2)).isEqualTo(0)
        assertThat(ScoringFormulas.preferredPlacement(listOf(0, 3), 4)).isEqualTo(4)
    }

    @Test
    fun `taking amber from an empty pool is wasted, more so for an action`() {
        fun penalty(text: String, type: CardType = CardType.ACTION, amber: Int = 0) =
            ScoringFormulas.opponentAmberPenalty(card(text, type), amber, keys)
        assertThat(penalty("Play: Steal 1<A>.")).isEqualTo(keys.oppAmberWasteAction)
        assertThat(penalty("Play: Capture 1<A>.", CardType.CREATURE)).isEqualTo(keys.oppAmberWasteBody)
        assertThat(penalty("Play: Your opponent loses 1<A>.")).isEqualTo(keys.oppAmberWasteAction)
        assertThat(penalty("Play: Steal 1<A>.", amber = 1)).isZero()
        assertThat(penalty("Play: Gain 1<A>.")).isZero()
    }

    @Test
    fun `a steal that is only a bonus does not waste the card`() {
        val whispers = card("Play: Deal 1<D> to a creature. If this damage destroys that creature, steal 1<A>.")
        assertThat(ScoringFormulas.opponentAmberPenalty(whispers, 0, keys)).isZero()
    }

    @Test
    fun `removal is penalised when the board cannot take it`() {
        val destroy = card("Play: Destroy a creature.")
        assertThat(ScoringFormulas.removalTargetPenalty(destroy, totalCreatures = 1, enemyCreatures = 0)).isEqualTo(0.4)
        assertThat(ScoringFormulas.removalTargetPenalty(destroy, totalCreatures = 1, enemyCreatures = 1)).isZero()

        val deathquark = card("Play: Destroy a creature. If you do, destroy another creature.")
        assertThat(ScoringFormulas.removalTargetPenalty(deathquark, totalCreatures = 1, enemyCreatures = 1)).isEqualTo(0.8)
        assertThat(ScoringFormulas.removalTargetPenalty(deathquark, totalCreatures = 2, enemyCreatures = 1)).isZero()

        val shark = card("Play: Destroy a creature or artifact.", id = "neutron-shark")
        assertThat(ScoringFormulas.removalTargetPenalty(shark, totalCreatures = 0, enemyCreatures = 0)).isEqualTo(0.8)
    }

    @Test
    fun `a give-back steal needs the opponent to hold the tax`() {
        fun penalty(tax: Int?, opponent: Int, own: Int, settings: CardRuleSettings = cards) =
            ScoringFormulas.leaveStealPenalty(tax, opponent, own, settings)
        assertThat(penalty(null, 0, 0)).isZero()
        assertThat(penalty(2, 2, 5)).isZero()
        assertThat(penalty(2, 1, 0)).isEqualTo(cards.leaveStealPenalty)

        val needsLead = cards.copy(leaveStealNeedsLead = true)
        assertThat(penalty(2, 3, 2, needsLead)).isEqualTo(cards.leaveStealPenalty)
        assertThat(penalty(2, 4, 2, needsLead)).isZero()
    }

    @Test
    fun `chain cards scale with the cards of their house in hand`() {
        fun bonus(text: String) = ScoringFormulas.chainSynergyBonus(card(text), sameHouseInHand = 4)
        assertThat(bonus("Play: For the remainder of the turn, each time you play a Logos card, draw a card."))
            .isCloseTo(1.2, within(1e-9))
        assertThat(bonus("Play: Play the top card of your deck.")).isCloseTo(0.6, within(1e-9))
        assertThat(bonus("Play: Gain 1<A>.")).isZero()
    }
}
