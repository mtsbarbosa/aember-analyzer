package com.aember.analyzer.domain.ai

/** The card tags the AI reads from `ai/` resources. Loaded once and shared by every AI instance. */
class AiKnowledge private constructor(
    private val situational: Map<String, SituationalTag>,
    private val aoaSituational: Map<String, SituationalTag>,
    private val wcSituational: Map<String, SituationalTag>,
    private val mmSituational: Map<String, SituationalTag>,
    val playTiming: PlayTimingTags,
    val damageCombo: DamageComboTags,
    val burstWeights: Map<String, Int>,
    /** Artifacts whose ready action is no reason to choose their house. */
    val supportArtifacts: Set<String>
) {
    fun situationalTags(includeAoa: Boolean, includeWc: Boolean = false, includeMm: Boolean = false): Map<String, SituationalTag> =
        situational + (if (includeAoa) aoaSituational else emptyMap()) + (if (includeWc) wcSituational else emptyMap()) +
            (if (includeMm) mmSituational else emptyMap())

    companion object {
        val bundled: AiKnowledge by lazy {
            AiKnowledge(
                situationalTags("/ai/situational-cards.txt"),
                situationalTags("/ai/situational-cards-aoa.txt"),
                situationalTags("/ai/situational-cards-wc.txt"),
                situationalTags("/ai/situational-cards-mm.txt"),
                PlayTimingTags(),
                DamageComboTags(),
                weights("/ai/burst-cards.txt"),
                pairs("/ai/support-artifacts.txt").map { it.first }.toSet()
            )
        }

        /** The "<card-id> <value>" lines of a resource, comments stripped. */
        private fun pairs(resource: String): List<Pair<String, String>> {
            val stream = AiKnowledge::class.java.getResourceAsStream(resource) ?: return emptyList()
            return stream.bufferedReader().readLines()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size == 2) parts[0] to parts[1] else null
                }
        }

        private fun situationalTags(resource: String): Map<String, SituationalTag> =
            pairs(resource).mapNotNull { (id, name) ->
                runCatching { SituationalTag.valueOf(name) }.getOrNull()?.let { id to it }
            }.toMap()

        private fun weights(resource: String): Map<String, Int> =
            pairs(resource).mapNotNull { (id, value) -> value.toIntOrNull()?.let { id to it } }.toMap()
    }
}
