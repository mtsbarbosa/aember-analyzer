package com.aember.analyzer.domain.ai

/**
 * Cards that forge a key outside the forge step, listed once so a new set adds them in one place.
 * `KeyCheatValuation.keyCheatNeed` says what amber each one needs.
 */
enum class KeyCheat(
    val cardId: String,
    /** Only counted with `keys.aoaKeyCheats`. */
    val aoa: Boolean = false,
    /** An archive-from-hand effect hides it before anything else. */
    val archivedFirst: Boolean = false
) {
    KEY_CHARGE("key-charge", archivedFirst = true),
    CHOTA_HAZRI("chota-hazri", archivedFirst = true),
    KEY_OF_DARKNESS("key-of-darkness", archivedFirst = true),
    KEY_ABDUCTION("key-abduction"),
    EPIC_QUEST("epic-quest"),
    NIGHTFORGE("nightforge", aoa = true, archivedFirst = true),
    MIGHT_MAKES_RIGHT("might-makes-right", aoa = true);

    companion object {
        private val byId = entries.associateBy { it.cardId }

        /** The key cheat [cardId] is, or null. [includeAoa] is the `keys.aoaKeyCheats` switch. */
        fun of(cardId: String, includeAoa: Boolean): KeyCheat? = byId[cardId]?.takeIf { includeAoa || !it.aoa }
    }
}
