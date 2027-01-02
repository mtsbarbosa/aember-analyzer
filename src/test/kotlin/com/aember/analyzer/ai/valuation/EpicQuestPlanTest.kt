package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class EpicQuestPlanTest {

    private val quest = context("epicQuestMinArchivers=0,epicQuestStartStock=3").epicQuest
    private val amount = quest.goal!!.amount

    private fun at(me: PlayerSpec.() -> Unit) = board(House.SANCTUM, me).p1

    @Test
    fun `the goal is read from the card`() {
        assertThat(quest.goal!!.house).isEqualTo(House.SANCTUM)
        assertThat(amount).isPositive()
    }

    @Test
    fun `the plan is on only with the artifact owned`() {
        assertThat(quest.active(at { hand("epic-quest") })).isTrue()
        assertThat(quest.active(at { archives("epic-quest") })).isTrue()
        assertThat(quest.active(at { hand("bulwark") })).isFalse()
    }

    @Test
    fun `stock is hand and archives, potential adds the board and leaves out the quest`() {
        val p = at { hand("epic-quest", "bulwark"); archives("bulwark"); inPlay("bulwark"); }

        assertThat(quest.inHand(p)).isEqualTo(2)
        assertThat(quest.stock(p)).isEqualTo(3)
        assertThat(quest.potential(p)).isEqualTo(3)
        assertThat(quest.startable(p)).isTrue()
        assertThat(quest.startable(at { hand("epic-quest", "bulwark") })).isFalse()
    }

    @Test
    fun `the count is reached from the hand, or with the archive`() {
        val fromHand = at { hand(*Array(amount) { "bulwark" }) }
        val split = at { hand("bulwark"); archives(*Array(amount - 1) { "bulwark" }) }

        assertThat(quest.reachableFromHand(fromHand)).isTrue()
        assertThat(quest.reachableFromHand(split)).isFalse()
        assertThat(quest.reachableWithArchive(split)).isTrue()
        assertThat(quest.needsMoreStock(split)).isTrue()
    }

    @Test
    fun `only a ready artifact is usable`() {
        assertThat(quest.usable(at { artifact("epic-quest") })).isTrue()
        assertThat(quest.usable(at { artifact("epic-quest", exhausted = true) })).isFalse()
    }
}
