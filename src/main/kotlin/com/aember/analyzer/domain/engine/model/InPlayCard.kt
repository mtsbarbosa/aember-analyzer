package com.aember.analyzer.domain.engine.model

import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/**
 * Represents a card that is currently in play or attached to a creature.
 *
 * `power`, `armor` and `keywords` hold the *effective* values (base + active
 * static effects, see [com.aember.analyzer.domain.engine.effects.EffectRegistry]);
 * the printed values are kept in `basePower` / `baseArmor` / `baseKeywords`.
 */
data class InPlayCard(
    val instanceId: String,
    val cardId: String,
    val ownerIndex: Int,
    var controllerIndex: Int,
    var zone: Zone,
    var house: House,
    var type: CardType,
    var exhausted: Boolean = true,
    var power: Int = 0,
    var armor: Int = 0,
    var damage: Int = 0,
    var capturedAmber: Int = 0,
    var stun: Boolean = false,
    var ward: Boolean = false,
    /** Ward tokens beyond the first (only a moved ward can stack them). */
    var extraWards: Int = 0,
    /** Damage it had when something marked it destroyed ([damage] then holds the mark). */
    var damageWhenMarked: Int = 0,
    /** Must fight if able until it fights (keyteki `enrage` token). */
    var enraged: Boolean = false,
    var elusiveUsed: Boolean = false,
    var attackedThisTurn: Boolean = false,
    var immuneToDamageThisTurn: Boolean = false,
    /** Nizak: invulnerable for as long as the current fight lasts. */
    var fightInvulnerable: Boolean = false,
    /** Armor already spent blocking damage (or stripped) this turn; keyteki `armorUsed`. */
    var armorUsedThisTurn: Int = 0,
    /** Cards placed facedown beneath this card (Masterplan). */
    val beneathCardIds: MutableList<String> = mutableListOf(),
    val grantedKeywordsThisTurn: MutableMap<String, Int> = mutableMapOf(),
    val removedKeywordsThisTurn: MutableSet<String> = mutableSetOf(),
    var usedThisTurn: Int = 0,
    /** House stored on the card at play/ability time (Restringuntus). */
    var chosenHouse: House? = null,
    var keywords: Map<String, Int> = emptyMap(),
    var traits: List<String> = emptyList(),
    var upgrades: MutableList<InPlayCard> = mutableListOf(),
    var neighbors: MutableList<String> = mutableListOf(),
    /** Instance id of the creature this upgrade is attached to, when zone == UPGRADE. */
    var hostId: String? = null,
    /**
     * This copy as zones write it ([com.aember.analyzer.domain.model.CardKey]): [cardId], plus its enhancements. Write
     * this, not [cardId], when the card goes back to a deck, hand, discard, archives or purged pile.
     */
    val key: String = cardId
) {
    var basePower: Int = power
    var baseArmor: Int = armor
    var baseKeywords: Map<String, Int> = keywords
    /** Printed house; temporary house changes (Brain Stem Antenna) restore this at turn start. */
    var baseHouse: House = house
    /** Lord Invidius: the house this creature belongs to while the player [houseControllerIndex] controls it. */
    var houseWhileControlled: House? = null
    var houseControllerIndex: Int = -1
    /** Set once a script moved this card out of play itself, so destroy/discard paths do not move it again. */
    var relocated: Boolean = false

    /** +1 power counters (already included in [basePower]), so effects can remove them. */
    var powerCounters: Int = 0

    /** Named counters other than power counters (fuse, disruption, glory): see the cards that use them. */
    val counters: MutableMap<String, Int> = mutableMapOf()
    var doomCounter: Boolean = false
    var blanked: Boolean = false
    /** Mimic Gel: the card whose text box and printed values this creature copied. */
    var copyOf: String? = null
    /** A copy (Mimic Gel, Mimicry) has the copied card's bonus icons: the [com.aember.analyzer.domain.model.CardKey] of that card. */
    var copiedKey: String? = null
    /** Etan's Jar: the card id named when it was played. */
    var namedCardId: String? = null
    /** Keywords and traits gained until the start of a player's next turn (the Mutation actions). */
    val timedGrants: MutableList<TimedGrant> = mutableListOf()
    /** Animator: the house this artifact has when it stops being a creature; null while it is not animated. */
    var animatedFromHouse: House? = null
    /** Creature cards whose text box this creature has gained for the rest of the turn (Creed of Nurture). */
    val gainedText: MutableList<String> = mutableListOf()
    /** [traits] as they were before the first gained text box. */
    var traitsBeforeGainedText: List<String>? = null
    /** Lethal Distraction: extra damage each time this creature takes damage this turn. */
    var bonusDamageThisTurn: Int = 0
    var armorBonusThisTurn: Int = 0

    /** What armor can still block this turn. */
    val armorLeft: Int get() = (armor - armorUsedThisTurn).coerceAtLeast(0)

    /** Uses up armor against [amount] damage and returns what gets through. */
    fun spendArmor(amount: Int): Int {
        val used = minOf(amount, armorLeft)
        armorUsedThisTurn += used
        return amount - used
    }
    /** Into the Fray: "Fight: Ready this creature" for the rest of the turn. */
    var readiesAfterFightThisTurn: Boolean = false

    /** [com.aember.analyzer.domain.engine.CardLibrary.scriptOf]'s last lookup; scripts are asked for constantly. */
    @get:com.fasterxml.jackson.annotation.JsonIgnore
    var foundScript: com.aember.analyzer.domain.engine.FoundScript? = null
}

/** [keyword] (with [value]) and [trait], lasting until the start of player [until]'s next turn. */
data class TimedGrant(val until: Int, val keyword: String, val value: Int, val trait: String, val addedTrait: Boolean)

/** Cannot be dealt damage or destroyed. */
val InPlayCard.invulnerable: Boolean get() = fightInvulnerable || hasKeyword(Keyword.INVULNERABLE)

fun InPlayCard.hasKeyword(keyword: Keyword): Boolean = keywordValue(keyword) > 0

private val keywordNames = Keyword.entries.map { it.name.lowercase() }

fun InPlayCard.keywordValue(keyword: Keyword): Int = keywords[keywordNames[keyword.ordinal]] ?: 0

/** Uses up one ward token. */
fun InPlayCard.spendWard() {
    if (extraWards > 0) extraWards-- else ward = false
}
