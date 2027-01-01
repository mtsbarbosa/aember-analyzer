package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.model.takeCard
import com.aember.analyzer.domain.engine.cards.resolveBonusIcons
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.events.CardDiscarded
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.engine.model.randomWith
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import kotlin.math.roundToInt

/** Card/zone movement: draw, discard, return, archive, purge, deck reshuffles. */
internal fun EffectResolver.registerCardEffects() {
    register<Draw> { game, player, _, effect -> drawCards(
        game,
        targetPlayer(game, player, effect.player),
        effect.amount
    ) }
    register<DiscardRandom> { game, player, _, effect -> discardRandom(
        game,
        targetPlayer(game, player, effect.player),
        effect.amount
    ) }
    register<DiscardTopDeck> { game, sourcePlayer, _, effect ->
        discardTopDeck(game, targetPlayer(game, sourcePlayer, effect.player))
    }
    register<ReturnUpToCreaturesToHand> { game, player, _, effect -> returnUpToCreatures(game, player, effect.max) }
    register<ReturnToHand> { game, _, sourceCard, effect -> returnToHand(game, sourceCard, effect) }
    register<ReturnFromDiscardToHand> { game, player, _, effect -> returnFromDiscardToHand(
        game,
        targetPlayer(game, player, effect.player),
        effect.amount
    ) }
    register<ReturnAllCreaturesOfHouseToHand> { game, _, _, effect -> returnAllCreaturesOfHouseToHand(game, effect) }
    register<ReturnCreaturesOfHouseFromDiscardToHand> { game, sourcePlayer, _, effect ->
        returnCreaturesOfHouseFromDiscardToHand(game, targetPlayer(game, sourcePlayer, effect.player))
    }
    register<Archive> { game, _, sourceCard, effect -> archive(game, sourceCard, effect) }
    register<ArchiveTopDeck> { game, player, _, effect -> archiveTopDeck(game, targetPlayer(game, player, effect.player)) }
    register<ArchiveFromDiscard> { game, player, _, effect -> archiveFromDiscard(game, targetPlayer(game, player, effect.player), effect.amount) }
    register<ArchiveFromHand> { game, player, _, effect -> archiveFromHand(game, targetPlayer(game, player, effect.player), effect.amount) }
    register<ArchiveCreatureFromHand> { game, player, _, effect -> archiveCreatureFromHand(game, targetPlayer(game, player, effect.player), effect.amount) }
    register<Purge> { game, _, sourceCard, effect -> purge(game, sourceCard, effect) }
    register<PurgeFromDiscard> { game, player, _, effect -> purgeFromDiscard(
        game,
        targetPlayer(game, player, effect.player),
        effect.amount
    ) }
    register<ShuffleSelfIntoDeck> { game, _, sourceCard, _ -> shuffleSelfIntoDeck(game, sourceCard) }
    register<PurgeSelf> { game, _, sourceCard, _ ->
        // A copy (Mimicry) purges the card that was physically played, not the card it copies.
        val card = game.copyingCard?.takeIf { it.instanceId == sourceCard.instanceId } ?: sourceCard
        if (!card.relocated) {
            card.relocated = true
            game.players[card.ownerIndex].purged.add(card.key)
            game.log("${cardName(card.cardId)} is purged")
        }
    }
    register<ShuffleHandAndDiscardIntoDeck> { game, player, _, effect -> shuffleHandAndDiscardIntoDeck(
        game,
        targetPlayer(game, player, effect.player)
    ) }
    register<ShuffleCreaturesIntoDeck> { game, _, sourceCard, effect ->
        shuffleCreaturesIntoDeck(game, sourceCard, effect)
    }
    register<PutSelfOnTopOfDeck> { game, _, sourceCard, _ -> putSelfOnTopOfDeck(game, sourceCard) }
    register<PlayTopCard> { game, player, _, effect -> playTopCard(game, targetPlayer(game, player, effect.player)) }
    register<SwapDeckAndDiscard> { game, player, _, effect -> swapDeckAndDiscard(
        game,
        targetPlayer(game, player, effect.player)
    ) }
    register<DestroyArtifact> { game, player, sourceCard, effect ->
        // Greedy: an opponent's artifact first (never the source itself), our own only as a last resort.
        val enemyArtifacts = game.players[1 - sourceCard.controllerIndex].artifacts
        val ownArtifacts = game.players[sourceCard.controllerIndex].artifacts.filter { it.instanceId != sourceCard.instanceId }
        val target = when (effect.target) {
            AnyArtifact -> (enemyArtifacts.sortedByDescending { it.power } + ownArtifacts.sortedByDescending { it.power }).firstOrNull()
            else -> null
        }
        if (target != null) destroyArtifact(game, target)
        else game.log("${player.name} finds no artifact to destroy")
    }
    register<ReturnArtifactToHand> { game, player, sourceCard, effect ->
        var returned = 0
        while (returned < effect.maxCount) {
            // Greedy: the opponent's strongest artifact first, then our own (never the source itself).
            val enemy = game.opponent(player).artifacts.maxByOrNull { it.power }
            val own = player.artifacts.filter { it.instanceId != sourceCard.instanceId }.maxByOrNull { it.power }
            val target = enemy ?: own ?: break
            returnArtifactToHand(game, target)
            returned++
        }
    }
    register<ArchiveFriendlyCreatureOrArtifact> { game, player, _, _ ->
        val candidates = player.creatures + player.artifacts
        if (candidates.isEmpty()) {
            game.log("${player.name} has nothing to archive from play")
            return@register
        }
        val chooser = game.archiveFromPlayChooser
        val target = (if (chooser != null) chooser(player, candidates) else defaultArchiveFromPlay(candidates))
            ?.takeIf { it in candidates }
            ?: return@register game.log("${player.name} chooses not to archive a card from play")
        if (target.type == CardType.ARTIFACT) {
            player.artifacts.remove(target)
            game.player(target.ownerIndex).archives.add(target.key)
            game.log("${target.cardId} is archived")
        } else {
            if (game.wardBlocks(target, "being archived")) return@register
            player.creatures.remove(target)
            game.releaseCapturedAmber(target)
            target.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
            target.upgrades.clear()
            game.player(target.ownerIndex).archives.add(target.key)
            game.log("${target.cardId} is archived")
            if (library != null) {
                EventBus.emit(library, game, CardLeftPlay(target.instanceId, target.cardId, target.ownerIndex, target.controllerIndex))
            }
        }
    }
    register<DiscardEnemyHandCreaturesOfChosenHouse> { game, player, _, _ ->
        val opponent = game.opponent(player)
        // The house is named BEFORE the hand is revealed (batch 51: the resolver used to read the hidden hand). A player
        // only knows the decklist and what is visible (discard pile, board, purged): the house with the most creatures
        // not yet seen is the likeliest to sit in hand, compared with a coarse margin (a glance at the discard pile,
        // not an exact count), ties going to the house with more creatures in the deck.
        val chosen = deepProbeHouse(opponent)
        if (chosen == null) {
            game.log("${player.name} reveals no creatures in ${opponent.name}'s hand")
            return@register
        }
        game.log("${player.name} chooses $chosen and reveals ${opponent.name}'s hand")
        val discarded = opponent.hand.filter { cardId ->
            val data = library?.cardData(cardId, opponent.deck)
            data?.type == CardType.CREATURE && data.house == chosen
        }
        discarded.forEach { cardId -> discardFromHand(library, game, opponent, cardId) }
        game.log("${opponent.name} discards ${discarded.size} $chosen creature(s): ${discarded.joinToString(", ") { cardName(it) }}")
    }
    register<ScanDeckForHouseCreatureToHand> { game, player, _, effect ->
        val discarded = mutableListOf<String>()
        var found: String? = null
        while (player.library.isNotEmpty()) {
            val cardId = player.library.removeFirst()
            val data = library?.cardData(cardId, player.deck)
            if (data?.type == CardType.CREATURE && data.house == effect.house) {
                found = cardId
                break
            }
            discarded.add(cardId)
        }
        if (discarded.isNotEmpty()) {
            player.discard.addAll(discarded)
            game.log("${player.name} discards ${discarded.size} card(s) from the top of their deck")
        }
        if (found != null) {
            player.hand.add(found)
            game.log("${player.name} takes ${cardName(found)} into their hand")
        } else {
            game.log("${player.name} finds no ${effect.house.name.lowercase()} creature in their deck")
        }
    }
    register<ShuffleHouseCreaturesIntoDeck> { game, _, _, effect ->
        game.players.forEach { p ->
            val creatures = p.creatures.filter { it.house == effect.house && it.ownerIndex == p.index }
            if (creatures.isEmpty()) return@forEach
            if (effect.amberPerEach > 0) {
                gainAmber(game, p, creatures.size * effect.amberPerEach)
            }
            creatures.forEach { leavePlay(game, it, LeaveDestination.SHUFFLE_INTO_DECK, "${it.cardId} is shuffled into ${p.name}'s deck") }
            game.log("${p.name} gains ${creatures.size * effect.amberPerEach} amber for ${creatures.size} creature(s) shuffled into their deck")
        }
    }
    register<StackHandCardBeneath> { game, player, sourceCard, _ ->
        val hand = player.hand.filter { CardKey.id(it) != sourceCard.cardId }
        // Prefer one-shot action cards; upgrades are the last resort (they need a
        // creature target when played from beneath).
        // Key cheats need amber when they are finally played (beneath-plays skip playableIf and
        // would just cost 1A), so they are tucked away only when nothing else is available.
        val keyCheats = setOf("key-charge", "chota-hazri", "key-of-darkness", "epic-quest")
        val usable = hand.filter { CardKey.id(it) !in keyCheats }
        val cardId = game.beneathChooser?.invoke(player, hand)?.takeIf { it in hand }
            ?: usable.firstOrNull { library?.cardData(it)?.type == CardType.ACTION }
            ?: usable.firstOrNull { library?.cardData(it)?.type != CardType.UPGRADE }
            ?: usable.firstOrNull()
            ?: hand.firstOrNull()
            ?: return@register
        player.hand.remove(cardId)
        sourceCard.beneathCardIds.add(cardId)
        game.log("${player.name} places ${cardName(cardId)} facedown beneath ${sourceCard.cardId}")
    }
    register<PlayBeneathCardAndSacrifice> { game, player, sourceCard, _ ->        val cardId = sourceCard.beneathCardIds.removeFirstOrNull()
        if (cardId == null) {
            game.log("${sourceCard.cardId} has no card beneath it")
            sacrificeCreature(game, sourceCard)
            return@register
        }
        val bridge = (game.playBridge ?: playBridge)
        val isUpgrade = library?.cardData(cardId)?.type == CardType.UPGRADE
        val host = player.creatures.maxByOrNull { it.power }
        when {
            bridge == null -> {
                game.log("${player.name} plays ${cardName(cardId)} from beneath ${sourceCard.cardId} (approximated)")
                sacrificeCreature(game, sourceCard)
            }
            isUpgrade && host == null -> {
                // An upgrade without a creature to attach to stays beneath.
                sourceCard.beneathCardIds.add(cardId)
                game.log("${player.name} has no creature to attach ${cardName(cardId)} to")
                sacrificeCreature(game, sourceCard)
            }
            else -> {
                player.hand.add(cardId)
                // Upgrades are played attached to the strongest own creature.
                bridge.playCardFromHand(game, player, cardId, if (isUpgrade) host?.instanceId else null)
                sacrificeCreature(game, sourceCard)
            }
        }
    }
    register<ReturnUrchinToHand> { game, player, _, _ ->
        val urchin = player.creatures.find { it.cardId == "urchin" }
        if (urchin != null) {
            leavePlay(game, urchin, LeaveDestination.HAND, "${urchin.cardId} returns to hand (${game.player(urchin.controllerIndex).name})")
            return@register
        }
        val fromDiscard = player.discard.takeCard("urchin")
        if (fromDiscard != null) {
            player.hand.add(fromDiscard)
            game.log("${player.name} returns urchin from their discard pile to hand")
            return@register
        }
        game.log("${player.name} has no urchin in play or discard")
    }
    register<PlayCopyOfOpponentDiscardAction> { game, player, sourceCard, _ ->
        if (game.playCopyDepth >= 5) {
            game.log("${player.name}'s copy chain stops (Mimicry depth limit)")
            return@register
        }
        val opponent = game.opponent(player)
        val actions = opponent.discard.filter { library?.cardData(it)?.type == CardType.ACTION }
        val chosen = game.copyChooser?.invoke(player, actions.distinct())?.takeIf { it in actions } ?: actions.lastOrNull()
        if (chosen == null) {
            game.log("${player.name} finds no action card in ${opponent.name}'s discard")
            return@register
        }
        val options = opponent.discard.filter { library?.cardData(it)?.type == CardType.ACTION }.joinToString(", ")
        game.log("${player.name} plays Mimicry as a copy of ${cardName(chosen)} [actions in discard: $options]")
        val copyCard = InPlayCard(
            instanceId = sourceCard.instanceId,
            cardId = CardKey.id(chosen),
            key = chosen,
            ownerIndex = player.index,
            controllerIndex = player.index,
            zone = Zone.PLAY_AREA,
            house = library?.cardData(chosen, opponent.deck)?.house ?: House.BROBNAR,
            type = CardType.ACTION
        )
        sourceCard.copiedKey = chosen
        val repeats = player.nextPlayIconRepeats
        player.nextPlayIconRepeats = 0
        game.playCopyDepth++
        val previousCopying = game.copyingCard
        if (previousCopying?.instanceId != sourceCard.instanceId) game.copyingCard = sourceCard
        // Only an enhanced copy resolves icons. keyteki resolves a plain copy's printed amber too; the sim never has,
        // and changing that changes earlier-set games (docs/fidelity/mm-mechanics.md).
        if (CardKey.enhancements(chosen).isNotEmpty() && library?.scriptFor(chosen)?.takesCopiedBonusIcons() == false) {
            resolveBonusIcons(game, player, library.bonusIcons(chosen), copyCard, repeats)
        }
        library?.scriptFor(chosen)?.onPlay(game, player, copyCard)
        game.copyingCard = previousCopying
        game.playCopyDepth--
    }
    register<SearchForCreatureToHand> { game, player, _, effect ->
        val found = mutableListOf<String>()
        player.discard.filter { CardKey.id(it) == effect.cardName && library?.cardData(it)?.type == CardType.CREATURE }
            .forEach { found.add(it) }
        player.library.filter { CardKey.id(it) == effect.cardName && library?.cardData(it)?.type == CardType.CREATURE }
            .forEach { found.add(it) }
        val taken = found.take(effect.maxCards)
        if (taken.isEmpty()) {
            game.log("${player.name} finds no ${effect.cardName} in deck or discard")
        } else {
            // Remove exactly the chosen copies (one occurrence each), discard first.
            taken.forEach { id -> if (!player.discard.remove(id)) player.library.remove(id) }
            player.hand.addAll(taken)
            game.log("${player.name} searches and puts ${taken.joinToString(", ") { cardName(it) }} into their hand")
        }
        // The shuffle is unconditional (keyteki sequences it after the search).
        if (effect.shuffleDiscardIntoDeck && player.discard.isNotEmpty()) {
            player.library.addAll(player.discard)
            player.discard.clear()
            player.library.shuffle(game.rng)
            game.log("${player.name} shuffles their discard pile into their deck")
        }
    }
    register<HealOrSearchAncientCreatures> { game, player, sourceCard, effect ->
        val inPlay = game.players.flatMap { it.creatures }.filter { it.cardId == effect.cardName }
        if (inPlay.isNotEmpty()) {
            inPlay.forEach { it.damage = 0 }
            game.log("${sourceCard.cardId} fully heals the ${effect.cardName} in play")
            return@register
        }
        // No [cardName] in play: search deck and discard for each copy.
        val found = (player.discard + player.library).filter { CardKey.id(it) == effect.cardName }
        if (found.isEmpty()) {
            game.log("${player.name} finds no ${effect.cardName} anywhere")
            return@register
        }
        player.discard.removeAll(found)
        player.library.removeAll(found)
        player.hand.addAll(found)
        game.log("${player.name} puts ${found.joinToString(", ") { cardName(it) }} into their hand and shuffles their discard pile into their deck")
        if (player.discard.isNotEmpty()) {
            player.library.addAll(player.discard)
            player.discard.clear()
            player.library.shuffle(game.rng)
        }
    }
    register<ArchiveHouseCreatureFromHand> { game, player, _, effect ->
        val candidates = player.hand.filter { library?.cardData(it)?.type == CardType.CREATURE && library.cardData(it, player.deck)?.house == effect.house }
        val cardId = candidates.firstOrNull()
        if (cardId == null) {
            game.log("${player.name} has no ${effect.house.name.lowercase()} creature to archive from hand")
            return@register
        }
        player.hand.remove(cardId)
        player.archives.add(cardId)
        game.log("${player.name} reveals ${cardName(cardId)} and archives it")
    }
    register<ArchiveSelf> { game, _, sourceCard, _ ->
        leavePlay(game, sourceCard, LeaveDestination.ARCHIVES, "${sourceCard.cardId} is archived")
    }
    register<AbductEnemyCreatures> { game, player, _, effect ->
        val n = effect.count(game, player)
        val left = game.opponent(player).creatures.sortedByDescending { it.power }.toMutableList()
        val chosen = mutableListOf<InPlayCard>()
        while (chosen.size < n && left.isNotEmpty()) {
            val pick = game.enemyTargetChooser?.invoke(player, left, "abduct")?.takeIf { it in left } ?: left.first()
            left.remove(pick)
            chosen.add(pick)
        }
        abduct(game, player, chosen)
    }
    register<PurgeFriendlyHouseCreaturesAndSteal> { game, player, _, effect ->
        val victims = player.creatures.filter { it.house == effect.house }
        victims.forEach { leavePlay(game, it, LeaveDestination.PURGED, "${it.cardId} is purged") }
        if (victims.isNotEmpty()) stealAmber(game, player, victims.size)
    }
    register<AbductEnemyDamagedCreatures> { game, player, _, effect ->
        val damaged = game.opponent(player).creatures.filter { it.damage > 0 }
            .sortedByDescending { it.power }.take(effect.amount)
        if (damaged.isEmpty()) {
            game.log("${player.name} has no damaged enemy creatures to abduct")
            return@register
        }
        abduct(game, player, damaged)
    }
    register<SwapWithOtherFriendlyCreature> { game, player, sourceCard, _ ->
        val others = player.creatures.filter { it.instanceId != sourceCard.instanceId }
        val other = others.maxByOrNull { it.power } ?: run {
            game.log("${sourceCard.cardId} has no other friendly creature to swap with")
            return@register
        }
        val idxSource = player.creatures.indexOf(sourceCard)
        val idxOther = player.creatures.indexOf(other)
        if (idxSource >= 0 && idxOther >= 0) {
            player.creatures[idxSource] = other
            player.creatures[idxOther] = sourceCard
            game.log("${sourceCard.cardId} and ${other.cardId} swap places in the battleline")
        }
    }
    register<SwapHostAndMayUseOther> { game, player, sourceCard, _ ->
        val hostId = sourceCard.hostId ?: return@register
        val host = findCreatureInPlay(game, hostId) ?: return@register
        val others = player.creatures.filter { it.instanceId != hostId }
        val other = others.maxByOrNull { it.power } ?: run {
            game.log("${sourceCard.cardId} has no other friendly creature to swap with")
            return@register
        }
        val idxHost = player.creatures.indexOf(host)
        val idxOther = player.creatures.indexOf(other)
        if (idxHost >= 0 && idxOther >= 0) {
            player.creatures[idxHost] = other
            player.creatures[idxOther] = host
            game.log("${host.cardId} and ${other.cardId} swap places in the battleline")
        }
        player.mayUseCardIdsThisTurn.add(other.instanceId)
        game.log("${player.name} may use ${other.cardId} this turn")
    }
    register<RotateHouseCreatures> { game, player, _, effect ->
        val ready = player.creatures.filter { it.house == effect.house && !it.exhausted && !it.stun }.maxByOrNull { it.power }
        if (ready == null) {
            game.log("${player.name} has no ready ${effect.house.name.lowercase()} creature to return")
            return@register
        }
        leavePlay(game, ready, LeaveDestination.HAND, "${ready.cardId} returns to hand (${game.player(ready.controllerIndex).name})")
        // A different-named creature of that house enters play (real play path) and readies.
        val handMatch = player.hand.filter { cardId ->
            val data = library?.cardData(cardId, player.deck)
            data?.type == CardType.CREATURE && data.house == effect.house && cardId != ready.cardId
        }.maxByOrNull { library?.cardData(it)?.power ?: 0 }
        if (handMatch == null) {
            game.log("${player.name} has no other ${effect.house.name.lowercase()} creature in hand")
            return@register
        }
        val bridge = (game.playBridge ?: playBridge)
        if (bridge != null) {
            bridge.playCardFromHand(game, player, handMatch)
        } else {
            player.hand.remove(handMatch)
            player.discard.add(handMatch)
            game.log("${player.name} plays ${cardName(handMatch)} (approximated)")
        }
        val entered = player.creatures.lastOrNull { it.cardId == handMatch }
        if (entered != null) {
            entered.exhausted = false
            game.log("${entered.cardId} readies")
        }
    }
    register<UseArtifactAndDestroyIt> { game, player, _, _ -> useAndDestroyArtifact(game, player) }
    register<ReturnDiscardCreatureToTopOfDeck> { game, player, _, _ ->
        val cardId = player.discard.lastOrNull { library?.cardData(it)?.type == CardType.CREATURE }
        if (cardId == null) {
            game.log("${player.name} has no creature in their discard pile")
            return@register
        }
        player.discard.remove(cardId)
        player.library.add(0, cardId)
        game.log("${player.name} puts ${cardName(cardId)} on top of their deck")
    }
    register<PlayCreatureFromDiscard> { game, player, _, _ ->
        val cardId = player.discard.lastOrNull { library?.cardData(it)?.type == CardType.CREATURE }
        if (cardId == null) {
            game.log("${player.name} has no creature in their discard pile to play")
            return@register
        }
        player.discard.remove(cardId)
        val bridge = (game.playBridge ?: playBridge)
        if (bridge != null) {
            player.hand.add(cardId)
            bridge.playCardFromHand(game, player, cardId)
        } else {
            player.discard.add(cardId)
            game.log("${player.name} plays ${cardName(cardId)} from their discard pile (approximated)")
        }
    }
    register<PurgeFriendlyHumanAndPlayFromDiscard> { game, player, sourceCard, _ ->
        val target = targetChooser.chooseCreature(game, FriendlyCreatureWithTrait("human"), sourceCard).firstOrNull()
        if (target == null) {
            game.log("${player.name} has no friendly Human creature to purge")
            return@register
        }
        if (game.wardBlocks(target, "being purged")) return@register
        game.player(target.controllerIndex).creatures.remove(target)
        game.releaseCapturedAmber(target)
        target.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
        target.upgrades.clear()
        game.player(target.ownerIndex).purged.add(target.key)
        game.log("${target.cardId} is purged from play")
        // Play a creature from the discard pile (real play path when bridged).
        val cardId = player.discard.lastOrNull { library?.cardData(it)?.type == CardType.CREATURE }
        if (cardId == null) {
            game.log("${player.name} has no creature in their discard pile to play")
            return@register
        }
        player.discard.remove(cardId)
        val bridge = (game.playBridge ?: playBridge)
        if (bridge != null) {
            player.hand.add(cardId)
            bridge.playCardFromHand(game, player, cardId)
        } else {
            player.discard.add(cardId)
            game.log("${player.name} plays ${cardName(cardId)} from their discard pile (approximated)")
        }
    }
    register<ReturnAllArtifactsToTopOfDeck> { game, _, _, _ ->
        game.players.forEach { p ->
            p.artifacts.toList().forEach { artifact ->
                leavePlay(game, artifact, LeaveDestination.TOP_OF_DECK, "${artifact.cardId} goes on top of its owner's deck")
            }
        }
    }
    register<PurgeEnemyHandCardOfHouse> { game, player, _, effect ->
        val opponent = game.opponent(player)
        val cardId = opponent.hand.firstOrNull { library?.cardData(it, opponent.deck)?.house == effect.house }
        if (cardId == null) {
            game.log("${player.name} finds no ${effect.house.name.lowercase()} card in ${opponent.name}'s hand")
            return@register
        }
        opponent.hand.remove(cardId)
        opponent.purged.add(cardId)
        game.log("${player.name} looks at ${opponent.name}'s hand and purges ${cardName(cardId)}")
    }
}

/** The bridge for playing a card through the real play path (ActionExecutor.playCard). */
internal interface CardPlayBridge {
    /** [ownerIndex] is set when [player] plays a card they do not own (Murkens); it goes back to the owner. */
    fun playCardFromHand(game: GameState, player: PlayerState, cardId: String, targetCreatureId: String? = null, ownerIndex: Int? = null)

    /** False when a play restriction, Alpha or the card's own condition stops an effect from playing [cardId]. */
    fun canPlayByEffect(game: GameState, player: PlayerState, cardId: String, playingNow: Int = 0): Boolean = true

    /** Real keyword-aware fight (Scout's granted fights). */
    fun fightWith(game: GameState, player: PlayerState, attackerInstanceId: String, targetInstanceId: String): Boolean = false

    /** The enemy creatures [fightWith] would accept from this attacker (ready or stunned). */
    fun fightTargets(game: GameState, player: PlayerState, attackerInstanceId: String): List<InPlayCard> = emptyList()

    /**
     * Value of the best real use (reap / fight / action ability, or removing stun) of a ready friendly
     * creature when an effect lets it be used regardless of house (keyteki `use()`); null when it cannot be used.
     */
    fun effectUseValue(game: GameState, player: PlayerState, creatureInstanceId: String, fightOnly: Boolean): Double? = null

    /**
     * Destroy [creatures] now, in the middle of an effect: replacements, "Destroyed:" abilities and destroy
     * reactions all apply. They leave together, so each keeps the neighbors it had before the first one left.
     */
    fun destroyNow(game: GameState, creatures: List<InPlayCard>)

    /** Runs the state check in the middle of an effect: terminal conditions and lethal damage resolve before the next step. */
    fun checkState(game: GameState) {}

    /** Puts [cardId] into play (not played: no play effects) at battleline [index] under [player]'s control. */
    fun putCreatureIntoPlay(game: GameState, player: PlayerState, cardId: String, index: Int, ownerIndex: Int? = null): InPlayCard? = null

    /** Reap with a ready friendly creature (Ghosthawk); false when it cannot reap. */
    fun reapWith(game: GameState, player: PlayerState, creatureInstanceId: String): Boolean = false

    /** Perform that best use through the real use path (triggers, keywords, events). */
    fun useByEffect(game: GameState, player: PlayerState, creatureInstanceId: String, fightOnly: Boolean): Boolean = false
}

internal fun EffectResolver.destroyArtifact(game: GameState, artifact: InPlayCard) {
    val controller = game.player(artifact.controllerIndex)
    if (!controller.artifacts.remove(artifact)) return
    val owner = game.player(artifact.ownerIndex)
    owner.discard.add(artifact.key)
    game.log("${artifact.cardId} is destroyed")
    announceLeftPlay(game, artifact)
}

internal fun EffectResolver.returnArtifactToHand(game: GameState, artifact: InPlayCard) {
    val controller = game.player(artifact.controllerIndex)
    if (!controller.artifacts.remove(artifact)) return
    val owner = game.player(artifact.ownerIndex)
    owner.hand.add(artifact.key)
    game.log("${artifact.cardId} returns to hand")
    announceLeftPlay(game, artifact)
}

internal fun drawCards(game: GameState, player: PlayerState, amount: Int) {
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
    game.log("${player.name} draws $amount card(s)")
}

/**
 * Moves a card from [player]'s hand to their discard pile as a discard: it counts for "you discarded a card this
 * turn" and is seen by discard reactions, whatever caused it.
 */
internal fun discardFromHand(library: CardLibrary?, game: GameState, player: PlayerState, cardId: String): Boolean {
    if (!player.hand.remove(cardId)) return false
    player.discard.add(cardId)
    val data = library?.cardData(cardId, player.deck) ?: return true
    player.discardedHousesThisTurn.add(data.house)
    EventBus.emit(library, game, CardDiscarded(player.index, CardKey.id(cardId), data.house))
    return true
}

internal fun EffectResolver.discardRandom(game: GameState, player: PlayerState, amount: Int) {
    game.log("${player.name} discards $amount card(s) at random")
    repeat(amount.coerceAtMost(player.hand.size)) {
        discardFromHand(library, game, player, player.hand[game.rng.nextInt(player.hand.size)])
    }
}

internal fun EffectResolver.discardTopDeck(game: GameState, player: PlayerState) {
    // keyteki: only a draw reshuffles the discard pile; discarding from an empty deck does nothing.
    val cardId = player.library.removeFirstOrNull() ?: return
    player.discard.add(cardId)
    game.log("${player.name} destroys the top card of their deck: ${cardName(cardId)}")
}

internal fun EffectResolver.returnToHand(game: GameState, sourceCard: InPlayCard, effect: ReturnToHand) {
    targetChooser.chooseCreature(game, effect.target, sourceCard).forEach { bounce(game, it) }
}

internal fun EffectResolver.bounce(game: GameState, target: InPlayCard) {
    if (game.wardBlocks(target, "returning to hand")) return
    // Removal is by controller so taken-control creatures are found too.
    val controller = game.player(target.controllerIndex)
    controller.creatures.remove(target)
    game.releaseCapturedAmber(target)
    // Upgrades fall off to the discard (mirrors the destroy path).
    target.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
    target.upgrades.clear()
    val owner = game.player(target.ownerIndex)
    owner.hand.add(target.key)
    game.log("${target.cardId} returns to hand (${game.player(target.controllerIndex).name})")
    val event = CardLeftPlay(target.instanceId, target.cardId, target.ownerIndex, target.controllerIndex)
    if (library != null) {
        EventBus.deliver(library, game, game.player(target.controllerIndex), target, event)
        EventBus.emit(library, game, event)
    }
}

/**
 * Nature's Call: up to [max] creatures. Enemy creatures by threat (power, captured amber, upgrades) come first;
 * our own only when bouncing pays: a damaged one, or a key-cheat creature (Chota Hazri) we can replay for a
 * second forge this turn (human logs: Nature's Call + Chota under Full Moon forged two keys in two turns).
 */
internal fun EffectResolver.returnUpToCreatures(game: GameState, player: PlayerState, max: Int) {
    val opponent = game.opponent(player)
    fun threat(c: InPlayCard) = c.power + c.capturedAmber * 2 + c.upgrades.size * 2
    val own = player.creatures.filter { c ->
        c.damage * 2 >= c.power && c.damage > 0 ||
            (c.cardId == "chota-hazri" && library != null &&
                player.amber >= com.aember.analyzer.domain.engine.ForgeRules.keyCost(library, game, player) + 1)
    }
    val enemies = opponent.creatures.sortedByDescending(::threat)
    val picks = (own + enemies).take(max)
    game.log("${player.name} returns ${picks.size} creature(s) with Nature's Call-style effect")
    picks.forEach { bounce(game, it) }
}

internal fun returnFromDiscardToHand(game: GameState, player: PlayerState, amount: Int) {
    val options = player.discard.joinToString(", ")
    val returned = mutableListOf<String>()
    repeat(amount.coerceAtMost(player.discard.size)) {
        // Prefer the engine pieces of a burst turn over whatever was discarded last (human logs: Nepenthe Seed
        // returned Battle Fleet / a key cheat); otherwise the most recent discard as before.
        val pick = game.discardReturnChooser?.invoke(player, player.discard.distinct())?.takeIf { it in player.discard }
            ?: player.discard.lastOrNull { CardKey.id(it) in DISCARD_PICK_PRIORITY } ?: player.discard.last()
        player.discard.remove(pick)
        player.hand.add(pick)
        returned += pick
    }
    game.log("${player.name} returns $amount card(s) from discard to hand: ${returned.joinToString(", ")} [discard: $options]")
}

internal fun returnAllCreaturesOfHouseToHand(game: GameState, effect: ReturnAllCreaturesOfHouseToHand) {
    game.players.forEach { player ->
        player.creatures.filter { it.house == effect.house }.forEach { creature ->
            if (game.wardBlocks(creature, "returning to hand")) return@forEach
            // Attached upgrades fall off to the owner's discard when the host leaves play.
            creature.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
            player.creatures.remove(creature)
            game.releaseCapturedAmber(creature)
            game.player(creature.ownerIndex).hand.add(creature.key)
            game.log("${creature.cardId} returns to ${game.player(creature.ownerIndex).name}'s hand")
        }
    }
}

internal fun EffectResolver.returnCreaturesOfHouseFromDiscardToHand(game: GameState, player: PlayerState) {
    // The player would choose a house; we approximate by picking the house with the most creatures in discard.
    val creaturesInDiscard = player.discard.mapNotNull { library?.cardData(it, player.deck) }
        .filter { it.type == CardType.CREATURE }
    val chosenHouse = creaturesInDiscard
        .groupingBy { it.house }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    if (chosenHouse == null) {
        game.log("${player.name} returns no creatures from discard (no creatures to choose)")
        return
    }
    val returned = mutableListOf<String>()
    val iterator = player.discard.iterator()
    while (iterator.hasNext()) {
        val cardId = iterator.next()
        val card = library?.cardData(cardId, player.deck)
        if (card?.type == CardType.CREATURE && card.house == chosenHouse) {
            iterator.remove()
            player.hand.add(cardId)
            returned.add(cardId)
        }
    }
    player.chains += 1
    game.log("${player.name} chooses ${chosenHouse.name.lowercase()} and returns ${returned.size} creature(s) from discard to hand, gaining 1 chain")
}

internal fun EffectResolver.archive(game: GameState, sourceCard: InPlayCard, effect: Archive) {
    val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
    targets.forEach { target ->
        if (game.wardBlocks(target, "being archived")) return@forEach
        val owner = game.player(target.ownerIndex)
        game.player(target.controllerIndex).creatures.remove(target)
        game.releaseCapturedAmber(target)
        owner.archives.add(target.key)
        game.log("${target.cardId} is archived")
    }
}

internal fun EffectResolver.archiveTopDeck(game: GameState, player: PlayerState) {
    val cardId = player.library.removeFirstOrNull() ?: return
    player.archives.add(cardId)
    game.log("${player.name} archives ${cardName(cardId)} from the top of their deck")
}

internal fun EffectResolver.archiveFromDiscard(game: GameState, player: PlayerState, amount: Int) {
    val archived = mutableListOf<String>()
    repeat(amount.coerceAtMost(player.discard.size)) {
        val cardId = player.discard.removeLast()
        archived.add(cardId)
        player.archives.add(cardId)
    }
    val names = archived.joinToString(", ") { cardName(it) }
    game.log("${player.name} archives $amount card(s) from discard: $names")
}

internal fun EffectResolver.archiveFromHand(game: GameState, player: PlayerState, amount: Int) {
    val archived = mutableListOf<String>()
    repeat(amount.coerceAtMost(player.hand.size)) {
        // A key cheat is the card worth hiding: it is not fodder and waits safely until the amber is there.
        val cardId = game.archiveCardChooser?.invoke(player, player.hand.toList())?.takeIf { it in player.hand }
            ?: player.hand.firstOrNull { CardKey.id(it) in setOf("key-charge", "chota-hazri", "key-of-darkness") }
            ?: player.hand.randomWith(game.rng) ?: return
        player.hand.remove(cardId)
        archived.add(cardId)
        player.archives.add(cardId)
    }
    val names = archived.joinToString(", ") { cardName(it) }
    game.log("${player.name} archives ${archived.size} card(s) from hand: $names")
}

internal fun EffectResolver.archiveCreatureFromHand(game: GameState, player: PlayerState, amount: Int): Boolean {
    val creaturesInHand = player.hand.filter { library?.cardData(it)?.type == CardType.CREATURE }.toMutableList()
    if (creaturesInHand.isEmpty()) {
        game.log("${player.name} has no creature to archive from hand")
        return false
    }
    val archived = mutableListOf<String>()
    repeat(amount.coerceAtMost(creaturesInHand.size)) {
        val cardId = creaturesInHand.removeFirst()
        player.hand.remove(cardId)
        archived.add(cardId)
        player.archives.add(cardId)
    }
    val names = archived.joinToString(", ") { cardName(it) }
    game.log("${player.name} archives ${archived.size} creature(s) from hand: $names")
    return true
}

internal fun EffectResolver.purge(game: GameState, sourceCard: InPlayCard, effect: Purge) {
    val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
    targets.forEach { target ->
        if (game.wardBlocks(target, "being purged")) return@forEach
        val owner = game.player(target.ownerIndex)
        game.player(target.controllerIndex).creatures.remove(target)
        game.releaseCapturedAmber(target)
        owner.purged.add(target.key)
        game.log("${target.cardId} is purged")
    }
}

internal fun purgeFromDiscard(game: GameState, player: PlayerState, amount: Int) {
    repeat(amount.coerceAtMost(player.discard.size)) {
        val cardId = player.discard.removeLast()
        player.purged.add(cardId)
    }
    game.log("${player.name} purges $amount card(s) from discard")
}

internal fun EffectResolver.shuffleSelfIntoDeck(game: GameState, sourceCard: InPlayCard) {
    if (game.wardBlocks(sourceCard, "leaving play")) return
    // Removal is by controller so taken-control cards are found too.
    val controller = game.player(sourceCard.controllerIndex)
    val removed = controller.creatures.remove(sourceCard) || controller.artifacts.remove(sourceCard)
    if (removed) game.releaseCapturedAmber(sourceCard)
    if (removed) {
        // Upgrades fall off to the discard (mirrors the destroy path).
        sourceCard.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
        sourceCard.upgrades.clear()
        val owner = game.player(sourceCard.ownerIndex)
        owner.library.add(sourceCard.key)
        owner.library.shuffle(game.rng)
        game.log("${sourceCard.cardId} shuffles into ${owner.name}'s deck")
        if (library != null) {
            EventBus.emit(library, game, CardLeftPlay(sourceCard.instanceId, sourceCard.cardId, sourceCard.ownerIndex, sourceCard.controllerIndex))
        }
    }
}

internal fun shuffleHandAndDiscardIntoDeck(game: GameState, player: PlayerState) {
    player.library.addAll(player.hand)
    player.library.addAll(player.discard)
    player.hand.clear()
    player.discard.clear()
    player.library.shuffle(game.rng)
    game.log("${player.name} shuffles hand and discard into deck")
}

internal fun EffectResolver.shuffleCreaturesIntoDeck(
    game: GameState,
    sourceCard: InPlayCard,
    effect: ShuffleCreaturesIntoDeck
) {
    val shuffled = mutableListOf<InPlayCard>()
    val owner = game.player(sourceCard.controllerIndex)
    val friendly = targetChooser.chooseCreature(game, FriendlyCreature(Scope.ALL), sourceCard)
    val enemy = targetChooser.chooseCreature(game, EnemyCreature(Scope.ALL), sourceCard)
    val picked = game.shuffleChooser?.invoke(owner, friendly, enemy, effect.friendlyCount, effect.enemyCount)
    if (picked != null) {
        shuffled += picked.first.filter { it in friendly }.take(effect.friendlyCount)
        shuffled += picked.second.filter { it in enemy }.take(effect.enemyCount)
    } else {
        shuffled += friendly.cheapestFirst().take(effect.friendlyCount)
        shuffled += enemy.take(effect.enemyCount)
    }
    shuffled.forEach { target ->
        leavePlay(game, target, LeaveDestination.SHUFFLE_INTO_DECK, "${target.cardId} shuffles into its owner's deck (${game.player(target.controllerIndex).name})")
    }
}

internal fun EffectResolver.putSelfOnTopOfDeck(game: GameState, sourceCard: InPlayCard) {
    val owner = game.player(sourceCard.ownerIndex)
    leavePlay(game, sourceCard, LeaveDestination.TOP_OF_DECK, "${sourceCard.cardId} is put on top of ${owner.name}'s deck")
}

/**
 * Wild Wormhole: play the top card of the deck through the real play path (its bonus icons, Play effect and
 * card type all apply). An upgrade with no creature to attach to cannot be played and stays on the deck.
 */
internal fun EffectResolver.playTopCard(game: GameState, player: PlayerState) {
    val bridge = (game.playBridge ?: playBridge) ?: return approximatedPlayTopCard(game, player)
    val cardId = player.library.firstOrNull() ?: return
    val isUpgrade = library?.cardData(cardId)?.type == CardType.UPGRADE
    val host = if (isUpgrade) player.creatures.maxByOrNull { it.power } else null
    if (isUpgrade && host == null) {
        game.log("${player.name} cannot play ${cardName(cardId)} from the top of their deck (no creature to attach to)")
        return
    }
    if (!bridge.canPlayByEffect(game, player, cardId, playingNow = 1)) {
        game.log("${player.name} cannot play ${cardName(cardId)} from the top of their deck; it stays there")
        return
    }
    player.library.removeFirst()
    player.hand.add(cardId)
    game.log("${player.name} plays the top card of their deck (${cardName(cardId)})")
    bridge.playCardFromHand(game, player, cardId, host?.instanceId)
}

private fun approximatedPlayTopCard(game: GameState, player: PlayerState) {
    val cardId = player.library.removeFirstOrNull() ?: return
    player.creatures.add(
        InPlayCard(
            instanceId = game.newInstanceId(),
            cardId = CardKey.id(cardId),
            key = cardId,
            ownerIndex = player.index,
            controllerIndex = player.index,
            zone = Zone.PLAY_AREA,
            house = player.activeHouse ?: House.BROBNAR,
            type = CardType.CREATURE,
            exhausted = true,
            power = 3
        )
    )
    game.log("${player.name} plays the top card of their deck ($cardId)")
}

internal fun swapDeckAndDiscard(game: GameState, player: PlayerState) {
    val oldDeck = player.library.toList()
    player.library.clear()
    player.library.addAll(player.discard)
    player.discard.clear()
    player.discard.addAll(oldDeck)
    player.library.shuffle(game.rng)
    game.log("${player.name} swaps deck and discard pile")
}

/** Where a card that leaves play through an effect ends up. */
internal enum class LeaveDestination { DISCARD, SHUFFLE_INTO_DECK, TOP_OF_DECK, HAND, ARCHIVES, PURGED }

/**
 * Shared "creature leaves play" removal for effect-driven removals (sacrifice,
 * shuffle-into-deck, put-self-on-deck). Mirrors the destroy path in
 * [com.aember.analyzer.domain.engine.action.ActionExecutor.destroyCreature]:
 * upgrades fall off to their owner's discard and the Annihilation Ritual
 * purge replacement applies to discards (not to explicit deck destinations).
 */
/** Tells a card that has left play (its own "Leaves Play:" abilities), and everything listening. */
internal fun EffectResolver.announceLeftPlay(game: GameState, card: InPlayCard) {
    val cards = library ?: return
    // A card left play: auras and key-cost modifiers it projected are gone.
    game.players.forEach { it.keyCostModifierCache = null }
    val event = CardLeftPlay(card.instanceId, card.cardId, card.ownerIndex, card.controllerIndex)
    EventBus.deliver(cards, game, game.player(card.controllerIndex), card, event)
    EventBus.emit(cards, game, event)
}

internal fun EffectResolver.leavePlay(game: GameState, card: InPlayCard, destination: LeaveDestination, logLine: String) {
    if (game.wardBlocks(card, "leaving play")) return
    val controller = game.player(card.controllerIndex)
    val wasCreature = card in controller.creatures
    val removed = controller.creatures.remove(card) || controller.artifacts.remove(card)
    if (removed) game.releaseCapturedAmber(card)
    if (!removed) return
    // Upgrades fall off to their owner's discard (mirrors the destroy path).
    card.upgrades.forEach { upgrade ->
        game.player(upgrade.ownerIndex).discard.add(upgrade.key)
        announceLeftPlay(game, upgrade)
    }
    card.upgrades.clear()
    val owner = game.player(card.ownerIndex)
    val alreadyRelocated = card.relocated
    if (destination != LeaveDestination.DISCARD) card.relocated = true
    when (destination) {
        LeaveDestination.SHUFFLE_INTO_DECK -> {
            // the two halves of a gigantic creature are shuffled in as two cards
            owner.library.addAll(CardKey.parts(card.key))
            owner.library.shuffle(game.rng)
            game.log(logLine)
        }
        LeaveDestination.TOP_OF_DECK -> {
            owner.library.add(0, card.key)
            game.log(logLine)
        }
        LeaveDestination.HAND -> {
            owner.hand.add(card.key)
            game.log(logLine)
        }
        LeaveDestination.ARCHIVES -> {
            // Card-id archives are only read (never extracted) by the current engine;
            // Mass Abduction's "leaves the archives -> owner's hand" rule is handled
            // in the abduct handler's tracking and applies whenever an extraction
            // path is added.
            owner.archives.add(card.key)
            game.log(logLine)
        }
        LeaveDestination.PURGED -> {
            owner.purged.add(card.key)
            game.log(logLine)
        }
        LeaveDestination.DISCARD -> {
            // If a script already moved the card (Bad Penny to hand, Dextre to deck,
            // …), do not also discard it.
            when {
                alreadyRelocated -> game.log(logLine)
                wasCreature && purgeReplacementActive(game) -> {
                    owner.purged.add(card.key)
                    game.log("${card.cardId} is purged instead of discarded")
                }
                else -> {
                    owner.discard.add(card.key)
                    game.log(logLine)
                }
            }
        }
    }
    announceLeftPlay(game, card)
}

internal fun EffectResolver.purgeReplacementActive(game: GameState): Boolean {
    return library != null && game.players.any { p ->
        p.cardsInPlay().any { library.scriptOf(it).purgesDestroyedCreatures() }
    }
}

/**
 * Sacrificing is destroying (keyteki `DestroyAction`). Returns false when the card is still in play afterward
 * (Armageddon Cloak). Artifacts have no destroy abilities, so they just leave play.
 */
internal fun EffectResolver.sacrificeCreature(game: GameState, card: InPlayCard): Boolean {
    if (card !in game.player(card.controllerIndex).creatures) {
        leavePlay(game, card, LeaveDestination.DISCARD, "${card.cardId} is sacrificed")
        return true
    }
    game.log("${card.cardId} is sacrificed")
    destroyCreaturesNow(game, listOf(card))
    return card !in game.player(card.controllerIndex).creatures
}

/** Destroys [creatures] in the middle of an effect, through the same path as lethal damage. */
internal fun EffectResolver.destroyCreaturesNow(game: GameState, creatures: List<InPlayCard>) {
    val bridge = game.playBridge ?: playBridge
    if (bridge == null) {
        creatures.forEach { leavePlay(game, it, LeaveDestination.DISCARD, "${it.cardId} is destroyed") }
        return
    }
    // A "Destroyed:" ability resolves as an effect of its own; keep what the current effect has tracked so far.
    val tracked = EffectTrackers.of(game)
    bridge.destroyNow(game, creatures)
    tracked.restore(game)
}

private data class EffectTrackers(
    val stealAmount: Int,
    val damageDestroyed: Boolean,
    val damagedTargetId: String?,
    val healAmount: Int,
    val healedTargetId: String?,
    val sacrificeSucceeded: Boolean
) {
    fun restore(game: GameState) {
        game.lastStealAmount = stealAmount
        game.lastDamageDestroyed = damageDestroyed
        game.lastDamagedTargetId = damagedTargetId
        game.lastHealAmount = healAmount
        game.lastHealedTargetId = healedTargetId
        game.lastSacrificeSucceeded = sacrificeSucceeded
    }

    companion object {
        fun of(game: GameState) = with(game) {
            EffectTrackers(lastStealAmount, lastDamageDestroyed, lastDamagedTargetId, lastHealAmount, lastHealedTargetId, lastSacrificeSucceeded)
        }
    }
}

/** Moves [creatures] from the board into [player]'s archives; leaving the archives returns them to their owner's hand. */
internal fun EffectResolver.abduct(game: GameState, player: PlayerState, creatures: List<InPlayCard>) {
    if (creatures.isEmpty()) {
        game.log("${player.name} has no enemy creatures to abduct")
        return
    }
    creatures.forEach { creature ->
        if (game.wardBlocks(creature, "being abducted")) return@forEach
        val controller = game.player(creature.controllerIndex)
        controller.creatures.remove(creature)
        game.releaseCapturedAmber(creature)
        creature.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.key) }
        creature.upgrades.clear()
        player.archives.add(creature.key)
        player.abductedCardIds.add(creature.key)
        game.log("${player.name} abducts ${creature.cardId} into their archives")
        if (library != null) {
            EventBus.emit(library, game, CardLeftPlay(creature.instanceId, creature.cardId, creature.ownerIndex, creature.controllerIndex))
        }
    }
}

private val DISCARD_PICK_PRIORITY = setOf("key-charge", "chota-hazri", "key-abduction", "battle-fleet", "full-moon", "library-access")

/**
 * Deep Probe's house guess from public information: unseen creatures per house (decklist minus discard pile, board and
 * purged cards), bucketed in steps of two so that near-equal houses count as equal; the bigger deck share breaks ties.
 */
internal fun EffectResolver.deepProbeHouse(opponent: PlayerState): House? {
    val lib = library ?: return null
    val total = mutableMapOf<House, Int>()
    opponent.deck.cards.forEach { dc ->
        val data = lib.cardData(dc.cardId) ?: return@forEach
        if (data.type == CardType.CREATURE) total.merge(dc.effectiveHouse, dc.count, Int::plus)
    }
    if (total.isEmpty()) return null
    val seen = mutableMapOf<House, Int>()
    (opponent.discard + opponent.purged).forEach { id ->
        val data = lib.cardData(id, opponent.deck)
        if (data?.type == CardType.CREATURE) seen.merge(data.house, 1, Int::plus)
    }
    opponent.creatures.forEach { seen.merge(it.house, 1, Int::plus) }
    return total.keys.maxWithOrNull(
        compareBy<House> { (((total[it] ?: 0) - (seen[it] ?: 0)) / 2.0).roundToInt() }
            .thenBy { total[it] ?: 0 }
    )
}

/** Without an AI choice: the most damaged creature (strongest first), else the biggest, else an artifact. */
fun defaultArchiveFromPlay(candidates: List<InPlayCard>): InPlayCard? {
    val creatures = candidates.filter { it.type != CardType.ARTIFACT }
    return creatures.filter { it.damage > 0 }.maxByOrNull { it.power }
        ?: creatures.maxByOrNull { it.damage + it.power }
        ?: candidates.firstOrNull()
}
