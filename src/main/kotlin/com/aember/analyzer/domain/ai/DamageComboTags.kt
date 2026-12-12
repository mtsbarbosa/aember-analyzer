package com.aember.analyzer.domain.ai

/** Spread damage sources and damage-based destruction cards (`ai/damage-combo.txt`). */
sealed interface DamageComboTag {
    /** [scope]: ALL or OTHER; [triggers] holds 'P' (play) and/or 'R' (reap). */
    data class Spread(val scope: String, val damage: Int, val triggers: String) : DamageComboTag {
        val onPlay get() = 'P' in triggers
        val onReap get() = 'R' in triggers
        val hitsItself get() = scope == "ALL"
    }
    /** Destroys each damaged creature. */
    data object PayoffEach : DamageComboTag
    /** Destroys one damaged creature. */
    data object PayoffOne : DamageComboTag
}

class DamageComboTags(private val tags: Map<String, DamageComboTag> = load()) {
    fun tagFor(cardId: String): DamageComboTag? = tags[cardId]
    fun spread(cardId: String): DamageComboTag.Spread? = tags[cardId] as? DamageComboTag.Spread
    fun isPayoffEach(cardId: String) = tags[cardId] == DamageComboTag.PayoffEach
    fun isPayoffOne(cardId: String) = tags[cardId] == DamageComboTag.PayoffOne
    fun ids(): Set<String> = tags.keys

    companion object {
        const val RESOURCE = "/ai/damage-combo.txt"

        fun load(): Map<String, DamageComboTag> {
            val stream = DamageComboTags::class.java.getResourceAsStream(RESOURCE) ?: return emptyMap()
            val out = mutableMapOf<String, DamageComboTag>()
            stream.bufferedReader().readLines().forEachIndexed { n, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val p = line.split(Regex("\\s+"))
                val tag: DamageComboTag = when (p.getOrNull(1)) {
                    "SPREAD" -> {
                        require(p.size == 5 && p[2] in setOf("ALL", "OTHER") && p[4].all { it in "PR" }) {
                            "damage-combo.txt line ${n + 1}: expected '<id> SPREAD ALL|OTHER <damage> <P|R letters>', got '$line'"
                        }
                        DamageComboTag.Spread(p[2], p[3].toInt(), p[4])
                    }
                    "PAYOFF_EACH" -> DamageComboTag.PayoffEach
                    "PAYOFF_ONE" -> DamageComboTag.PayoffOne
                    else -> error("damage-combo.txt line ${n + 1}: unknown tag in '$line'")
                }
                out[p[0]] = tag
            }
            return out
        }
    }
}
