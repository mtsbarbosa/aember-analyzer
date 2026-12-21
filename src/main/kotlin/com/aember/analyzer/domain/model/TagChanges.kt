package com.aember.analyzer.domain.model

/**
 * Tag changes for one AI variant, to A/B a tag without editing `card-tags.txt` (setting `tags`):
 * `card-id:+TAG`, `card-id:+TAG=3` (add or set the level) or `card-id:-TAG` (remove), entries separated by '|'.
 * The engine and the other side keep the tags of the file; only the variant's AI reads the changed ones.
 */
class TagChanges private constructor(private val entries: List<Entry>) {

    private data class Entry(val cardId: String, val add: Boolean, val tag: CardTag, val amount: Int?)

    val isEmpty: Boolean get() = entries.isEmpty()

    /** The cards of [catalog] with the changes applied; an unknown card or tag is an error. */
    fun applyTo(catalog: Map<String, CatalogCard>): Map<String, CatalogCard> {
        val changed = catalog.toMutableMap()
        for (e in entries) {
            val card = changed[e.cardId] ?: throw IllegalArgumentException("tags: unknown card '${e.cardId}'")
            changed[e.cardId] = card.copy(tags = if (e.add) card.tags.with(e.tag, e.amount) else card.tags.without(e.tag))
        }
        return changed
    }

    companion object {
        val NONE = TagChanges(emptyList())

        fun parse(spec: String): TagChanges {
            val entries = spec.split('|').map { it.trim() }.filter { it.isNotEmpty() }.map { raw ->
                val card = raw.substringBefore(':', "")
                val change = raw.substringAfter(':', "")
                require(card.isNotEmpty() && change.length > 1 && change[0] in "+-") { "bad tag change '$raw' (card:+TAG or card:+TAG=n or card:-TAG)" }
                val word = change.substring(1)
                val tag = CardTag.entries.firstOrNull { it.name == word.substringBefore('=') }
                    ?: throw IllegalArgumentException("tags: unknown tag '${word.substringBefore('=')}'")
                val amount = word.substringAfter('=', "").takeIf { it.isNotEmpty() }?.toIntOrNull()
                require('=' !in word || amount != null) { "bad tag level in '$raw'" }
                Entry(card, change[0] == '+', tag, amount)
            }
            return if (entries.isEmpty()) NONE else TagChanges(entries)
        }
    }
}
