package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.model.CardKey

/**
 * Cards that forge a key outside the forge step, listed once so a new set adds them in one place.
 * `KeyCheatValuation.keyCheatNeed` says what amber each one needs.
 */
enum class KeyCheat(
    val cardId: String,
    /** Only counted with `keys.aoaKeyCheats`. */
    val aoa: Boolean = false,
    /** Only counted with `keys.wcKeyCheats`. */
    val wc: Boolean = false,
    /** An archive-from-hand effect hides it before anything else. */
    val archivedFirst: Boolean = false
) {
    KEY_CHARGE("key-charge", archivedFirst = true),
    CHOTA_HAZRI("chota-hazri", archivedFirst = true),
    KEY_OF_DARKNESS("key-of-darkness", archivedFirst = true),
    KEY_ABDUCTION("key-abduction"),
    EPIC_QUEST("epic-quest"),
    NIGHTFORGE("nightforge", aoa = true, archivedFirst = true),
    MIGHT_MAKES_RIGHT("might-makes-right", aoa = true),
    DATA_FORGE("data-forge", wc = true, archivedFirst = true),
    IMPERIAL_FORGE("imperial-forge", wc = true, archivedFirst = true),
    FORGING_AN_ALLIANCE("forging-an-alliance", wc = true, archivedFirst = true);

    companion object {
        private val byId = entries.associateBy { it.cardId }

        /** The key cheat [cardId] is, or null. [includeAoa] and [includeWc] are the `keys.aoaKeyCheats` and `keys.wcKeyCheats` switches. */
        fun of(cardId: String, includeAoa: Boolean, includeWc: Boolean = false): KeyCheat? =
            byId[CardKey.id(cardId)]?.takeIf { (includeAoa || !it.aoa) && (includeWc || !it.wc) }
    }
}
