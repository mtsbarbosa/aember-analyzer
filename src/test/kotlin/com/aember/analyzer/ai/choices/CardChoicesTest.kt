package com.aember.analyzer.ai.choices

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.choices.CardChoices
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CardChoicesTest {

    private fun choices(overrides: String = ""): CardChoices {
        val context = context(overrides)
        val arise = AriseValuation(context)
        return CardChoices(context, arise, CardPlayValuation(context, arise))
    }

    private val choices = choices()

    private fun at(house: House? = null, me: PlayerSpec.() -> Unit) = board(house, me)

    @Test
    fun `the archives are taken for any card wanted there`() {
        assertThat(choices.archivePickup(at { }.game)).isFalse()
        assertThat(choices.archivePickup(at { archives("troll") }.game)).isTrue()
    }

    @Test
    fun `a key cheat stays archived until the amber is close`() {
        val s = at { archives("key-charge") }
        assertThat(choices.archivePickup(s.game)).isFalse()

        s.p1.amber = 6
        assertThat(choices.archivePickup(s.game)).isTrue()
    }

    @Test
    fun `an Arise with nothing to return stays archived`() {
        assertThat(choices.archivePickup(at { archives("arise") }.game)).isFalse()
        assertThat(choices("archiveDeadArise=false").archivePickup(at { archives("arise") }.game)).isTrue()
    }

    @Test
    fun `an archive tax creature leaves the archives where they are`() {
        val s = at { inPlay("edai-edie-4x4"); hand("troll", "troll", "troll", "troll"); archives("troll") }

        assertThat(choices.archivePickup(s.game)).isFalse()
        assertThat(choices("archiveTaxHold=false").archivePickup(s.game)).isTrue()
    }

    @Test
    fun `with Key Abduction the archives wait for a Mars turn that forges`() {
        val combo: PlayerSpec.() -> Unit = { hand("martian-generosity"); archives("key-abduction") }
        val mars = at(House.MARS, combo)
        assertThat(choices.archivePickup(mars.game)).isFalse()

        mars.p1.amber = 20
        assertThat(choices.archivePickup(mars.game)).isTrue()
        mars.p1.activeHouse = House.LOGOS
        assertThat(choices.archivePickup(mars.game)).isFalse()
    }

    @Test
    fun `the half of the combo we lack is taken back, as the zone writes it`() {
        val s = at { hand("key-abduction"); discard("troll", "martian-generosity#a") }

        assertThat(choices.recover(s.p1, s.p1.discard)).isEqualTo("martian-generosity#a")
        assertThat(choices.discardArchive(s.p1, s.p1.discard)).isEqualTo("martian-generosity#a")
        assertThat(choices.recover(s.p1, listOf("troll"))).isNull()
    }

    @Test
    fun `without the pair there is no combo piece to take back`() {
        val s = at { discard("troll", "martian-generosity") }

        assertThat(choices.recover(s.p1, s.p1.discard)).isNull()
    }

    @Test
    fun `the house returned is the one worth most to replay`() {
        val s = at(House.DIS) { }
        val candidates = mapOf(House.BROBNAR to emptyList(), House.DIS to listOf("charette"))

        assertThat(choices.returnHouse(s.p1, candidates)).isEqualTo(House.DIS)
        assertThat(choices("ariseSmartHouse=false").returnHouse(s.p1, candidates)).isNull()
    }

    @Test
    fun `copies and returns take the most valuable card`() {
        val s = at(House.DIS) { discard("dust-imp", "charette") }

        assertThat(choices.copyTarget(s.game, s.p1, s.p1.discard)).isEqualTo("charette")
        assertThat(choices.discardReturn(s.game, s.p1, s.p1.discard)).isEqualTo("charette")
        val off = choices("discardPickSmart=false")
        assertThat(off.copyTarget(s.game, s.p1, s.p1.discard)).isNull()
        assertThat(off.discardReturn(s.game, s.p1, s.p1.discard)).isNull()
    }

    @Test
    fun `without priorities the archive takes a key cheat, then amber control, then a dead Arise`() {
        val plain = choices("handPickPriorities=false")
        fun archived(vararg hand: String) = at { hand(*hand) }.let { plain.archiveCard(it.game, it.p1, it.p1.hand) }

        assertThat(archived("arise", "too-much-to-protect", "key-charge")).isEqualTo("key-charge")
        assertThat(archived("arise", "too-much-to-protect")).isEqualTo("too-much-to-protect")
        assertThat(archived("troll", "arise")).isEqualTo("arise")
        assertThat(archived("troll")).isNull()
    }

    @Test
    fun `hand discard and top card need the priorities`() {
        val off = choices("handPickPriorities=false")
        val s = at(House.DIS) { hand("troll") }

        assertThat(choices.handDiscard(s.game, s.p1, s.p1.hand)).isEqualTo("troll")
        assertThat(choices.topCard(s.game, s.p1, s.p1.hand)).isEqualTo("troll")
        assertThat(off.handDiscard(s.game, s.p1, s.p1.hand)).isNull()
        assertThat(off.topCard(s.game, s.p1, s.p1.hand)).isNull()
    }

    @Test
    fun `a key cheat is tucked beneath`() {
        val s = at { hand("troll", "key-charge") }

        assertThat(choices.beneathCard(s.game, s.p1.hand)).isEqualTo("key-charge")
        assertThat(choices.beneathCard(s.game, listOf("troll"))).isNull()
        assertThat(choices("masterplanKeyCheat=false").beneathCard(s.game, s.p1.hand)).isNull()
    }
}
