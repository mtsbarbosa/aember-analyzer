package com.aember.analyzer.infrastructure.rest

import com.aember.analyzer.domain.model.CardSlug
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.domain.ports.DeckImportException
import com.fasterxml.jackson.databind.JsonNode

object MasterVaultDeckParser {

    fun parse(root: JsonNode, catalog: CardCatalogPort): Deck {
        val deckNode = root.get("data") ?: throw DeckImportException("Missing deck data")
        val uuid = deckNode.get("id")?.asText()
            ?: throw DeckImportException("Missing deck id")
        val name = deckNode.get("name")?.asText() ?: uuid
        val expansion = deckNode.get("expansion")?.asInt()
            ?: throw DeckImportException("Missing expansion in deck $uuid")
        val houses = deckNode.get("_links")?.get("houses")?.map {
            parseHouse(it.asText())
        } ?: emptyList()
        val cardUuidList = deckNode.get("_links")?.get("cards")?.map { it.asText() }
            ?: emptyList()
        // One entry per enhanced copy: copies of one card (one uuid) can carry different icons.
        val bonusIcons: Map<String, List<List<String>>> = deckNode.get("bonus_icons")?.groupBy(
            { it.get("card_id").asText() },
            { it.get("bonus_icons").map { icon -> icon.asText() } }
        ) ?: emptyMap()

        val linkedCards = root.get("_linked")?.get("cards")?.associateBy { it.get("id").asText() }
            ?: emptyMap<String, JsonNode>()

        if (catalog.loadByExpansion(expansion).isEmpty()) {
            throw DeckImportException("Expansion $expansion is not supported")
        }

        val cardCounts = cardUuidList.groupingBy { it }.eachCount()
        val deckCards = cardCounts.flatMap { (cardUuid, count) ->
            val linkedCard = linkedCards[cardUuid]
                ?: throw DeckImportException("Missing linked card data for $cardUuid")
            val copies = bonusIcons[cardUuid].orEmpty()
            // One row per distinct set of icons; a copy without an entry has none.
            List(count) { copies.getOrElse(it) { emptyList() } }
                .groupingBy { it }.eachCount()
                .map { (icons, sameIcons) -> parseDeckCard(linkedCard, sameIcons, icons, catalog) }
        }

        return Deck(
            uuid = uuid,
            name = name,
            expansion = expansion,
            identity = CardSlug.fromTitle(name),
            houses = houses,
            cards = deckCards
        )
    }

    private fun parseDeckCard(
        node: JsonNode,
        count: Int,
        bonusIcons: List<String>,
        catalog: CardCatalogPort
    ): DeckCard {
        val title = node.get("card_title")?.asText()
            ?: throw DeckImportException("Missing card title")
        val slug = CardSlug.fromTitle(title)
        // A few names slug differently from their keyteki id (Z.Y.X. Researcher is `zyx-researcher`).
        val catalogCard = catalog.findById(slug)
            ?: catalog.loadAll().firstOrNull { it.name.trim().equals(title.trim(), ignoreCase = true) }
            ?: throw DeckImportException("Unknown card: $title ($slug)")

        val isMaverick = node.get("is_maverick")?.asBoolean() == true
        val isAnomaly = node.get("is_anomaly")?.asBoolean() == true
        // The house Master Vault sends, always: some MM cards are printed in several houses, and a reprint can
        // have changed house (Orb of Wonder), while the catalog keeps one row per card.
        val effectiveHouse = node.get("house")?.asText()?.let { parseHouse(it) } ?: catalogCard.house
        val cardId = if (isGiganticArtHalf(node)) catalogCard.id + GIGANTIC_ART_SUFFIX else catalogCard.id
        val isNonDeck = node.get("is_non_deck")?.asBoolean() == true

        return DeckCard(
            cardId = cardId,
            count = count,
            effectiveHouse = effectiveHouse,
            maverick = isMaverick,
            anomaly = isAnomaly,
            enhancements = bonusIcons,
            isNonDeck = isNonDeck,
            imageUrl = node.get("front_image")?.asText()
        )
    }

    /** keyteki `isGiganticArtHalf`: both halves of a gigantic creature share one title. */
    private fun isGiganticArtHalf(node: JsonNode): Boolean {
        val type = node.get("card_type")?.asText()
        return type == "Creature2" || type == "Gigantic Creature Art" ||
            type == "Creature" && node.get("card_text")?.asText() == "" &&
            node.get("power")?.isNull == true && node.get("rarity")?.asText() == "Rare"
    }

    private const val GIGANTIC_ART_SUFFIX = "2"

    private fun parseHouse(value: String): House =
        House.parseOrNull(value) ?: throw DeckImportException("Unknown house: $value")
}
