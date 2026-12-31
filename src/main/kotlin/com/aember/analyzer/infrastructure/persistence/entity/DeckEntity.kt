package com.aember.analyzer.infrastructure.persistence.entity

import jakarta.persistence.CascadeType
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.OneToMany
import jakarta.persistence.OrderBy
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "decks")
class DeckEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null,
    val uuid: String = "",
    val name: String = "",
    val identity: String = "",
    val expansionId: Int = 0,
    val isAlliance: Boolean = false,
    val createdAt: Instant = Instant.now(),
    // Loaded in the order they were saved: a match shuffles the card list with its seed, so an order left to the
    // database would deal another game for the same seed.
    @OneToMany(mappedBy = "deck", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id")
    val houses: MutableList<DeckHouseEntity> = mutableListOf(),
    @OneToMany(mappedBy = "deck", cascade = [CascadeType.ALL], orphanRemoval = true)
    @OrderBy("id")
    val cards: MutableList<DeckCardEntity> = mutableListOf()
)
