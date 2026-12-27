package com.aember.analyzer.domain.model

import com.fasterxml.jackson.annotation.JsonIgnore

data class Deck(
    val id: Long? = null,
    val uuid: String,
    val name: String,
    val expansion: Int,
    val identity: String,
    val houses: List<House>,
    val cards: List<DeckCard>,
    val isAlliance: Boolean = false
) {
    /** Only mavericks and anomalies can sit in another house than the printed one; most decks have none. */
    @get:JsonIgnore
    val hasMovedCards: Boolean by lazy { cards.any { it.maverick || it.anomaly } }

    private val houseById: Map<String, House> by lazy {
        HashMap<String, House>().also { map -> cards.forEach { map.putIfAbsent(it.cardId, it.effectiveHouse) } }
    }

    /** The house this deck lists [cardId] under, or null when the deck does not hold it. */
    fun houseOf(cardId: String): House? = houseById[cardId]
}
