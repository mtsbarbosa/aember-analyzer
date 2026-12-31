package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.model.forgeColor
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.EndCause
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Turn-phase logic shared between [GameEngine] and the scenario test harness, so both run
 * the exact same ready/draw/end/forge rules. Internal: production code enters through
 * [GameEngine], tests through the scenario DSL.
 */
internal object TurnPhases {

    /** Per-turn flag reset plus the key (forge) phase; run at the start of every turn. */
    fun startTurn(game: GameState, library: CardLibrary) {
        if (game.noNonShadowsFightUntilTurnOf == game.activePlayerIndex) game.noNonShadowsFightUntilTurnOf = null
        if (game.noReapUntilTurnOf == game.activePlayerIndex) game.noReapUntilTurnOf = null
        if (game.exaltBeforeFightUntilTurnOf == game.activePlayerIndex) game.exaltBeforeFightUntilTurnOf = null
        if (game.keyDiscount != 0 && game.keyDiscountOwner == game.activePlayerIndex) game.keyDiscountOwnerTurnStarted = true
        game.players.forEach { p ->
            p.creatures.forEach {
                it.elusiveUsed = false
                it.immuneToDamageThisTurn = false
                it.armorUsedThisTurn = 0
                it.usedThisTurn = 0
                it.grantedKeywordsThisTurn.clear()
                it.removedKeywordsThisTurn.clear()
                it.bonusDamageThisTurn = 0
                it.armorBonusThisTurn = 0
                it.readiesAfterFightThisTurn = false
                // Restore temporary house changes (e.g. Brain Stem Antenna).
                if (it.house != it.baseHouse && !it.counters.containsKey("controlHouse")) it.house = it.baseHouse
            }
            p.turnTriggerAmber.clear()
            if (p.index != game.activePlayerIndex) p.creaturesPlayedPreviousTurn = p.creaturesPlayedThisTurn
            p.creaturesPlayedThisTurn = 0
            p.drawOnCardPlayHouses = emptyList()
            p.forgedKeyThisTurn = false
            p.cardsPlayedThisTurnByHouse.clear()
            p.discardedHousesThisTurn.clear()
            p.reapDrawCreatureIds.clear()
            p.nextPlaysEnterReady = 0
            p.mayPlayNonHouseThisTurn = null
            p.nonHousePlaysLeft = 0
            p.typedNonHousePlays.clear()
            p.enemyCreaturesDestroyedInFightThisTurn = 0
            p.cannotPlayCardsThisTurn = false
            p.creaturesDestroyedThisTurn = 0
            p.creaturesFoughtThisTurn = 0
            p.reapedThisTurn = false
            if (p.index == game.activePlayerIndex) p.stoleAmberThisTurn = false
            p.offHouseAllowance.clear()
            p.fightOnlyHouseThisTurn = null
            p.artifactsUsableThisTurn = false
        }
        game.creatureReapsThisTurn = 0
        if (game.activePlayer().creaturesElusiveUntilNextTurn || game.opponent().creaturesBlanked) {
            game.activePlayer().creaturesElusiveUntilNextTurn = false
            game.opponent().creaturesBlanked = false
            EffectRegistry.recalculate(library, game)
        }
        EventBus.emit(library, game, TurnStarted(game.activePlayerIndex))
        keyPhase(game, library)
    }

    fun keyPhase(game: GameState, library: CardLibrary) {
        val player = game.activePlayer()
        // Lash of Broken Dreams: keys cost more for this whole turn (key cheats included); the
        // bonus is cleared when the main phase ends (endMainPhase), so it cannot leak to later turns.
        val cost = ForgeRules.keyCost(library, game, player) + player.keyCostNextTurnBonus
        if (player.skipsForgeNextTurn) {
            player.skipsForgeNextTurn = false
            game.log("${player.name} cannot forge a key this turn")
            return
        }
        // The Sting: the controller skips their forge step entirely while it is in play.
        if (EffectRegistry.skipsForgeStep(library, game, player)) {
            game.log("${player.name} skips their forge key step (The Sting)")
            return
        }
        // Pocket Universe / Safe Place: amber captured on own cards may fund the forge.
        if (EffectRegistry.forgeForbidden(library, game, player)) {
            game.log("${player.name} cannot forge a key (a card in play forbids it)")
            return
        }
        val spendable = EffectRegistry.keyForgeAmberOnCards(library, game, player)
        val availableOnCards = spendable.sumOf { it.second }
        val effectiveCost = (cost - availableOnCards).coerceAtLeast(0)
        while (canForgeKey(player, effectiveCost)) {
            if (EffectRegistry.forgeIntercepted(library, game, player)) {
                game.log("${player.name}'s forge is cancelled")
                break
            }
            val before = player.amber
            player.amber -= effectiveCost
            player.keys += 1
            game.forgeColor(player)
            player.forgedKeyThisTurn = true
            player.statistics.keysForged++
            // Consume the amber that came off cards first (cheapest card first).
            var remaining = cost - effectiveCost
            for ((card, available) in spendable) {
                if (remaining <= 0) break
                val spent = minOf(remaining, available)
                card.capturedAmber -= spent
                remaining -= spent
                game.log("${player.name} spends $spent amber on ${card.cardId} for the key")
            }
            // The-sting: the amber spent by the opponent's forge goes to the redirector.
            val redirector = EffectRegistry.forgeAmberRedirectTarget(library, game, player)
            if (redirector != null && effectiveCost > 0) {
                game.gainAmber(redirector, effectiveCost, "${player.name}'s forge amber goes to ${redirector.name} (The Sting)")
            }
            game.log("${player.name} forges a key! Keys: ${player.keys} (${player.name}: $before -> ${player.amber})")
            EventBus.emit(library, game, KeyForged(player.index, cost))
            graftOnForge(game, player)
            if (!player.canForgeSecondKey || EffectRegistry.forgeForbidden(library, game, player)) break
            player.canForgeSecondKey = false
        }
        if (!player.forgedKeyThisTurn && player.amber < effectiveCost) {
            game.log("${player.name} does not forge a key (amber: ${player.amber}, key cost: $cost)")
        }
    }

    /**
     * Interdimensional Graft (keyteki `duringOpponentNextTurn` + `onForgeKey`): every key the marked player forges during
     * their next turn, in the key phase or by a card, gives all their remaining amber to the graft's owner.
     */
    fun graftOnForge(game: GameState, forger: PlayerState) {
        val creditorIndex = forger.nextForgeGivesAmberTo ?: return
        if (game.activePlayer() !== forger || forger.amber <= 0) return
        val given = forger.amber
        val creditor = game.player(creditorIndex)
        forger.amber = 0
        game.gainAmber(creditor, given, "${forger.name} gives all $given remaining amber to ${creditor.name} (Interdimensional Graft)")
    }

    private fun canForgeKey(player: PlayerState, cost: Int): Boolean =
        player.amber >= cost && player.keys < 3

    fun readyPhase(game: GameState) {
        val player = game.activePlayer()
        player.cardsInPlay().forEach { it.exhausted = false }
        game.log("${player.name} readies their cards")
    }

    fun drawPhase(game: GameState, library: CardLibrary, player: PlayerState = game.activePlayer()) {
        // Draw-phase modifiers (Mother refills its controller to 1 more card,
        // Succubus refills the opponent to 1 less card).
        val modifier = game.players.flatMap { it.cardsInPlay() }.sumOf { card ->
            val script = library.scriptOf(card)
            if (card.controllerIndex == player.index) script.drawRefillBonusFor(game, card) else -script.drawRefillOpponentPenalty(game, card)
        }
        // keyteki DrawAction.getAmountAndShedChains: the refill happens, and sheds a chain, whenever the hand is
        // below the maximum, even when the chain penalty leaves nothing to draw (a hand of 5 with 1-6 chains).
        val maxHandSize = 6 + modifier
        if (maxHandSize > player.hand.size) {
            val toDraw = maxHandSize - player.hand.size - (player.chains + 5) / 6
            if (toDraw > 0) draw(game, player, toDraw)
            if (player.chains > 0) {
                player.chains -= 1
            }
        }
    }

    fun endPhase(game: GameState, library: CardLibrary, isGameOver: (GameState) -> Boolean = { false }) {
        val player = game.activePlayer()
        // End-of-turn triggers fire before anything is cleared (Shaffles, Rogue Ogre).
        EventBus.emit(library, game, TurnEnded(player.index))
        // No action follows, so what those abilities killed leaves play here (Scowly Caper's neighbor).
        val dying = game.players.flatMap { it.creatures }.filter { it.damage >= it.power || it.power <= 0 }
        if (dying.isNotEmpty()) game.playBridge?.destroyNow(game, dying)
        game.log("board: snapshot " + game.players.joinToString(" ") { p ->
            "P${p.index}=${p.creatures.size}/${p.creatures.sumOf { it.power }}/${p.creatures.count { !it.exhausted }}"
        })
        player.activeHouse = null
        player.noActiveHouse = false
        // Snaglet's lasts into the opponent's turn
        game.turnScopedReactions.removeAll { it.activeThroughTurn <= game.turn }
        game.noReapThisTurn = false
        // Turn-scoped may-use/fight allowances (Sigil of Brotherhood, Combat Pheromones,
        // Follow the Leader, Brothers in Battle, Horseman of War, Dimension Door, Blypyp).
        player.mayUseHouseThisTurn = null
        player.mayUseCardIdsThisTurn.clear()
        player.allMayFightThisTurn = false
        player.mayFightHouseThisTurn = null
        player.allCreaturesFightOnlyThisTurn = false
        player.reapAmberStolenFromOpponent = false
        player.fightReapShared = false
        game.players.flatMap { it.creatures }.filter { it.gainedText.isNotEmpty() }.forEach { creature ->
            creature.gainedText.clear()
            creature.traits = creature.traitsBeforeGainedText ?: creature.traits
            creature.traitsBeforeGainedText = null
            creature.grantedKeywordsThisTurn.clear()
        }
        player.nextCreatureOfHouseEntersReady = null
        // Temporary house changes (Brain Stem Antenna) last "for the remainder of the turn".
        game.players.forEach { p -> p.creatures.forEach { if (it.house != it.baseHouse && !it.counters.containsKey("controlHouse")) it.house = it.baseHouse } }
        if (isGameOver(game)) return

        // Remember whether this player forged a key this turn for "previous turn" checks.
        player.forgedKeyLastTurn = player.forgedKeyThisTurn

        // Revert any temporary creature control from effects like Hypnotic Command.
        revertTemporaryControl(game)

        // Switch active player
        game.activePlayerIndex = 1 - game.activePlayerIndex
        game.turn += 1
        if (game.activePlayerIndex == game.firstPlayerIndex) {
            game.round += 1
            game.players.forEach { it.cardNamesPlayedOrUsedThisRound.clear() }
        }
    }

    /**
     * Consumes the per-turn denial flags of the player whose main phase just ended
     * (Fogbank/Foggify fight denial, Skippy Timehog use denial, Scrambler Storm
     * action-play denial). Shared by the engine loop and the scenario harness.
     */
    fun endMainPhase(game: GameState) {
        val player = game.activePlayer()
        game.firstTurnRule = false
        if (game.keyDiscount != 0 && game.keyDiscountOwnerTurnStarted && game.keyDiscountOwner == game.activePlayerIndex) {
            game.keyDiscount = 0
            game.keyDiscountOwnerTurnStarted = false
        }
        // The key-cost modifier cache died with the reset above and any other per-turn change.
        game.players.forEach { it.keyCostModifierCache = null }
        player.cannotFightNextTurn = false
        player.cannotUseCardsNextTurn = false
        player.playsHousesInPlayThisTurn = false
        player.deniedCardTypeNextTurn = null
        player.cannotReapHouseNextTurn = null
        player.cannotReapNextTurn = false
        player.keyCostNextTurnBonus = 0
        player.nextForgeGivesAmberTo = null
    }

    /**
     * The shared end-of-turn sequence (ready, draw refill, turn switch). Returns true when
     * the game has ended, so callers can stop without starting the next turn.
     */
    fun finishTurn(game: GameState, library: CardLibrary): Boolean {
        if (!game.skipReadyAndDraw) {
            readyPhase(game)
            game.activePlayer()
                .creatures.toList()
                .forEach {
                    library
                        .scriptOf(it)
                        .onReadyStepEnd(game, game.activePlayer(), it) }
            drawPhase(game, library)
        }
        game.skipReadyAndDraw = false
        if (checkGameOver(game)) return true
        endPhase(game, library) { checkGameOver(it) }
        return checkGameOver(game)
    }

    private fun revertTemporaryControl(game: GameState) {
        val iterator = game.temporaryControllers.iterator()
        while (iterator.hasNext()) {
            val (instanceId, originalControllerIndex) = iterator.next()
            val currentOwner =
                game.players.find { p -> p.creatures.any { it.instanceId == instanceId } }
            val creature = currentOwner?.creatures?.find { it.instanceId == instanceId }
            if (creature != null) {
                if (currentOwner.index != originalControllerIndex) {
                    currentOwner.creatures.remove(creature)
                    creature.controllerIndex = originalControllerIndex
                    game.player(originalControllerIndex).creatures.add(creature)
                    game.log("${creature.cardId} returns to ${game.player(originalControllerIndex).name}'s control")
                }
            }
            iterator.remove()
        }
    }

    fun draw(game: GameState, player: PlayerState, amount: Int) {
        repeat(amount) {
            if (player.library.isEmpty()) {
                if (player.discard.isEmpty()) return
                player.library.addAll(player.discard)
                player.discard.clear()
                player.library.shuffle(game.rng)
            }
            if (player.library.isNotEmpty()) {
                player.hand.add(player.library.removeFirst())
            }
        }
    }

    fun checkGameOver(game: GameState): Boolean {
        game.players.forEach { player ->
            if (player.hasWon()) {
                game.winnerIndex = player.index
                game.endCause = EndCause.KEYS
                game.done = true
                game.log("${player.name} wins by forging 3 keys!")
                return true
            }
        }
        return false
    }
}
