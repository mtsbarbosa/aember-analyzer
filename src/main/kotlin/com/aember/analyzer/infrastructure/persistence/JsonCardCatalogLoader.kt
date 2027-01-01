package com.aember.analyzer.infrastructure.persistence

import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.Rarity
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.nio.file.Path

@Component
class JsonCardCatalogLoader(
    private val objectMapper: ObjectMapper,
    @Value("\${keyteki.data.path}") private val basePath: String
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun loadCoreSet(): List<CatalogCard> = loadPack("CotA.json")

    /**
     * Every supported set, one row per card id. A reprint keeps the printing of the first set that
     * has it (release order), so Core rows never move to a later expansion.
     */
    fun loadSupportedSets(): List<CatalogCard> =
        loadExpansions().mapNotNull { it.pack }.distinct().flatMap { loadPack(it) }.distinctBy { it.id }

    /** The supported expansions of keyteki's `expansions.json`, in release order. */
    fun loadExpansions(): List<ExpansionInfo> {
        val root = objectMapper.readTree(Path.of(basePath, "expansions.json").toFile())
        val byId = root.associateBy { it.get("id").asInt() }
        return SUPPORTED_EXPANSIONS.map { id ->
            val node = byId[id] ?: error("Expansion $id is missing from expansions.json")
            // An anomaly expansion (WC 453) has no pack of its own: its cards sit in the parent set's pack.
            // It shares the parent's code in keyteki; `expansions.code` is unique here, so it gets a suffix.
            val pack = node.get("pack")?.asText()
            val code = node.get("code").asText().let { if (pack == null) "$it-A" else it }
            ExpansionInfo(id, code, node.get("name").asText(), pack)
        }
    }

    fun loadPack(fileName: String): List<CatalogCard> {
        val path = Path.of(basePath, "packs", fileName)
        logger.info("Loading card catalog from $path")
        val root = objectMapper.readTree(path.toFile())
        val cardsNode = root.get("cards") ?: return emptyList()
        return cardsNode.mapNotNull { parseCard(it) }
    }

    private fun parseCard(node: JsonNode): CatalogCard? {
        val id = node.get("id")?.asText() ?: return null
        val expansion = node.get("expansion")?.asInt() ?: 0
        val text = node.get("text")?.asText() ?: ""
        // The art half of a gigantic creature has no power, armor or traits of its own (keyteki's GiganticCard),
        // although the pack repeats the other half's.
        val artHalf = Gigantic.isTop(sanitizeId(id))
        return CatalogCard(
            id = sanitizeId(id),
            name = node.get("name")?.asText() ?: id,
            number = node.get("number")?.asText() ?: "",
            image = node.get("image")?.asText() ?: "",
            expansion = expansion,
            house = parseHouse(node.get("house")?.asText() ?: return null),
            type = parseType(node.get("type")?.asText() ?: return null),
            rarity = parseRarity(node.get("rarity")?.asText() ?: "Common"),
            amber = node.get("amber")?.asInt() ?: 0,
            armor = node.get("armor")?.takeIf { !it.isNull && !artHalf }?.asInt(),
            power = if (artHalf) 0 else node.get("power")?.takeIf { !it.isNull }?.asInt(),
            // Core text is left exactly as printed in the pack.
            text = if (expansion == CORE_EXPANSION) text else CardText.normalize(text),
            keywords = node.get("keywords")?.map { it.asText() } ?: emptyList(),
            traits = if (artHalf) emptyList() else node.get("traits")?.map { it.asText() } ?: emptyList()
        )
    }

    private fun parseHouse(value: String): House = House.parse(value)

    private fun parseType(value: String): CardType =
        when (value.lowercase()) {
            "action" -> CardType.ACTION
            "artifact" -> CardType.ARTIFACT
            "creature" -> CardType.CREATURE
            "upgrade" -> CardType.UPGRADE
            "token creature" -> CardType.TOKEN_CREATURE
            "prophecy" -> CardType.PROPHECY
            else -> throw IllegalArgumentException("Unknown card type: $value")
        }

    private fun parseRarity(value: String): Rarity =
        when (value.lowercase()) {
            "common" -> Rarity.COMMON
            "uncommon" -> Rarity.UNCOMMON
            "rare" -> Rarity.RARE
            else -> Rarity.SPECIAL
        }

    private fun sanitizeId(id: String): String =
        id.lowercase().replace("[^a-z0-9\\-]".toRegex(), "")

    companion object {
        const val CORE_EXPANSION = 341

        /** Call of the Archons, Age of Ascension, Worlds Collide and its anomalies, Mass Mutation. */
        val SUPPORTED_EXPANSIONS = listOf(CORE_EXPANSION, 435, 452, 453, 479)
    }
}

data class ExpansionInfo(val id: Int, val code: String, val name: String, val pack: String?)

/**
 * Rewrites later packs' card text into the Core conventions the AI and the lint tests read: amber and
 * damage as `<A>` / `<D>` (AoA writes bare `1A` / `2D` / "your A") and plain spaces for line breaks.
 */
object CardText {
    private val whitespace = Regex("[\\s\\u000b\\u00a0\\u202f\\ufeff]+")
    private val counted = Regex("""(?<![\w<])(\d+|X) ?([AD])(?![\w>])""")

    /** A capital A in mid-sentence is amber; the article "a" is only capitalized after punctuation. */
    private val bareAmber = Regex("""(?<=[a-z’,] )A(?![\w’'>-])""")

    fun normalize(text: String): String =
        text.replace(whitespace, " ").trim()
            .replace(counted, "$1<$2>")
            .replace(bareAmber, "<A>")
            // Po's Pixies opens a sentence with amber, where the article "a" would look the same.
            .replace("A stolen or captured", "<A> stolen or captured")
}
