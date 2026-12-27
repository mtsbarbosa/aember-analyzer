package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.action.*
import com.aember.analyzer.domain.engine.model.*
import com.aember.analyzer.domain.model.Deck

/**
 * Runs a single KeyForge match between two decks.
 */
class GameEngine(
    private val library: CardLibrary,
    private val aiA: AIPlayer,
    private val aiB: AIPlayer
) {

    fun runMatch(deckA: Deck, deckB: Deck, seed: Long): GameState {
        val random = java.util.Random(seed)
        val idGenerator = SeededIdGenerator(seed)
        val executor = ActionExecutor(library, idGenerator)
        val actionGenerator = ActionGenerator(library)

        val playerA = createPlayer(0, "Player A", deckA)
        val playerB = createPlayer(1, "Player B", deckB)
        val game = GameState(
            players = listOf(playerA, playerB),
            activePlayerIndex = random.nextInt(2),
            firstPlayerIndex = random.nextInt(2)
        )
        wire(game, executor)
        // All in-game randomness derives from the match seed.
        game.rng = random

        setup(game, random)

        playTurns(game, actionGenerator, executor)
        return game
    }

    /**
     * Finishes a match from [game], a state taken at a decision and carrying no per-match hooks: the house choice of a
     * turn ([atHouseChoice]) or a decision of its main phase. `game.rng` is used as it is; [seed] only names new cards
     * and must not be the seed the state comes from.
     */
    fun resume(game: GameState, atHouseChoice: Boolean, seed: Long): GameState {
        val executor = ActionExecutor(library, SeededIdGenerator(seed))
        val actionGenerator = ActionGenerator(library)
        wire(game, executor)
        if (atHouseChoice) {
            housePhase(game, actionGenerator, executor)
            if (!checkGameOver(game)) mainPhase(game, actionGenerator, executor)
        } else {
            playMainPhase(game, actionGenerator, executor)
        }
        if (!checkGameOver(game) && !TurnPhases.finishTurn(game, library)) playTurns(game, actionGenerator, executor)
        else endMatch(game)
        return game
    }

    private fun playTurns(game: GameState, actionGenerator: ActionGenerator, executor: ActionExecutor) {
        while (!game.done && game.round <= game.maxRounds) {
            val player = game.activePlayer()
            game.log("--- Turn ${game.turn} / Round ${game.round} - ${player.name} ---")
            logHand(game, player)

            TurnPhases.startTurn(game, library)
            if (checkGameOver(game)) break

            housePhase(game, actionGenerator, executor)
            if (checkGameOver(game)) break

            mainPhase(game, actionGenerator, executor)
            if (checkGameOver(game)) break

            if (TurnPhases.finishTurn(game, library)) break
        }
        endMatch(game)
    }

    private fun endMatch(game: GameState) {
        if (!game.done) {
            game.endCause = EndCause.TIMEOUT
            resolveTimeoutWinner(game)
        }
    }

    /** The hooks through which a match asks its seats and its executor; none of them is part of the state. */
    private fun wire(game: GameState, executor: ActionExecutor) {
        // Effect-driven plays and uses (Masterplan, Wild Wormhole, Anger, Dominator Bauble, ...) go through
        // this match's executor; kept on the GameState because the card library is shared across matches.
        game.playBridge = executor
        game.beneathChooser = { p, hand -> (if (p.index == 0) aiA else aiB).chooseBeneathCard(game, hand) }
        game.archiveFromPlayChooser = { p, options -> (if (p.index == 0) aiA else aiB).chooseArchiveFromPlay(game, p, options) }
        game.archiveCardChooser = { p, hand -> (if (p.index == 0) aiA else aiB).chooseArchiveCard(game, p, hand) }
        game.returnHouseChooser = { p, cands -> (if (p.index == 0) aiA else aiB).chooseReturnHouse(game, p, cands) }
        game.optionalFightDecliner = { p, value -> (if (p.index == 0) aiA else aiB).declinesOptionalFight(value) }
        game.returnCreatureChooser = { p, options -> (if (p.index == 0) aiA else aiB).chooseCreatureToReturn(game, p, options) }
        game.bounceChooser = { p, options -> (if (p.index == 0) aiA else aiB).chooseBounce(game, p, options) }
        game.flankChooser = { p, cardId -> (if (p.index == 0) aiA else aiB).chooseFlank(p, cardId) }
        game.playFromDiscardChooser = { p, ids -> (if (p.index == 0) aiA else aiB).choosePlayFromDiscard(game, p, ids) }
        game.reshuffleHouseChooser = { p, cands -> (if (p.index == 0) aiA else aiB).chooseReshuffleHouse(game, p, cands) }
        game.handDiscardChooser = { p, hand -> (if (p.index == 0) aiA else aiB).chooseHandDiscard(game, p, hand) }
        game.topCardChooser = { p, top -> (if (p.index == 0) aiA else aiB).chooseTopCard(game, p, top) }
        game.forcedHouseChooser = { p -> (if (p.index == 0) aiA else aiB).chooseForcedHouse(game, p) }
        game.keyforgeryChooser = { namer, owner -> (if (namer.index == 0) aiA else aiB).chooseKeyforgeryHouse(game, namer, owner) }
        game.stunHouseChooser = { p -> (if (p.index == 0) aiA else aiB).chooseStunHouse(game, p) }
        game.houseBanChooser = { p -> (if (p.index == 0) aiA else aiB).chooseHouseBan(game, p) }
        game.shuffleChooser = { p, f, e, fc, ec -> (if (p.index == 0) aiA else aiB).chooseShuffleTargets(game, p, f, e, fc, ec) }
        game.copyChooser = { p, opts -> (if (p.index == 0) aiA else aiB).chooseCopyTarget(game, p, opts) }
        game.infurnaceChooser = { p -> (if (p.index == 0) aiA else aiB).chooseInfurnacePurge(game, p) }
        game.damageTargetChooser = { p, options, amount -> (if (p.index == 0) aiA else aiB).chooseDamageTarget(game, p, options, amount) }
        game.enemyTargetChooser = { p, options, purpose -> (if (p.index == 0) aiA else aiB).chooseEnemyTarget(game, p, options, purpose) }
        game.discardArchiveChooser = { p, opts -> (if (p.index == 0) aiA else aiB).chooseDiscardArchive(game, p, opts) }
        game.recoverChooser = { p, opts -> (if (p.index == 0) aiA else aiB).chooseRecover(game, p, opts) }
        game.discardReturnChooser = { p, opts -> (if (p.index == 0) aiA else aiB).chooseDiscardReturn(game, p, opts) }
        game.amberRedirector = { player, amount ->
            findAmberRedirector(game, player, amount)
        }
    }

    private fun findAmberRedirector(game: GameState, player: PlayerState, amount: Int): InPlayCard? {
        if (amount <= 0) return null
        return game.players
            .filter { it.index != player.index }
            .flatMap { it.creatures }
            .find { it.controllerIndex != player.index && library.scriptOf(it).capturesOpponentAmberGains() }
    }

    private fun createPlayer(index: Int, name: String, deck: Deck): PlayerState {
        return PlayerState(
            index = index,
            name = name,
            deck = deck,
            library = deck.cards.flatMap { card -> List(card.count) { card.cardId } }.toMutableList()
        )
    }

    private fun setup(game: GameState, random: java.util.Random) {
        game.activePlayerIndex = game.firstPlayerIndex
        game.players.forEach { player ->
            player.library.shuffle(random)
            val handSize = if (player.index == game.firstPlayerIndex) 7 else 6
            TurnPhases.draw(game, player, handSize)
        }
        // Mulligan (keyteki MulliganPrompt): once per player, first player first; the hand is
        // shuffled back into the deck and one card fewer is drawn.
        listOf(game.firstPlayerIndex, 1 - game.firstPlayerIndex).forEach { index ->
            val player = game.player(index)
            val ai = if (index == 0) aiA else aiB
            if (ai.chooseMulligan(game, player)) {
                val size = player.hand.size
                player.library.addAll(player.hand)
                player.hand.clear()
                player.library.shuffle(random)
                TurnPhases.draw(game, player, size - 1)
                game.log("${player.name} mulligans their starting hand ($size -> ${size - 1} cards)")
            }
        }
        game.firstTurnRule = true
        game.log("Setup complete. First player: ${game.activePlayer().name}")
    }

    private fun logHand(game: GameState, player: PlayerState) {
        val handNames = player.hand.map { cardId ->
            library.cardData(cardId)?.name ?: cardId
        }
        game.log("${player.name}'s hand: ${handNames.joinToString(", ")}")
    }

    private fun housePhase(
        game: GameState,
        actionGenerator: ActionGenerator,
        executor: ActionExecutor
    ) {
        val player = game.activePlayer()
        val ai = if (player.index == 0) aiA else aiB
        val choices = actionGenerator.generate(game)
        if (choices.isEmpty()) {
            executor.playWithoutActiveHouse(game)
        } else {
            val choice = ai.choose(game, choices)
            require(choice is ChooseHouseAction) { "House phase must choose a house" }
            executor.execute(game, choice)
        }

        // Archives pickup is a free action in the house phase.
        if (player.archives.isNotEmpty()) {
            if (ai.chooseArchivePickup(game)) takeArchives(game, player)
            else game.log("${player.name} leaves ${player.archives.size} card(s) in archives")
        }
    }

    /** Takes every archived card; abducted enemy creatures go to their owner's hand instead. */
    private fun takeArchives(game: GameState, player: PlayerState) {
        val owner = game.opponent(player)
        var taken = 0
        player.archives.toList().forEach { id ->
            if (player.abductedCardIds.remove(id)) {
                owner.hand.add(id)
                game.log("$id returns to ${owner.name}'s hand from ${player.name}'s archives")
            } else {
                player.hand.add(id)
                taken++
            }
        }
        player.archives.clear()
        player.abductedCardIds.clear()
        if (taken > 0) game.log("${player.name} takes $taken archived card(s) into hand")
    }

    private fun mainPhase(
        game: GameState,
        actionGenerator: ActionGenerator,
        executor: ActionExecutor
    ) {
        game.actionsThisPhase = 0
        game.endPhaseRightNow = false
        playMainPhase(game, actionGenerator, executor)
    }

    private fun playMainPhase(
        game: GameState,
        actionGenerator: ActionGenerator,
        executor: ActionExecutor
    ) {
        var ended = false
        var safety = 0
        while (!ended && safety < 200) {
            safety++
            val player = game.activePlayer()
            val ai = if (player.index == 0) aiA else aiB
            val choices = actionGenerator.generate(game)
            if (choices.isEmpty()) break
            val choice = ai.choose(game, choices)
            executor.execute(game, choice)
            if (choice is EndTurnAction || game.endPhaseRightNow || checkGameOver(game)) {
                ended = true
            }
        }
        TurnPhases.endMainPhase(game)
    }

    private fun checkGameOver(game: GameState): Boolean = TurnPhases.checkGameOver(game)

    private fun resolveTimeoutWinner(game: GameState) {
        val p0 = game.players[0]
        val p1 = game.players[1]
        game.winnerIndex = when {
            p0.keys > p1.keys -> 0
            p1.keys > p0.keys -> 1
            p0.amber > p1.amber -> 0
            p1.amber > p0.amber -> 1
            p0.chains < p1.chains -> 0
            p1.chains < p0.chains -> 1
            p0.creatures.size > p1.creatures.size -> 0
            p1.creatures.size > p0.creatures.size -> 1
            else -> game.firstPlayerIndex
        }
        game.done = true
        game.log("Timeout: winner resolved by tiebreaker")
    }
}
