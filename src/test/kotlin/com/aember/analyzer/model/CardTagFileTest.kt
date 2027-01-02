package com.aember.analyzer.model

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardTagFile
import com.aember.analyzer.domain.model.CardTags
import com.aember.analyzer.engine.support.CardTagSuggester
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.assertj.core.api.Assertions.entry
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

    @Test
    fun `a line is a card id and its words`() {
        val lines = CardTagFile.parse(listOf("urchin PLAY STEAL=1", "bare-card"))

        assertThat(lines).containsExactly(entry("urchin", listOf("PLAY", "STEAL=1")), entry("bare-card", emptyList()))
    }

    @Test
    fun `comments, blank lines and extra spaces are skipped`() {
        val lines = CardTagFile.parse(listOf("# header", "", "   ", "  urchin   PLAY  REAP  # why", "#urchin STUN"))

        assertThat(lines).containsExactly(entry("urchin", listOf("PLAY", "REAP")))
    }

    @Test
    fun `a rejected tag stays on the line but is not a tag`() {
        val tags = CardTagFile.tagsOf(listOf("PLAY", "!STEAL"))

        assertThat(tags.all).containsExactly(CardTag.PLAY)
    }

    @Test
    fun `a misspelled tag or level is an error`() {
        listOf("NOPE", "play", "STEAL=two").forEach { word ->
            assertThatThrownBy { CardTags.of(listOf(word)) }
                .describedAs(word)
                .isInstanceOf(IllegalArgumentException::class.java)
        }
    }

    /** The parser keeps the last line of an id, so an earlier one would be dropped without a word. */
    @Test
    fun `no card has two lines`() {
        val ids = javaClass.getResource(CardTagFile.RESOURCE)!!.readText().lines()
            .flatMap { CardTagFile.parse(listOf(it)).keys }

        assertThat(ids).doesNotHaveDuplicates()
    }

    @Test
    fun `an unknown card has no tags`() {
        assertThat(CardTagFile.of("no-such-card")).isEqualTo(CardTags.NONE)
    }
}
