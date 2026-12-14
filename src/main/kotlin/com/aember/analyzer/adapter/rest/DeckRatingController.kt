package com.aember.analyzer.adapter.rest

import com.aember.analyzer.application.DeckRatingReport
import com.aember.analyzer.application.DeckRatingService
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/** `POST /api/decks/{uuid}/rate`: imports the deck if needed and rates it against its set and against all sets. */
@RestController
@RequestMapping("/api/decks")
class DeckRatingController(private val deckRatingService: DeckRatingService) {

    @PostMapping("/{uuid}/rate")
    fun rate(
        @PathVariable uuid: String,
        @RequestParam(defaultValue = "30") matchesPerPairing: Int,
        @RequestParam(defaultValue = "0") baseSeed: Long,
        @RequestParam(defaultValue = "tactical") ai: String,
        @RequestParam(defaultValue = "false") addToPool: Boolean
    ): DeckRatingReport = deckRatingService.rate(uuid, matchesPerPairing, baseSeed, ai, addToPool)
}
