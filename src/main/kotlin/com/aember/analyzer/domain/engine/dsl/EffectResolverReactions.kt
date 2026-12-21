package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Event-bus reactions, repeat loops, and the batch-(c) artifact/conditional specials. */
internal fun EffectResolver.registerReactionEffects() {
    register<ActivateTurnReaction> { game, player, card, effect ->
        // Register the played card's subscription reactions at game level so they
        // keep firing until end of turn even when the card left play (actions).
        library?.scriptOf(card)?.subscriptionReactions(card)?.forEach { reaction ->
            game.turnScopedReactions += TurnScopedReaction(
                ownerIndex = player.index,
                activeThroughTurn = game.turn,
                check = { event -> reaction.matches(game, player, card, event) },
                fire = { g, p ->
                    g.log("${card.cardId} reacts: ${reaction.notes.ifEmpty { effect.tag }}")
                    resolve(g, p, card, reaction.effect)
                }
            )
        }
    }
    register<ReadyHost> { game, _, sourceCard, effect -> readyHost(game, sourceCard, effect) }
    register<CustomEffect> { game, player, sourceCard, effect -> effect.run(this, game, player, sourceCard) }
    register<RepeatCount> { game, player, sourceCard, effect ->
        repeat(effect.count(game, player).coerceAtLeast(0)) { resolveInternal(game, player, sourceCard, effect.effect) }
    }
    register<RepeatWhile> { game, player, sourceCard, effect ->
        var repeats = 0
        while (repeats < effect.maxRepeats && evaluateCondition(game, player, effect.condition)) {
            val before = stateSignature(game)
            resolveInternal(game, player, sourceCard, effect.effect)
            repeats++
            // Progress guard: an iteration that changed nothing (e.g. a steal
            // blocked by The Vaultkeeper) can never flip the condition, so
            // stop instead of burning the remaining repeats.
            if (stateSignature(game) == before) break
        }
    }
    register<RepeatForEach> { _, _, _, _ ->
        // Not used for simple cards yet.
    }
    register<UseOpponentArtifact> { game, player, _, _ -> useOpponentArtifact(game, player) }
    register<DealDamagePerHouseCardInHand> { game, player, _, effect ->
        dealDamagePerHouseCardInHand(game, player, effect)
    }
    register<PurgeCreatureFromDiscard> { game, player, _, _ -> purgeCreatureFromDiscard(game, player) }
    register<ReturnArtifactOrFlankCreatureToHand> { game, player, _, _ ->
        returnArtifactOrFlankCreatureToHand(game, player)
    }
    register<ReturnChosenHouseCreaturesFromDiscard> { game, player, _, effect ->
        returnChosenHouseCreaturesFromDiscard(game, player, effect)
    }
    register<DestroyAllCreaturesAndArtifacts> { game, player, _, _ ->
        // Destroyed at once: the key phase has no state-check fixpoint.
        destroyCreaturesNow(game, game.players.flatMap { it.creatures })
        game.players.forEach { p -> p.artifacts.toList().forEach { destroyArtifact(game, it) } }
        game.log("${player.name} destroys each creature and artifact")
    }
    register<EmpBlastBurst> { game, player, _, _ ->
        game.players.forEach { p ->
            p.creatures.filter { it.house == House.MARS || it.traits.contains("robot") }
                .forEach { it.stun = true }
        }
        game.log("Each Mars creature and each Robot creature is stunned")
        game.players.forEach { p ->
            p.artifacts.toList().forEach { destroyArtifact(game, it) }
        }
        game.log("Each artifact is destroyed")
    }
}

internal fun EffectResolver.readyHost(game: GameState, sourceCard: InPlayCard, effect: ReadyHost) {
    val hostId = sourceCard.hostId ?: return
    val host = findCreatureInPlay(game, hostId) ?: return
    host.exhausted = false
    if (effect.houseUntilEndOfTurn != null && host.house != effect.houseUntilEndOfTurn) {
        host.house = effect.houseUntilEndOfTurn
        game.log("${host.cardId} belongs to house ${effect.houseUntilEndOfTurn} until end of turn")
    }
    game.log("${host.cardId} readies")
}

internal fun EffectResolver.useOpponentArtifact(game: GameState, player: PlayerState) {
    // keyteki `use()` covers Action and Omni abilities alike (human logs: Remote Access fires the
    // opponent's Masterplan, playing the card beneath it). Greedy pick of the most valuable artifact.
    val best = game.opponent(player).artifacts
        .filter { isUsableArtifact(it) }
        .map { it to remoteUseValue(game, player, it) }
        .filter { it.second > 0.0 }
        .maxByOrNull { it.second }
    if (best == null) {
        game.log("${player.name} finds no usable opponent artifact")
        return
    }
    useArtifactAsOwn(game, player, best.first)
}

/**
 * keyteki "Play: Use an artifact controlled by any player as if it were yours. Destroy that artifact."
 * Any artifact may be chosen: one that is exhausted or has no ability is only destroyed. Greedy pick of
 * the best use plus what losing the artifact does to each side.
 */
internal fun EffectResolver.useAndDestroyArtifact(game: GameState, player: PlayerState) {
    val artifact = game.players.flatMap { it.artifacts }.maxByOrNull { candidate ->
        val use = if (isUsableArtifact(candidate)) remoteUseValue(game, player, candidate) else 0.0
        val spentByItsUse = use > 0.0 &&
            library?.cardData(candidate.cardId)?.tags?.contains(CardTag.OMNI_SACRIFICE) == true
        val loss = when {
            candidate.controllerIndex != player.index -> 1.0
            spentByItsUse -> 0.0
            else -> -1.0
        }
        use + loss
    }
    if (artifact == null) {
        game.log("${player.name} finds no artifact")
        return
    }
    if (isUsableArtifact(artifact)) useArtifactAsOwn(game, player, artifact)
    destroyArtifact(game, artifact)
}

private fun EffectResolver.isUsableArtifact(artifact: InPlayCard): Boolean =
    !artifact.exhausted && library?.scriptOf(artifact)?.actionAbilities()?.isNotEmpty() == true

/**
 * Resolves [artifact]'s ability for [user]. It is under their control meanwhile, so "friendly", "enemy"
 * and "your opponent" in its text are theirs; it goes back afterwards unless the ability removed it.
 */
private fun EffectResolver.useArtifactAsOwn(game: GameState, user: PlayerState, artifact: InPlayCard) {
    val controller = game.player(artifact.controllerIndex)
    val script = library!!.scriptOf(artifact)
    val ability = script.actionAbilities().firstOrNull { it != "Omni" } ?: "Omni"
    val position = controller.artifacts.indexOf(artifact)
    artifact.exhausted = true
    game.log("${user.name} uses ${controller.name}'s ${artifact.cardId} as if it were theirs")
    controller.artifacts.remove(artifact)
    user.artifacts.add(artifact)
    artifact.controllerIndex = user.index
    script.resolveActionAbility(ability, game, user, artifact)
    if (user.artifacts.remove(artifact)) {
        artifact.controllerIndex = controller.index
        controller.artifacts.add(position.coerceAtMost(controller.artifacts.size), artifact)
    }
}

/**
 * How much using [artifact] is worth to [user]. One-shot "Omni: Sacrifice" artifacts are worth most:
 * the user gets the effect. Negative where the use would hurt the user.
 */
private fun EffectResolver.remoteUseValue(game: GameState, user: PlayerState, artifact: InPlayCard): Double {
    val opponent = game.opponent(user)
    return when (artifact.cardId) {
        "masterplan" -> if (artifact.beneathCardIds.isNotEmpty()) 3.0 else 1.5
        "the-sting" -> 3.0
        // Destroy each creature: only when it hurts the opponent's board more than ours.
        "key-to-dis" -> when {
            opponent.creatures.size > user.creatures.size -> 2.5
            opponent.creatures.size == user.creatures.size -> -0.1
            else -> -2.5
        }
        // "Your opponent" is now the other player: worth it when they could forge next turn.
        "lash-of-broken-dreams" -> if (opponent.amber >= ForgeRules.keyCost(library!!, game, opponent) - 2) 1.5 else 0.6
        "custom-virus" -> if (user.hand.any { library?.cardData(it)?.type == CardType.CREATURE }) 1.0 else 0.0
        "screaming-cave" -> 0.3
        else -> if (library?.cardData(artifact.cardId)?.tags?.contains(CardTag.OMNI_SACRIFICE) == true) 2.0 else 1.0
    }
}

internal fun EffectResolver.dealDamagePerHouseCardInHand(game: GameState, player: PlayerState, effect: DealDamagePerHouseCardInHand) {
    val count = player.hand.count { library?.cardData(it, player.deck)?.house == effect.house }
    if (count == 0) {
        game.log("${player.name} reveals no ${effect.house} cards from hand")
        return
    }
    game.log("${player.name} reveals $count ${effect.house} card(s) from hand")
    val sourceCard = InPlayCard(
        instanceId = "mothergun-reveal",
        cardId = "mothergun",
        ownerIndex = player.index,
        controllerIndex = player.index,
        zone = Zone.PLAY_AREA,
        house = effect.house,
        type = CardType.ARTIFACT
    )
    dealDamage(game, sourceCard, DealDamage(count, effect.target))
}

internal fun EffectResolver.purgeCreatureFromDiscard(game: GameState, player: PlayerState) {
    game.lastPurgedFromDiscard = 0
    // Either player's discard pile; greedy: purge from the opponent's pile first.
    val piles = listOf(game.opponent(player).discard, player.discard)
    for (pile in piles) {
        val creature = pile.firstOrNull { library?.cardData(it)?.type == CardType.CREATURE }
        if (creature != null) {
            pile.remove(creature)
            player.purged.add(creature)
            game.lastPurgedFromDiscard = 1
            game.log("${player.name} purges ${cardName(creature)} from a discard pile")
            return
        }
    }
    game.log("${player.name} finds no creature in any discard pile")
}

internal fun EffectResolver.returnArtifactOrFlankCreatureToHand(game: GameState, player: PlayerState) {
    val opponent = game.opponent(player)
    val artifact = opponent.artifacts.firstOrNull()
    if (artifact != null) {
        opponent.artifacts.remove(artifact)
        val owner = game.player(artifact.ownerIndex)
        owner.hand.add(artifact.cardId)
        game.log("${artifact.cardId} returns to hand")
        return
    }
    // Opponent's strongest flank creature.
    val target = opponent.creatures.filter { creature ->
        val battleline = opponent.creatures
        battleline.size == 1 || battleline.first().instanceId == creature.instanceId ||
            battleline.last().instanceId == creature.instanceId
    }.maxByOrNull { it.power }
    if (target == null) {
        game.log("${player.name} finds no artifact or flank creature to return")
        return
    }
    if (game.wardBlocks(target, "returning to hand")) return
    val controller = game.player(target.controllerIndex)
    controller.creatures.remove(target)
    game.releaseCapturedAmber(target)
    target.upgrades.forEach { upgrade -> game.player(upgrade.ownerIndex).discard.add(upgrade.cardId) }
    target.upgrades.clear()
    val owner = game.player(target.ownerIndex)
    owner.hand.add(target.cardId)
    game.log("${target.cardId} returns to hand (${game.player(target.controllerIndex).name})")
    if (library != null) {
        val event = com.aember.analyzer.domain.engine.events.CardLeftPlay(target.instanceId, target.cardId, target.ownerIndex, target.controllerIndex)
        com.aember.analyzer.domain.engine.events.EventBus.deliver(library, game, controller, target, event)
        com.aember.analyzer.domain.engine.events.EventBus.emit(library, game, event)
    }
}

internal fun EffectResolver.returnChosenHouseCreaturesFromDiscard(game: GameState, player: PlayerState, effect: ReturnChosenHouseCreaturesFromDiscard) {
    val candidates = com.aember.analyzer.domain.model.House.entries.associateWith { house ->
        player.discard.filter { cardId ->
            val data = library?.cardData(cardId, player.deck)
            data?.type == CardType.CREATURE && data.house == house
        }
    }.filterValues { it.isNotEmpty() }
    val chosen = game.returnHouseChooser?.invoke(player, candidates)?.takeIf { it in candidates }
        ?: candidates.entries.maxByOrNull { it.value.size }?.key
        ?: run {
        // keyteki Arise: the chain is gained whether or not any creature is returned.
        game.log("${player.name} has no creatures in discard; nothing returns")
        if (effect.gainChains > 0) {
            player.chains += effect.gainChains
            game.log("${player.name} gains ${effect.gainChains} chain(s)")
        }
        return
    }
    val returned = player.discard.filter { cardId ->
        val data = library?.cardData(cardId, player.deck)
        data?.type == CardType.CREATURE && data.house == chosen
    }
    player.discard.removeAll(returned)
    player.hand.addAll(returned)
    game.log("${player.name} returns ${returned.size} $chosen creature(s) from discard to hand")
    if (effect.gainChains > 0) {
        player.chains += effect.gainChains
        game.log("${player.name} gains ${effect.gainChains} chain(s)")
    }
}
