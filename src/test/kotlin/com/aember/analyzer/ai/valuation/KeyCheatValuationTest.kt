package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class KeyCheatValuationTest {

    private fun need(cardId: String, opponentAmber: Int = 2, overrides: String = "", extraCost: Int = 0): Int? {
        val s = board(House.UNTAMED, me = { hand("key-charge", "troll", "urchin") })
        s.p2.amber = opponentAmber
        s.p1.keyCostNextTurnBonus = extraCost
        return context(overrides).keyCheats.keyCheatNeed(cardId, s.game, s.p1)
    }

    @Test
    fun `key charge and chota hazri need one more than the key cost`() {
        assertThat(need("key-charge")).isEqualTo(7)
        assertThat(need("chota-hazri")).isEqualTo(7)
        assertThat(need("key-charge", extraCost = 3)).isEqualTo(10)
    }

    @Test
    fun `key of darkness is cheaper against an empty pool`() {
        assertThat(need("key-of-darkness", opponentAmber = 2)).isEqualTo(12)
        assertThat(need("key-of-darkness", opponentAmber = 0)).isEqualTo(8)
    }

    @Test
    fun `key abduction is discounted by the hand and by our returning mars creatures`() {
        // 6 + 9, less 2 other cards in hand and its own amber icon
        assertThat(need("key-abduction")).isEqualTo(12)
        val s = board(House.MARS, me = { hand("key-abduction"); inPlay("tunk") })
        assertThat(context().keyCheats.keyCheatNeed("key-abduction", s.game, s.p1)).isEqualTo(13)
        assertThat(context("abductionCountsReturned=false").keyCheats.keyCheatNeed("key-abduction", s.game, s.p1))
            .isEqualTo(14)
    }

    @Test
    fun `nightforge needs four more than the key cost`() {
        assertThat(need("nightforge")).isEqualTo(10)
        assertThat(need("nightforge", overrides = "aoaKeyCheats=false")).isNull()
    }

    @Test
    fun `might makes right forges with twenty five power to sacrifice`() {
        fun forges(trolls: Int, overrides: String = ""): Boolean {
            val s = board(House.BROBNAR, me = { hand("might-makes-right"); repeat(trolls) { inPlay("troll") } })
            return context(overrides).keyCheats.forgesBySacrifice("might-makes-right", s.p1)
        }
        assertThat(forges(4)).isTrue()
        assertThat(forges(3)).isFalse()
        assertThat(forges(4, "aoaKeyCheats=false")).isFalse()
    }

    @Test
    fun `other cards are not key cheats`() {
        assertThat(need("urchin")).isNull()
    }

    @Test
    fun `burst decks hold their cheats only when the rule is on`() {
        val s = board(me = { hand("full-moon", "dust-pixie") })
        assertThat(context().keyCheats.burstScore(s.p1)).isEqualTo(3)
        assertThat(context("burstHold=true").keyCheats.holdsKeyCheatsAlways(s.p1)).isFalse()
        val burst = board(me = { hand("full-moon", "too-much-to-protect") })
        assertThat(context("burstHold=true").keyCheats.holdsKeyCheatsAlways(burst.p1)).isTrue()
        assertThat(context().keyCheats.holdsKeyCheatsAlways(burst.p1)).isFalse()
    }
}
