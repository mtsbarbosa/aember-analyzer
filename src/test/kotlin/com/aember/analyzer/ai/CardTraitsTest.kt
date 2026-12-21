package com.aember.analyzer.ai

import com.aember.analyzer.engine.support.CardTagSuggester
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.CardTraits
import com.aember.analyzer.domain.engine.dsl.ReapStealsInstead
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Facts read from a card's text, keywords and script, checked against the real card set. */
class CardTraitsTest {

    private val library = CoreCardLibrary.create()
    private val traits = CardTraits(library)

    private fun catalog(id: String) = library.cardData(id)!!

    @Test
    fun `only plain steals, captures and losses count as amber denial`() {
        assertThat(CardTraits.symbolAmberDenial(CardTagSuggester.tags("play: steal 1<a>."))).isTrue()
        assertThat(CardTraits.symbolAmberDenial(CardTagSuggester.tags("reap: capture 1<a>."))).isTrue()
        assertThat(CardTraits.symbolAmberDenial(CardTagSuggester.tags("play: your opponent loses 1<a>."))).isTrue()
        assertThat(CardTraits.symbolAmberDenial(CardTagSuggester.tags("play: steal all but 6 of your opponent's <a>."))).isFalse()
        assertThat(CardTraits.symbolAmberDenial(CardTagSuggester.tags("play: gain 1<a>."))).isFalse()
    }

    @Test
    fun `keywords and play effects`() {
        assertThat(traits.hasKeyword("sucker-punch", "alpha")).isTrue()
        assertThat(traits.hasKeyword("urchin", "alpha")).isFalse()
        assertThat(traits.hasPlayEffect("urchin")).isTrue()
        assertThat(traits.hasPlayEffect("troll")).isFalse()
        assertThat(traits.hasPlayEffect("no-such-card")).isFalse()
    }

    @Test
    fun `only a creature that steals on play and gives back on leaving has a tax`() {
        assertThat(traits.leaveStealTax("magda-the-rat")).isEqualTo(2)
        assertThat(traits.leaveStealTax("urchin")).isNull()
    }

    @Test
    fun `high value means big, a recurring amber source or a combat keyword`() {
        assertThat(traits.isHighValueCreature(catalog("troll"))).isTrue()
        assertThat(traits.isHighValueCreature(catalog("dust-pixie"))).isFalse()
    }

    @Test
    fun `a Play, Fight and Reap ability counts as a play effect`() {
        assertThat(traits.hasPlayEffect("guardian-demon")).isTrue()
        val off = AISettings().withOverrides("playCombinedSeen=false")
        assertThat(CardTraits(library, off).hasPlayEffect("guardian-demon")).isFalse()
    }

    @Test
    fun `a play effect that deals damage is recognised though the text never says damage`() {
        assertThat(traits.hasPlayEffect("mighty-tiger")).isTrue()
        val off = AISettings().withOverrides("playDamageSeen=false")
        assertThat(CardTraits(library, off).hasPlayEffect("mighty-tiger")).isFalse()
    }

    @Test
    fun `a small creature that earns amber is high value though the text writes the symbol`() {
        val off = AISettings().withOverrides("highValueAmberSymbol=false")
        assertThat(traits.isHighValueCreature(catalog("dew-faerie"))).isTrue()
        assertThat(CardTraits(library, off).isHighValueCreature(catalog("dew-faerie"))).isFalse()
    }

    @Test
    fun `protectors are taunt creatures and damage redirectors`() {
        assertThat(traits.isProtector("champion-anaphiel", catalog("champion-anaphiel"))).isTrue()
        assertThat(traits.isProtector("shadow-self", catalog("shadow-self"))).isTrue()
        assertThat(traits.isProtector("urchin", catalog("urchin"))).isFalse()
    }

    @Test
    fun `shuffle cards are recognised by their effect`() {
        assertThat(traits.isShuffleCard("lost-in-the-woods")).isTrue()
        assertThat(traits.isShuffleCard("urchin")).isFalse()
    }

    @Test
    fun `only cards that make us lose amber have a self cost`() {
        assertThat(traits.selfAmberCost("truebaru")).isEqualTo(3)
        assertThat(traits.selfAmberCost("urchin")).isZero()
    }

    @Test
    fun `the purge-own-creatures effect is found on the card that has it`() {
        assertThat(traits.purgeOwnEffect(traits.playEffect("one-last-job")!!)).isNotNull
        assertThat(traits.purgeOwnEffect(traits.playEffect("mighty-tiger")!!)).isNull()
    }

    @Test
    fun `reap stealing is found inside a sequence`() {
        assertThat(traits.opensReapSteal(ReapStealsInstead)).isTrue()
        assertThat(traits.opensReapSteal(Sequence(listOf(ReapStealsInstead)))).isTrue()
        assertThat(traits.opensReapSteal(traits.playEffect("mighty-tiger")!!)).isFalse()
    }

    @Test
    fun `fight cards open fights for any house or for one`() {
        assertThat(traits.fightAllowance("follow-the-leader").anyHouse).isTrue()
        assertThat(traits.fightAllowance("brothers-in-battle").oneHouse).isTrue()
        assertThat(traits.fightAllowance("urchin").opens).isFalse()
    }

    @Test
    fun `other creatures in hand exclude the card itself and non-creatures`() {
        assertThat(traits.otherCreaturesIn(listOf("grommid", "troll", "anger", "urchin"), "grommid")).isEqualTo(2)
    }

    @Test
    fun `a creature of a house is judged by the house the deck lists`() {
        val deck = scenario { player1 { hand("urchin", "sucker-punch") } }.p1.deck
        assertThat(traits.isCreatureOf("urchin", House.SHADOWS, deck)).isTrue()
        assertThat(traits.isCreatureOf("urchin", House.DIS, deck)).isFalse()
        assertThat(traits.isCreatureOf("sucker-punch", House.SHADOWS, deck)).isFalse()
        assertThat(traits.isCreatureOf("urchin", null, deck)).isFalse()

        val maverick = deck.copy(cards = deck.cards.map { it.copy(effectiveHouse = House.DIS, maverick = true) })
        assertThat(traits.isCreatureOf("urchin", House.DIS, maverick)).isTrue()
    }

    @Test
    fun `an action effect is found by its ability id`() {
        val cannon = (library.scriptFor("cannon") as DslCardScript).definition
        val (abilityId, effect) = cannon.actionAbilities.single()
        assertThat(traits.actionEffect("cannon", abilityId)).isSameAs(effect)
        assertThat(traits.actionEffect("cannon", "no-such-ability")).isNull()
        assertThat(traits.actionEffect("no-such-card", abilityId)).isNull()
    }

    @Test
    fun `arise and shuffle cards are told apart by their play effect`() {
        assertThat(traits.isAriseCard("arise")).isTrue()
        assertThat(traits.isAriseCard("urchin")).isFalse()
        assertThat(traits.isShuffleCard("lost-in-the-woods")).isTrue()
        assertThat(traits.isShuffleCard("urchin")).isFalse()
    }
}

