package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Worth used below, without the body value: troll 0.8, urchin 0.6. */
class WipeValuationTest {

    private val wipe = context("wipeBodyValue=0.0").wipeValue

    private fun trollsAgainstUrchin(trolls: Int = 2) =
        board(House.DIS, me = { inPlay("urchin") }) { repeat(trolls) { inPlay("troll") } }

    @Test
    fun `tags say which cards are full or soft wipes`() {
        assertThat(wipe.tagFor("gateway-to-dis")).isEqualTo(SituationalTag.WIPE_FULL)
        assertThat(wipe.tagFor("save-the-pack")).isEqualTo(SituationalTag.WIPE_SOFT)
        assertThat(wipe.tagFor("urchin")).isNull()
        assertThat(wipe.tagFor("standardized-testing")).isEqualTo(SituationalTag.WIPE_SOFT)
        assertThat(context("aoaWipes=false").wipeValue.tagFor("standardized-testing")).isNull()
    }

    @Test
    fun `chain cost comes from the card text`() {
        assertThat(wipe.wipeChainCost("gateway-to-dis")).isCloseTo(1.2, within(1e-9))
        assertThat(wipe.wipeChainCost("save-the-pack")).isCloseTo(0.4, within(1e-9))
        assertThat(wipe.wipeChainCost("urchin")).isZero()
        assertThat(context("wipeChainAware=false").wipeValue.wipeChainCost("gateway-to-dis")).isZero()
    }

    @Test
    fun `impact is what each side would lose`() {
        val (enemy, own) = wipe.wipeImpact("gateway-to-dis", trollsAgainstUrchin().game)!!
        assertThat(enemy).isCloseTo(1.6, within(1e-9))
        assertThat(own).isCloseTo(0.6, within(1e-9))
        assertThat(wipe.wipeImpact("urchin", trollsAgainstUrchin().game)).isNull()
    }

    @Test
    fun `each victim also counts for its body`() {
        val (enemy, own) = context().wipeValue.wipeImpact("gateway-to-dis", trollsAgainstUrchin().game)!!
        assertThat(enemy).isCloseTo(3.6, within(1e-9))
        assertThat(own).isCloseTo(1.6, within(1e-9))
    }

    @Test
    fun `a filtered wipe counts only its victims`() {
        val s = trollsAgainstUrchin()
        s.p2.creatures.first().damage = 1
        val (enemy, own) = wipe.wipeImpact("save-the-pack", s.game)!!
        assertThat(enemy).isCloseTo(0.8, within(1e-9))
        assertThat(own).isZero()
    }

    @Test
    fun `carpet phloxem hits nothing while we control a creature`() {
        assertThat(wipe.wipeImpact("carpet-phloxem", trollsAgainstUrchin().game)).isEqualTo(0.0 to 0.0)
        val alone = board(House.MARS, me = { hand("carpet-phloxem") }) { inPlay("urchin"); inPlay("troll") }
        // 4 damage kills the urchin, not the 8-power troll
        assertThat(wipe.wipeImpact("carpet-phloxem", alone.game)!!.first).isCloseTo(0.6, within(1e-9))
    }

    @Test
    fun `captured amber on a victim counts as a full point`() {
        val s = trollsAgainstUrchin(trolls = 1)
        s.p2.creatures.single().capturedAmber = 2
        // 0.8 power, 1.0 carried by creatureWorth, 1.0 more because it changes sides
        assertThat(wipe.wipeImpact("gateway-to-dis", s.game)!!.first).isCloseTo(2.8, within(1e-9))
    }

    @Test
    fun `delta is enemy minus own, halved for a soft wipe`() {
        val game = trollsAgainstUrchin().game
        assertThat(wipe.wipeDelta(game, SituationalTag.WIPE_FULL)).isCloseTo(1.0, within(1e-9))
        assertThat(wipe.wipeDelta(game, SituationalTag.WIPE_SOFT)).isCloseTo(0.5, within(1e-9))
    }

    @Test
    fun `a bounce is worth the amber it releases and the engine it strips, up to a cap`() {
        fun value(enemy: String, captured: Int): Double {
            val s = board(House.UNTAMED, me = { hand("nature-s-call") }) { inPlay(enemy, capturedAmber = captured) }
            return wipe.bounceValue("nature-s-call", s.game)
        }
        assertThat(value("troll", 0)).isZero()
        assertThat(value("troll", 2)).isCloseTo(0.8, within(1e-9))
        assertThat(value("ether-spider", 0)).isCloseTo(0.5, within(1e-9))
        assertThat(value("ether-spider", 9)).isEqualTo(2.5)
    }

    @Test
    fun `replaying our own creature is worth more in the active house`() {
        fun credit(house: House, creature: String): Double {
            val s = board(house, me = { inPlay(creature) })
            return wipe.replayCredit(s.game, s.p1.creatures)
        }
        assertThat(credit(House.SHADOWS, "urchin")).isCloseTo(0.6, within(1e-9))
        assertThat(credit(House.DIS, "urchin")).isCloseTo(0.2, within(1e-9))
        assertThat(credit(House.BROBNAR, "troll")).isZero()
    }

    @Test
    fun `a house comes back when another of its cards is in hand`() {
        val s = board(me = { hand("gateway-to-dis", "ember-imp") })
        assertThat(wipe.houseComesBack(s.p1, House.DIS, excludeCardId = "gateway-to-dis")).isTrue()
        assertThat(wipe.houseComesBack(s.p1, House.DIS, excludeCardId = "ember-imp")).isTrue()
        assertThat(wipe.houseComesBack(s.p1, House.MARS, excludeCardId = null)).isFalse()
    }
}
