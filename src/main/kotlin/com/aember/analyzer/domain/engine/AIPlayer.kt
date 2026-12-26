package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.model.GameState

interface AIPlayer {
    fun choose(game: GameState, actions: List<Action>): Action

    /** Whether to take the archives into hand this turn: optional, but all or nothing (keyteki `HousePhase`). */
    fun chooseArchivePickup(game: GameState): Boolean = true

    /**
     * "You may archive a friendly creature or artifact" (Vezyma Thinkdrone): the card to archive, or null to decline.
     * Default: the most damaged creature, else the biggest, else an artifact.
     */
    fun chooseArchiveFromPlay(
        game: GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        candidates: List<com.aember.analyzer.domain.engine.model.InPlayCard>
    ): com.aember.analyzer.domain.engine.model.InPlayCard? = com.aember.analyzer.domain.engine.dsl.defaultArchiveFromPlay(candidates)

    /** Whether [player] takes the mulligan on their starting hand (default: keep). */
    fun chooseMulligan(game: GameState, player: com.aember.analyzer.domain.engine.model.PlayerState): Boolean = false

    /** Whether to turn down a "you may" fight whose best option is worth [value]. */
    fun declinesOptionalFight(value: Double): Boolean = false

    /** Which of [candidates] (our creatures in play) an effect takes back to hand; null = the card's default. */
    fun chooseCreatureToReturn(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        candidates: List<com.aember.analyzer.domain.engine.model.InPlayCard>
    ): com.aember.analyzer.domain.engine.model.InPlayCard? = null

    /** Which of our creatures a "return a friendly creature to your hand" effect takes (Hit and Run); null = the card's default. */
    fun chooseBounce(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        candidates: List<com.aember.analyzer.domain.engine.model.InPlayCard>
    ): com.aember.analyzer.domain.engine.model.InPlayCard? = null

    /** Placement index for a creature an effect puts into play; null = the engine's default (left flank). */
    fun chooseFlank(player: com.aember.analyzer.domain.engine.model.PlayerState, cardId: String): Int? = null

    /** Which of [candidates] (creatures in our discard) an effect plays; null = the card's default. */
    fun choosePlayFromDiscard(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        candidates: List<String>
    ): String? = null

    /** The only house whose discarded creatures [player] shuffles back into their deck; null = all of them. */
    fun chooseReshuffleHouse(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        candidates: Map<com.aember.analyzer.domain.model.House, List<String>>
    ): com.aember.analyzer.domain.model.House? = null

    /** Card of [hand] that a forced discard throws away; null = let the engine pick. */
    fun chooseHandDiscard(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        hand: List<String>
    ): String? = null

    /** Card of [top] (looked at from the deck) that goes to hand, the rest being discarded; null = engine pick. */
    fun chooseTopCard(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        top: List<String>
    ): String? = null

    /** House [player] makes their opponent choose next turn; null = the card's default. */
    fun chooseForcedHouse(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState
    ): com.aember.analyzer.domain.model.House? = null

    /** House [player] stops their opponent from choosing; null = the card's default. */
    fun chooseHouseBan(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState
    ): com.aember.analyzer.domain.model.House? = null

    /** House whose creatures [player]'s Blinding Light stuns; null = the resolver's most-creatures default. */
    fun chooseStunHouse(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState
    ): com.aember.analyzer.domain.model.House? = null

    /** House [namer] names for [owner]'s Keyforgery; null = a random house of the owner's deck. */
    fun chooseKeyforgeryHouse(
        game: com.aember.analyzer.domain.engine.model.GameState,
        namer: com.aember.analyzer.domain.engine.model.PlayerState,
        owner: com.aember.analyzer.domain.engine.model.PlayerState
    ): com.aember.analyzer.domain.model.House? = null

    /** Card of [hand] that Masterplan should tuck away; null = let the engine pick. */
    fun chooseBeneathCard(game: GameState, hand: List<String>): String? = null

    /** Card of [hand] that an archive-from-hand effect hides; null = the resolver's default (key cheat first, else random). */
    fun chooseArchiveCard(game: GameState, player: com.aember.analyzer.domain.engine.model.PlayerState, hand: List<String>): String? = null

    /** House whose discarded creatures [player]'s Arise-style effect returns; null = the resolver's most-creatures default. */
    fun chooseReturnHouse(game: GameState, player: com.aember.analyzer.domain.engine.model.PlayerState,
                          candidates: Map<com.aember.analyzer.domain.model.House, List<String>>): com.aember.analyzer.domain.model.House? = null

    /**
     * Lost in the Woods: which friendly and enemy creatures to shuffle away (at most [friendlyCount] / [enemyCount]);
     * null = the resolver's default (cheapest friendly, strongest enemy).
     */
    fun chooseShuffleTargets(
        game: com.aember.analyzer.domain.engine.model.GameState,
        player: com.aember.analyzer.domain.engine.model.PlayerState,
        friendly: List<com.aember.analyzer.domain.engine.model.InPlayCard>,
        enemy: List<com.aember.analyzer.domain.engine.model.InPlayCard>,
        friendlyCount: Int,
        enemyCount: Int
    ): Pair<List<com.aember.analyzer.domain.engine.model.InPlayCard>, List<com.aember.analyzer.domain.engine.model.InPlayCard>>? = null

    /** Mimicry: the action card in the opponent's discard to copy (one of [options]); null = the resolver's default (the latest). */
    fun chooseCopyTarget(game: com.aember.analyzer.domain.engine.model.GameState,
                         player: com.aember.analyzer.domain.engine.model.PlayerState, options: List<String>): String? = null

    /** Infurnace: which pile (true = the opponent's) and up to 2 cards of it to purge; null = the card's default. */
    fun chooseInfurnacePurge(game: com.aember.analyzer.domain.engine.model.GameState,
                             player: com.aember.analyzer.domain.engine.model.PlayerState): Pair<Boolean, List<String>>? = null

    /** Damage "to a creature": which of [options] takes [amount] damage; null = the default. */
    fun chooseDamageTarget(game: com.aember.analyzer.domain.engine.model.GameState,
                           player: com.aember.analyzer.domain.engine.model.PlayerState,
                           options: List<com.aember.analyzer.domain.engine.model.InPlayCard>,
                           amount: Int): com.aember.analyzer.domain.engine.model.InPlayCard? = null

    /** Which enemy card of [options] to destroy or abduct ([purpose]); null = the card's default. */
    fun chooseEnemyTarget(game: com.aember.analyzer.domain.engine.model.GameState,
                          player: com.aember.analyzer.domain.engine.model.PlayerState,
                          options: List<com.aember.analyzer.domain.engine.model.InPlayCard>,
                          purpose: String): com.aember.analyzer.domain.engine.model.InPlayCard? = null

    /** Glyxl Proliferator: the card of the discard pile [options] to archive; null = the card's default. */
    fun chooseDiscardArchive(game: com.aember.analyzer.domain.engine.model.GameState,
                             player: com.aember.analyzer.domain.engine.model.PlayerState, options: List<String>): String? = null

    /** Glimmer / Gravid Cycle: the card of the discard pile [options] to take back; null = the card's default. */
    fun chooseRecover(game: com.aember.analyzer.domain.engine.model.GameState,
                      player: com.aember.analyzer.domain.engine.model.PlayerState, options: List<String>): String? = null

    /** Nepenthe Seed-style return: the card of the discard pile [options] to take back; null = the resolver's default. */
    fun chooseDiscardReturn(game: com.aember.analyzer.domain.engine.model.GameState,
                            player: com.aember.analyzer.domain.engine.model.PlayerState, options: List<String>): String? = null
}
