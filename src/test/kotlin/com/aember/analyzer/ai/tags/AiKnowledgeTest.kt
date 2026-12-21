package com.aember.analyzer.ai.tags

import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.DamageComboTag
import com.aember.analyzer.domain.ai.DamageComboTags
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.PlayTimingTags
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The tag files are read by id, so a typo there silently drops a card's tag. */
class AiKnowledgeTest {

    private val knowledge = AiKnowledge.bundled
    private val library = CoreCardLibrary.create()

    @Test
    fun `every tagged id is a catalog card`() {
        val ids = knowledge.situationalTags(includeAoa = true, includeWc = true).keys + knowledge.burstWeights.keys +
            knowledge.supportArtifacts + DamageComboTags().ids() +
            PlayTiming.entries.flatMap { PlayTimingTags().cardsWith(it) }
        assertThat(ids.filter { library.cardData(it) == null }).isEmpty()
    }

    @Test
    fun `AoA tags come only when asked for, on top of the Core ones`() {
        val core = knowledge.situationalTags(includeAoa = false)
        val all = knowledge.situationalTags(includeAoa = true)
        assertThat(core).isNotEmpty()
        assertThat(all).containsAllEntriesOf(core).hasSizeGreaterThan(core.size)
    }

    @Test
    fun `burst weights and support artifacts are read without their comments`() {
        assertThat(knowledge.burstWeights).containsEntry("full-moon", 2).containsEntry("mother", 1)
        assertThat(knowledge.supportArtifacts).contains("flamethrower", "hallowed-shield")
    }

    @Test
    fun `a payoff is either for each damaged creature or for one`() {
        val tags = DamageComboTags(
            mapOf("each" to DamageComboTag.PayoffEach, "one" to DamageComboTag.PayoffOne)
        )
        assertThat(listOf("each", "one", "none").map(tags::isPayoffEach)).containsExactly(true, false, false)
        assertThat(listOf("each", "one", "none").map(tags::isPayoffOne)).containsExactly(false, true, false)
        assertThat(tags.spread("each")).isNull()
    }
}
