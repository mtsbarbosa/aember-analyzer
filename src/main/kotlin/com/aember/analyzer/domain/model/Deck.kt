package com.aember.analyzer.domain.model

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
    private val houseById: Map<String, House> by lazy {
        // A maverick or anomaly copy goes first: it decides when the deck also holds an ordinary copy.
        HashMap<String, House>().also { map ->
            cards.sortedByDescending { it.maverick || it.anomaly }
                .forEach { map.putIfAbsent(it.cardId, it.effectiveHouse) }
        }
    }

    /** The house this deck lists [cardId] under, or null when the deck does not hold it. */
    fun houseOf(cardId: String): House? = houseById[CardKey.id(cardId)]
}
