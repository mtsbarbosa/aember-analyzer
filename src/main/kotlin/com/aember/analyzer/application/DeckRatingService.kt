package com.aember.analyzer.application

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.ports.DeckRepository
import com.aember.analyzer.domain.rating.PoolDeckRating
import org.springframework.stereotype.Service

/**
 * "Rate my new deck": one deck against its own set's pool and against the pool of all sets.
 * The two Aember Scores are anchored on different medians, so only `all` compares decks across sets.
 */
@Service
class DeckRatingService(
    private val deckRepository: DeckRepository,
    private val deckImportService: DeckImportService,
    private val deckPoolService: DeckPoolService,
    private val library: CardLibrary
) {

    fun rate(
        deckUuid: String,
        matchesPerPairing: Int = 30,
        baseSeed: Long = 0L,
        ai: String = "tactical",
        addToPool: Boolean = false
    ): DeckRatingReport {
        val deck = deckRepository.findByUuid(deckUuid) ?: deckImportService.importByUuid(deckUuid)
        val setPool = SET_POOLS[deck.expansion]
            ?: throw IllegalArgumentException("No pool for expansion ${deck.expansion} (supported: $SET_POOLS)")

        val set = deckPoolService.rateDeckAgainstPool(setPool, deck.uuid, matchesPerPairing, baseSeed, ai)
        val all = deckPoolService.rateDeckAgainstPool(DeckPoolService.ALL_POOL, deck.uuid, matchesPerPairing, baseSeed, ai)
        // Added afterwards: the deck's own ratings must still anchor on the current ladders.
        if (addToPool) deckPoolService.addToPool(setPool, deck.uuid)

        val gaps = deck.cards.map { it.cardId }.distinct().mapNotNull { cardId ->
            val fidelity = library.scriptFor(cardId).fidelity()
            if (fidelity.level == FidelityLevel.FULL || fidelity.level == FidelityLevel.VANILLA) null
            else CardGap(cardId, fidelity.level.name, fidelity.notes)
        }
        val notes = listOf(set, all).filter { it.aemberScore == null }.map {
            "No ladder over exactly the '${it.poolKey}' pool: run POOL=${it.poolKey} tools/rerun-ladder.sh to get a score"
        }
        return DeckRatingReport(deck.uuid, deck.name, deck.expansion, score(set), score(all), gaps, notes)
    }

    private fun score(r: PoolDeckRating) = PoolScore(
        pool = r.poolKey,
        aemberScore = r.aemberScore,
        aemberScoreLow = r.aemberScoreLow,
        aemberScoreHigh = r.aemberScoreHigh,
        percentile = r.percentile,
        wins = r.wins,
        losses = r.losses,
        draws = r.draws,
        winRate = r.winRate,
        timeouts = r.timeouts,
        failedMatches = r.failedMatches,
        anchorBatchUuid = r.anchorBatchUuid
    )

    companion object {
        private val SET_POOLS = mapOf(341 to "cota", 435 to "aoa", 452 to "wc")
    }
}

data class DeckRatingReport(
    val deckUuid: String,
    val deckName: String,
    val expansion: Int,
    val set: PoolScore,
    val all: PoolScore,
    /** Cards the engine does not implement in full, so a score with gaps is visible. */
    val cardsNotFull: List<CardGap>,
    val notes: List<String>
)

data class PoolScore(
    val pool: String,
    val aemberScore: Double?,
    val aemberScoreLow: Double?,
    val aemberScoreHigh: Double?,
    val percentile: Double?,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val winRate: Double,
    val timeouts: Int,
    val failedMatches: Int,
    val anchorBatchUuid: String?
)

data class CardGap(val cardId: String, val level: String, val notes: String)
