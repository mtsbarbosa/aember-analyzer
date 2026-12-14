package com.aember.analyzer.ai.valuation

import com.aember.analyzer.engine.support.CardTagSuggester
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.Rarity
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class CreatureValuationTest {

    private val value = context().creatureValue

    private fun card(text: String) = CatalogCard(
        id = "test-card", name = "test", number = "1", image = "", expansion = 341, house = House.MARS,
        type = CardType.CREATURE, rarity = Rarity.COMMON, amber = 0, armor = null, power = 3, text = text, tags = CardTagSuggester.tags(text),
        keywords = emptyList(), traits = emptyList()
    )

    private fun worthOf(cardId: String, capturedAmber: Int = 0): Double {
        val s = board(me = { inPlay(cardId, capturedAmber = capturedAmber) })
        return value.creatureWorth(s.p1.creatures.single())
    }

    @Test
    fun `worth is power plus captured amber plus combat keywords`() {
        assertThat(worthOf("troll")).isCloseTo(0.8, within(1e-9))
        assertThat(worthOf("troll", capturedAmber = 3)).isCloseTo(0.8 + 1.5, within(1e-9))
        assertThat(worthOf("urchin")).isCloseTo(0.1 + 0.5, within(1e-9)) // elusive
        assertThat(worthOf("champion-anaphiel")).isCloseTo(0.6 + 0.5, within(1e-9)) // taunt
    }

    @Test
    fun `amber control text is ranked by how hard it locks the opponent`() {
        fun threat(text: String) = value.amberControlThreat(card(text))
        assertThat(threat("Your opponent cannot forge keys.")).isEqualTo(2.0)
        assertThat(threat("Each time your opponent gains amber, capture it.")).isEqualTo(1.8)
        assertThat(threat("Your opponent's keys cost +1.")).isEqualTo(1.5)
        assertThat(threat("Reap: Steal 1 amber.")).isEqualTo(1.2)
        assertThat(threat("Play: Steal 1 amber.")).isEqualTo(0.5)
        assertThat(threat("Reap: Draw a card.")).isZero()
        assertThat(value.amberControlThreat(null)).isZero()
    }
}
