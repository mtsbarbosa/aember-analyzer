package com.aember.analyzer.model

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardTagFile
import com.aember.analyzer.domain.model.CardTags
import com.aember.analyzer.engine.support.CardTagSuggester
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CardTagFileTest {

    private val cards = CoreCardLibrary.auditedCards.distinctBy { it.id }

    @Test
    fun `every catalog card has a line, so no new card goes unread`() {
        val missing = cards.filter { it.id !in CardTagFile.lines }.map { CardTagSuggester.line(it.id, it.text) }

        assertThat(missing)
            .describedAs("check each against the card text, then add to src/main/resources${CardTagFile.RESOURCE}")
            .isEmpty()
    }

    @Test
    fun `every line names a catalog card`() {
        assertThat(CardTagFile.lines.keys - cards.map { it.id }.toSet()).isEmpty()
    }

    /** A tag the text suggests is either on the line or rejected there as "!TAG". */
    @Test
    fun `no suggested tag is silently left out`() {
        val gaps = cards.mapNotNull { card ->
            val words = CardTagFile.lines[card.id].orEmpty()
            val missing = CardTagSuggester.words(card.text).filterNot { suggestion ->
                suggestion in words || "!" + suggestion.substringBefore('=') in words
            }
            if (missing.isEmpty()) null else "${card.id}: ${missing.joinToString(" ")}"
        }

        assertThat(gaps).isEmpty()
    }

    @Test
    fun `catalog cards carry their tags`() {
        val tags = cards.single { it.id == "urchin" }.tags

        assertThat(CardTag.PLAY in tags).isTrue()
        assertThat(tags.amount(CardTag.STEAL)).isEqualTo(1)
        assertThat(CardTag.REAP in tags).isFalse()
    }

    @Test
    fun `tag words parse with and without a number`() {
        val tags = CardTags.of(listOf("STEAL=2", "DRAW"))

        assertThat(tags.amount(CardTag.STEAL)).isEqualTo(2)
        assertThat(tags.amount(CardTag.DRAW)).isNull()
        assertThat(tags.any(CardTag.STUN, CardTag.DRAW)).isTrue()
    }
}
