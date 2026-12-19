package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.DamageComboTags
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Every card that spreads damage or destroys damaged creatures is tagged in `ai/damage-combo.txt`, or reviewed here. */
class DamageComboTagsTest {

    private val tags = DamageComboTags()
    private val spreadText = Regex("""deal \d+<d> to each""", RegexOption.IGNORE_CASE)
    private val payoffText = Regex("""destroy (each|a) damaged creature""", RegexOption.IGNORE_CASE)

    /** Reviewed: matched by the text, but not a spread source / payoff the AI can bind (yet). */
    private val exempt = mapOf(
        "bilgum-avalanche" to "after a forge, not a play/reap trigger",
        "firespitter" to "Before Fight trigger",
        "pingle-who-annoys" to "enters-play trigger",
        "autocannon" to "enters-play trigger of other cards",
        "lord-golgotha" to "Before Fight, neighbors only",
        "irradiated-æmber" to "conditional on the opponent's amber, enemy creatures only",
        "qyxxlyx-plague-master" to "Humans only",
        "longfused-mines" to "Omni artifact, enemies not on a flank (trigger not supported)",
        "charge" to "damage to a single enemy per played creature",
        "cleansing-wave" to "heals",
        "phoenix-heart" to "upgrade; damage on its host's destruction",
        "irradiated-mber" to "conditional on the opponent's amber (sanitized id of irradiated-æmber)",
        "word-of-returning" to "damages only creatures with amber",
        "bingle-bangbang" to "Before Fight, neighbors only",
        "terrordactyl" to "Before Fight, neighbors of the fought creature only",
        "cowfyne" to "Before Fight, neighbors only",
        "fyre-breath" to "Upgrade, damages the neighbors of the creature it fights",
        "mbertracker" to "Play, enemy creatures with amber only",
        "molephin" to "Reaction to a steal, damages enemy creatures once per stolen amber",
        "festering-touch" to "up to 2 chosen creatures, not a spread",
        "no-safety-in-numbers" to "hits only crowded houses, a wipe of a kind, not a spread source",
        "spike-trap" to "Omni, sacrifices itself, flank creatures only",
        "groupthink-tank" to "Action, hits creatures sharing a house with a neighbor, both sides",
        "mega-cowfyne" to "Before Fight, neighbors only",
        "brammo" to "enemy flank creatures only",
        "pain-reaction" to "neighbors of a creature it destroys",
        "carpet-phloxem" to "only with no friendly creatures",
        "whistling-darts" to "enemy creatures only",
        "they-re-everywhere" to "enemy creatures only"
    )

    @Test
    fun `tagged ids exist in the catalog`() {
        val ids = CoreCardLibrary.cards.map { it.id }.toSet()
        assertThat(tags.ids() - ids).isEmpty()
    }

    @Test
    fun `every spread damage and damaged-destruction card is tagged or reviewed`() {
        val untagged = CoreCardLibrary.auditedCards
            .filter { spreadText.containsMatchIn(it.text) || payoffText.containsMatchIn(it.text) }
            .map { it.id }.distinct()
            .filter { tags.tagFor(it) == null && it !in exempt }
        assertThat(untagged).describedAs("add to ai/damage-combo.txt or to the exempt list with a reason").isEmpty()
    }
}
