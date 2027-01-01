package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.PlayTimingTags
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Guards `ai/play-timing.txt`: tagged ids exist in the catalog, and every card whose text pays per
 * creature played is either tagged BEFORE_CREATURES or listed below with a reason, so a new card of that
 * family (any set) cannot silently be left out.
 */
class PlayTimingTagsTest {

    private val tags = PlayTimingTags()

    private val creaturePlayText = Regex(
        """(each time|after) you play (a|another|an|each) (non-\w+ |\w+ )?creature|each creature you play|creatures? you play""",
        RegexOption.IGNORE_CASE
    )

    /** Reviewed: matched by the text but sequencing does not matter (or is a measured candidate). */
    private val exempt = mapOf(
        "tunk" to "heals itself; order of plays is irrelevant",
        "blypyp" to "reap effect for the next Mars creature, not a per-play payout",
        "brain-stem-antenna" to "upgrade reaction on its host; no hand-order lever",
        "sci-officer-morpheus" to "WC: repeats play effects, no payout per play; timing is a Phase D question",
        "harmonia" to "WC: pays when we are behind on creatures, not per play; timing is a Phase D question",
        "charge" to "candidate: tag BEFORE_CREATURES after its own ladder A/B (damage payout, few decks)",
        "dark-mber-vault" to "MM: draws per Mutant creature played; timing is a Phase D question"
    )

    @Test
    fun `tagged ids exist in the catalog`() {
        val ids = CoreCardLibrary.cards.map { it.id }.toSet()
        assertThat(PlayTiming.entries.flatMap { tags.cardsWith(it) }.toSet() - ids).isEmpty()
    }

    @Test
    fun `every creature-play payout card is tagged or reviewed`() {
        val untagged = CoreCardLibrary.auditedCards
            .filter { creaturePlayText.containsMatchIn(it.text) }
            .map { it.id }
            .filter { !tags.has(it, PlayTiming.BEFORE_CREATURES) && it !in exempt }
        assertThat(untagged).describedAs("add to ai/play-timing.txt or to the exempt list with a reason").isEmpty()
    }

    @Test
    fun `exemptions do not shadow tagged cards`() {
        assertThat(exempt.keys.filter { tags.has(it, PlayTiming.BEFORE_CREATURES) }).isEmpty()
        assertThat(tags.cardsWith(PlayTiming.BEFORE_CREATURES)).contains("full-moon", "hunting-witch")
    }
}
