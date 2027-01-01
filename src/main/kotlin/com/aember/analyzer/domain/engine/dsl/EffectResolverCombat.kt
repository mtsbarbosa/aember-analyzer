package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.engine.model.invulnerable
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.randomWith
import com.aember.analyzer.domain.model.House
import kotlin.math.min

/** Combat: damage, destruction, fights, heal/stun/ready/exhaust, power counters. */
internal fun EffectResolver.registerCombatEffects() {
    register<DealDamage> { game, _, sourceCard, effect -> dealDamage(game, sourceCard, effect) }
    register<Destroy> { game, player, sourceCard, effect -> destroy(game, player, sourceCard, effect) }
    register<DestroyMostPowerful> { game, player, _, effect -> destroyMostPowerful(game, player, effect.amount) }
    register<DestroyLeastPowerful> { game, player, _, effect -> destroyLeastPowerful(game, player, effect.amount) }
    register<DestroyWeakCreatures> { game, player, _, effect -> destroyWeakCreatures(
        game,
        player,
        effect.powerThreshold
    ) }
    register<Fight> { game, _, _, effect -> fight(game, effect) }
    register<ReadyAndFight> { game, player, sourceCard, effect -> readyAndFight(game, player, sourceCard, effect) }
    register<ReadyAndUse> { game, player, sourceCard, effect -> readyAndUse(game, player, sourceCard, effect) }
    register<UseCreature> { game, player, sourceCard, effect -> useCreature(game, player, sourceCard, effect) }
    register<Stun> { game, _, sourceCard, effect -> stun(game, sourceCard, effect) }
    register<StunAndExhaust> { game, _, sourceCard, effect ->
        targetChooser.chooseCreature(game, effect.target, sourceCard).firstOrNull()?.let {
            it.stun = true
            it.exhausted = true
            game.log("${it.cardId} is stunned and exhausted")
        }
    }
    register<Unstun> { game, _, sourceCard, effect -> unstun(game, sourceCard, effect) }
    register<Heal> { game, _, sourceCard, effect -> heal(game, sourceCard, effect) }
    register<HealEach> { game, player, _, effect -> healEach(game, player, effect) }
    register<Ready> { game, _, sourceCard, effect -> ready(game, sourceCard, effect) }
    register<Exhaust> { game, _, sourceCard, effect -> exhaust(game, sourceCard, effect) }
    register<AddPowerCounters> { game, _, sourceCard, effect ->
        addPowerCounters(game, sourceCard, effect.target, effect.amount)
    }
    register<AddPowerCountersDynamic> { game, player, sourceCard, effect ->
        addPowerCounters(game, sourceCard, effect.target, effect.amount(game, player))
    }
    register<GrantDamageImmunity> { game, _, sourceCard, effect ->
        val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
        targets.forEach { it.immuneToDamageThisTurn = true }
        game.log("${targets.size} creature(s) cannot be dealt damage for the remainder of the turn")
    }
    register<SacrificeSelf> { game, _, sourceCard, _ ->
        sacrificeCreature(game, sourceCard)
    }
    register<Sacrifice> { game, _, sourceCard, effect ->
        val targets = targetChooser.chooseCreature(game, effect.target.allScope(), sourceCard)
        // Sacrificing is a cost: when the selector is friendly-only, give up the cheapest creature.
        val target = (if (effect.target is FriendlyCreature) targets.cheapestFirst() else targets).firstOrNull()
            ?: return@register
        game.lastSacrificeSucceeded = sacrificeCreature(game, target)
    }
    register<DealDamageIgnoringArmor> { game, _, sourceCard, effect ->
        targetChooser.chooseCreature(game, effect.target, sourceCard).forEach { target ->
            applyDamage(game, target, effect.amount, ignoreArmor = true)
            game.log("${sourceCard.cardId} deals ${effect.amount} damage to ${target.cardId} (armor ignored)")
        }
    }
    register<DealDamagePerHouseInPlay> { game, _, sourceCard, effect ->
        val amount = game.players.flatMap { it.creatures }.count { it.house == effect.house } * effect.amountPer
        if (amount <= 0) return@register
        targetChooser.chooseCreature(game, effect.target, sourceCard).forEach { target ->
            applyDamage(game, target, amount)
            game.log("${sourceCard.cardId} deals $amount damage to ${target.cardId}")
        }
    }
    register<DealDamageFlankCascade> { game, _, sourceCard, _ ->
        val greedy = targetChooser.chooseCreature(game, FlankCreature, sourceCard).firstOrNull() ?: return@register
        val flanks = game.players.flatMap { side -> listOfNotNull(side.creatures.firstOrNull(), side.creatures.lastOrNull()).distinct() }
        val flank = game.creaturePicker?.invoke(sourceCard.cardId, "positron-bolt", flanks) ?: greedy
        val battleline = game.player(flank.controllerIndex).creatures
        val idx = battleline.indexOf(flank)
        applyDamage(game, flank, 3)
        game.log("${sourceCard.cardId} deals 3 damage to ${flank.cardId}")
        val neighbor = when {
            idx > 0 && idx < battleline.size - 1 -> null // not a flank (safety)
            idx == 0 -> battleline.getOrNull(1)
            else -> battleline.getOrNull(idx - 1)
        }
        if (neighbor != null) {
            applyDamage(game, neighbor, 2)
            game.log("${sourceCard.cardId} deals 2 damage to ${neighbor.cardId}")
            val nextIdx = if (idx == 0) 2 else idx - 2
            battleline.getOrNull(nextIdx)?.let { secondNeighbor ->
                applyDamage(game, secondNeighbor, 1)
                game.log("${sourceCard.cardId} deals 1 damage to ${secondNeighbor.cardId}")
            }
        }
    }
    register<HealThenDamageOther> { game, _, sourceCard, effect ->
        val (healTarget, damageTarget) = chooseHealAndDamage(game, sourceCard, effect.upTo) ?: return@register
        val healed = min(effect.upTo, healTarget.damage)
        healTarget.damage -= healed
        game.lastHealAmount = healed
        game.lastHealedTargetId = healTarget.instanceId
        game.log("${sourceCard.cardId} heals $healed damage from ${healTarget.cardId}")
        if (damageTarget == null) return@register
        applyDamage(game, damageTarget, healed)
        game.log("${sourceCard.cardId} deals $healed damage to ${damageTarget.cardId}")
    }
    register<DealDamageToFightsNeighbors> { game, _, sourceCard, effect ->
        val fightTarget = fightTargetOf(game) ?: return@register
        val controller = game.player(fightTarget.controllerIndex)
        val idx = controller.creatures.indexOf(fightTarget)
        if (idx == -1) return@register
        listOfNotNull(controller.creatures.getOrNull(idx - 1), controller.creatures.getOrNull(idx + 1))
            .forEach { neighbor ->
                applyDamage(game, neighbor, effect.amount)
                game.log("${sourceCard.cardId} deals ${effect.amount} damage to ${neighbor.cardId} (${fightTarget.cardId}'s neighbor)")
            }
    }
    register<StunFightTargetAndNeighbors> { game, _, _, _ ->
        val fightTarget = fightTargetOf(game) ?: return@register
        val controller = game.player(fightTarget.controllerIndex)
        val idx = controller.creatures.indexOf(fightTarget)
        val targets = if (idx == -1) {
            listOf(fightTarget)
        } else {
            listOfNotNull(controller.creatures.getOrNull(idx - 1), fightTarget, controller.creatures.getOrNull(idx + 1))
        }
        targets.forEach { it.stun = true }
        game.log("${targets.joinToString(", ") { it.cardId }} is stunned")
    }
    register<DealDividedDamage> { game, _, sourceCard, effect ->
        val friendlyCount = game.player(sourceCard.controllerIndex).creatures.size
        var amount = friendlyCount * effect.amountPerFriendlyCreature
        if (amount <= 0) return@register
        game.log("${sourceCard.cardId} divides $amount damage among creatures")
        for (target in targetChooser.chooseCreature(game, effect.target.allScope(), sourceCard)) {
            if (amount <= 0) break
            if (target.damage >= target.power) continue
            applyDamage(game, target, 1)
            amount--
        }
        // Leftover damage piles onto the first living target.
        if (amount > 0) {
            targetChooser.chooseCreature(game, effect.target.allScope(), sourceCard).firstOrNull()?.let {
                applyDamage(game, it, amount)
            }
        }
    }
    register<StripEnemyArmorAndDamagePerLost> { game, player, _, _ ->
        game.opponent(player).creatures.forEach { enemy ->
            val armor = enemy.armorLeft
            if (armor <= 0) return@forEach
            enemy.armorUsedThisTurn += armor
            applyDamage(game, enemy, armor)
            game.log("${enemy.cardId} loses $armor armor and takes $armor damage")
        }
    }
    register<ReadyMarsOrStunNonMars> { game, player, sourceCard, _ ->        // Greedy: ready an own exhausted Mars creature, else stun an enemy non-Mars
        // creature, else stun an enemy Mars creature.
        val ownMars = player.creatures.filter { it.house == House.MARS && (it.exhausted || it.stun) }.maxByOrNull { it.power }
        if (ownMars != null && !ownMars.stun) {
            ownMars.exhausted = false
            game.log("${ownMars.cardId} readies")
            return@register
        }
        val enemy = game.opponent(player).creatures
        val stunTarget = enemy.firstOrNull { it.house != House.MARS } ?: enemy.firstOrNull()
        if (stunTarget != null) {
            stunTarget.stun = true
            game.log("${stunTarget.cardId} is stunned")
        } else if (ownMars != null) {
            ownMars.exhausted = false
            game.log("${ownMars.cardId} readies")
        } else {
            game.log("${sourceCard.cardId} has no valid target")
        }
    }
    register<DealDamageToEventCreature> { game, _, sourceCard, effect ->
        val creature = when (val event = game.currentEvent) {
            is CreatureEnteredPlay -> findCreatureInPlay(game, event.instanceId)
            else -> null
        }
        if (creature != null) {
            applyDamage(game, creature, effect.amount)
            game.log("${sourceCard.cardId} deals ${effect.amount} damage to ${creature.cardId} as it enters play")
        }
    }
    register<ChangeFightDamageTarget> { game, _, sourceCard, _ ->
        val fightTargetId = game.currentFightTargetId
        // Greedy: redirect onto an enemy creature (never our own board) other than the fight target.
        val target = game.players[1 - sourceCard.controllerIndex].creatures
            .filter { it.instanceId != fightTargetId }
            .maxByOrNull { it.power } ?: return@register
        game.fightDamageRedirectId = target.instanceId
        game.log("${sourceCard.cardId} will deal its fight damage to ${target.cardId} instead")
    }
    register<EvasionSigilDiscardAndCancel> { game, _, _, _ ->
        val event = game.currentEvent
        if (event !is FightDeclared) return@register
        val attackerController = game.player(event.attackerController)
        val top = attackerController.library.removeFirstOrNull()
        if (top == null) {
            game.log("${attackerController.name} has no card to discard from their deck")
            return@register
        }
        attackerController.discard.add(top)
        game.log("Evasion Sigil discards the top card of ${attackerController.name}'s deck: ${cardName(top)}")
        val topData = library?.cardData(top, attackerController.deck)
        val activeHouse = game.activePlayer().activeHouse
        if (topData != null && activeHouse != null && topData.house == activeHouse) {
            game.cancelCurrentFight = true
            game.log("The discarded card matches the active house; the fighting creature is exhausted with no effect")
        }
    }
    register<LoseElusiveThisTurn> { game, _, _, _ ->
        game.players.forEach { p ->
            p.creatures.forEach { creature ->
                if (creature.keywords.containsKey("elusive")) {
                    creature.removedKeywordsThisTurn.add("elusive")
                    creature.keywords -= "elusive"
                }
            }
        }
        game.log("Each creature loses elusive for the remainder of the turn")
    }
    register<GrantSkirmishAndFight> { game, player, _, effect ->
        // Those that can act first: an exhausted creature does not fight.
        val granted = player.creatures.sortedWith(compareBy<InPlayCard> { it.exhausted && !it.stun }.thenByDescending { it.power })
            .take(effect.count)
        granted.forEach { creature ->
            creature.grantedKeywordsThisTurn["skirmish"] = 1
            creature.keywords += ("skirmish" to 1)
        }
        if (granted.isNotEmpty()) {
            game.log("${granted.joinToString(", ") { it.cardId }} gain skirmish for the remainder of the turn")
        }
        val bridge = (game.playBridge ?: playBridge)
        granted.forEach { creature ->
            val enemies = if (bridge != null) bridge.fightTargets(game, player, creature.instanceId) else game.opponent(player).creatures
            val enemy = enemies.maxByOrNull { it.power } ?: return@forEach
            if (bridge != null) {
                bridge.fightWith(game, player, creature.instanceId, enemy.instanceId)
            } else {
                // Approximated: raw power swap without keywords.
                creature.exhausted = false
                enemy.damage += creature.power
                creature.damage += enemy.power
                game.log("${creature.cardId} fights ${enemy.cardId} (approximated)")
            }
        }
    }
    register<HealSelfFully> { game, _, sourceCard, _ ->
        sourceCard.damage = 0
        game.log("${sourceCard.cardId} is fully healed")
    }
    register<DestroyCreatureNow> { game, _, sourceCard, _ ->
        val target = targetChooser.chooseCreature(game, EnemyCreature(), sourceCard).firstOrNull() ?: return@register
        destroyCreaturesNow(game, listOf(target))
    }
}

internal fun EffectResolver.dealDamage(game: GameState, sourceCard: InPlayCard, effect: DealDamage) {
    val targets = chooseDamaged(game, sourceCard, effect)
    targets.forEach { target ->
        // Splash lands on the neighbors before the primary target so that
        // lastDamagedTargetId / lastDamageDestroyed refer to the primary target
        // (cards evaluating DamageDestroyedTarget right after the effect).
        if (effect.splash > 0) {
            splashToNeighbors(game, target, effect.splash)
        }
        applyDamage(game, target, effect.amount)
        game.log("${sourceCard.cardId} deals ${effect.amount} damage to ${target.cardId}")
    }
}

/**
 * The creatures a damage effect hits. "Deal damage to a creature" is the player's choice (keyteki prompts for it), so
 * the card's controller may pick another one than the default, which is always the biggest enemy.
 */
private fun EffectResolver.chooseDamaged(game: GameState, sourceCard: InPlayCard, effect: DealDamage): List<InPlayCard> {
    if (effect.optional) return chooseOptionallyDamaged(game, sourceCard, effect)
    val default = targetChooser.chooseCreature(game, effect.target, sourceCard)
    val chooser = game.damageTargetChooser ?: return default
    val everyOption = when (val target = effect.target) {
        is AnyCreature -> if (target.scope == Scope.ONE) AnyCreature(Scope.ALL) else return default
        is EnemyCreature -> if (target.scope == Scope.ONE) EnemyCreature(Scope.ALL) else return default
        else -> return default
    }
    if (default.isEmpty()) return default
    val options = targetChooser.chooseCreature(game, everyOption, sourceCard)
    return chooser(game.player(sourceCard.controllerIndex), options, effect.amount, false)?.let(::listOf) ?: default
}

/**
 * "You may deal damage to a creature" (Rock-Hurling Giant): any creature can be picked, or none. Without a pick from
 * the player it is the biggest enemy, and nothing when there is none: the default never turns it on our own.
 */
private fun EffectResolver.chooseOptionallyDamaged(game: GameState, sourceCard: InPlayCard, effect: DealDamage): List<InPlayCard> {
    val default = targetChooser.chooseCreature(game, EnemyCreature(), sourceCard).take(1)
    val chooser = game.damageTargetChooser ?: return default
    val options = targetChooser.chooseCreature(game, AnyCreature(Scope.ALL), sourceCard)
    if (options.isEmpty()) return default
    return chooser(game.player(sourceCard.controllerIndex), options, effect.amount, true)?.let(::listOf) ?: default
}

internal fun EffectResolver.splashToNeighbors(game: GameState, target: InPlayCard, amount: Int) {
    val controller = game.player(target.controllerIndex)
    val idx = controller.creatures.indexOf(target)
    if (idx == -1) return
    listOfNotNull(controller.creatures.getOrNull(idx - 1), controller.creatures.getOrNull(idx + 1)).forEach { neighbor ->
        applyDamage(game, neighbor, amount)
        game.log("$amount splash damage dealt to ${neighbor.cardId}")
    }
}

internal fun EffectResolver.applyDamage(game: GameState, card: InPlayCard, amount: Int, ignoreArmor: Boolean = false) {
    if (amount <= 0) return
    val source = game.damageSource
    if (source != null && library?.scriptOf(source)?.stealsInsteadOfDamage() == true) {
        stealAmber(game, game.player(source.controllerIndex), 1)
        return
    }
    val actualTarget = resolveDamageTarget(game, card)
    if (actualTarget.immuneToDamageThisTurn || actualTarget.invulnerable ||
        game.player(actualTarget.controllerIndex).creaturesCannotBeDamaged ||
        source != null && library?.scriptOf(actualTarget)?.immuneToDamageFrom(source) == true
    ) {
        game.log("${actualTarget.cardId} cannot be dealt damage this turn")
        return
    }
    if (game.wardBlocks(actualTarget, "$amount damage")) return
    val armor = if (ignoreArmor) 0 else actualTarget.armorLeft
    val wasAlive = actualTarget.damage < actualTarget.power
    val total = amount + actualTarget.bonusDamageThisTurn
    actualTarget.damage += (total - armor).coerceAtLeast(0)
    val prevented = minOf(total, armor)
    actualTarget.armorUsedThisTurn += prevented
    if (prevented > 0) library?.scriptOf(actualTarget)?.onArmorPrevented(game, actualTarget, prevented)
    game.lastDamagedTargetId = actualTarget.instanceId
    if (wasAlive && actualTarget.damage >= actualTarget.power) {
        game.lastDamageDestroyed = true
    }
}

internal fun fightTargetOf(game: GameState): InPlayCard? {
    val id = game.currentFightTargetId ?: return null
    return game.players.asSequence().flatMap { it.creatures.asSequence() }.find { it.instanceId == id }
}

internal fun EffectResolver.resolveDamageTarget(game: GameState, card: InPlayCard): InPlayCard {
    if (card.traits.contains("specter")) return card
    val controller = game.player(card.controllerIndex)
    val idx = controller.creatures.indexOf(card)
    if (idx == -1) return card
    val left = controller.creatures.getOrNull(idx - 1)
    val right = controller.creatures.getOrNull(idx + 1)
    val redirector = listOfNotNull(left, right).find { library?.scriptOf(it)?.redirectsNeighborDamage() == true }
    return redirector ?: card
}

internal fun EffectResolver.destroy(game: GameState, sourcePlayer: PlayerState, sourceCard: InPlayCard, effect: Destroy) {
    // Destroying our own creature is a cost (Bouncing Deathquark, Neutron Shark): give up the cheapest.
    val targets = if (effect.target is FriendlyCreature) {
        targetChooser.chooseCreature(game, effect.target.allScope(), sourceCard).cheapestFirst().take(1)
    } else {
        targetChooser.chooseCreature(game, effect.target, sourceCard)
    }
    targets.forEach { target ->
        if (!game.markDestroyed(target)) return@forEach
        game.lastDamagedTargetId = target.instanceId
        game.lastDamageDestroyed = true
        game.log("${sourcePlayer.name} destroys ${target.cardId}")
    }
}

internal fun destroyMostPowerful(game: GameState, sourcePlayer: PlayerState, amount: Int) {
    val all = game.players.flatMap { it.creatures }.sortedByDescending { it.power + it.damage }
    all.take(amount).forEach { if (game.markDestroyed(it)) game.log("${sourcePlayer.name} destroys ${it.cardId} (most powerful)") }
}

internal fun destroyLeastPowerful(game: GameState, sourcePlayer: PlayerState, amount: Int) {
    val all = game.players.flatMap { it.creatures }.sortedBy { it.power + it.damage }
    all.take(amount).forEach { if (game.markDestroyed(it)) game.log("${sourcePlayer.name} destroys ${it.cardId} (least powerful)") }
}

internal fun destroyWeakCreatures(game: GameState, sourcePlayer: PlayerState, powerThreshold: Int) {
    game.players.flatMap { it.creatures }
        .filter { it.power <= powerThreshold }
        .forEach {
            if (game.markDestroyed(it)) game.log("${sourcePlayer.name} destroys ${it.cardId}")
        }
}

internal fun EffectResolver.fight(game: GameState, effect: Fight) {
    val attackers = targetChooser.chooseCreature(game, effect.attacker, dummySource(game.activePlayer()))
    val defenders = targetChooser.chooseCreature(game, effect.defender, dummySource(game.activePlayer()))
    val attacker = attackers.firstOrNull() ?: return
    val defender = defenders.firstOrNull() ?: return
    defender.damage += attacker.power
    attacker.damage += defender.power
    game.log("${attacker.cardId} fights ${defender.cardId}")
}

/**
 * Ready and fight with a friendly creature (Anger, Gauntlet of Command; Relentless Assault: up to 3 different
 * ones). The fight goes through the real fight resolution (taunt, elusive, armor, Fight triggers, events);
 * the greedy pick is the creature with the best fight. Without a play bridge (bare unit harness) the old
 * raw-power approximation is kept.
 */
internal fun EffectResolver.readyAndFight(game: GameState, sourcePlayer: PlayerState, sourceCard: InPlayCard, effect: ReadyAndFight) {
    val bridge = (game.playBridge ?: playBridge) ?: return approximatedReadyAndFight(game, sourcePlayer, sourceCard, effect)
    val upTo = if ((effect.target as? FriendlyCreature)?.scope == Scope.ALL) 3 else 1
    val used = mutableSetOf<String>()
    repeat(upTo) { i ->
        val pool = if (effect.target is FriendlyCreature) sourcePlayer.creatures.toList()
            else targetChooser.chooseCreature(game, effect.target, sourceCard).filter { it.controllerIndex == sourcePlayer.index }
        val best = pool.filter { it.instanceId !in used && it.instanceId != sourceCard.instanceId }
            .mapNotNull { c -> valueIfReadied(game, sourcePlayer, c, bridge, fightOnly = true)?.let { c to it } }
            .maxByOrNull { it.second }
        if (best == null) {
            // Nothing can fight: a single "ready and fight" still readies its target.
            if (i == 0 && upTo == 1) pool.firstOrNull { it.exhausted && it.instanceId != sourceCard.instanceId }
                ?.let { it.exhausted = false; game.log("${it.cardId} readies but has nothing to fight") }
            return
        }
        if (effect.optional && best.second < 0 &&
            game.optionalFightDecliner?.invoke(sourcePlayer, best.second) == true) return
        // Relentless Assault's fights are optional: stop when the best one loses value.
        if (upTo > 1 && best.second < 0) return
        val creature = best.first
        used += creature.instanceId
        creature.exhausted = false
        game.log("${sourceCard.cardId} readies ${creature.cardId} to fight")
        bridge.useByEffect(game, sourcePlayer, creature.instanceId, fightOnly = true)
    }
}

/** Value of the best use a creature would have once readied (restores its exhausted state). */
private fun valueIfReadied(game: GameState, player: PlayerState, creature: InPlayCard, bridge: CardPlayBridge, fightOnly: Boolean): Double? {
    val was = creature.exhausted
    creature.exhausted = false
    return try { bridge.effectUseValue(game, player, creature.instanceId, fightOnly) } finally { creature.exhausted = was }
}

private fun EffectResolver.approximatedReadyAndFight(game: GameState, sourcePlayer: PlayerState, sourceCard: InPlayCard, effect: ReadyAndFight) {
    val attackers = targetChooser.chooseCreature(game, effect.target, sourceCard)
    val attacker = attackers.firstOrNull() ?: return
    attacker.exhausted = false
    val defender = game.opponent(sourcePlayer).creatures.randomWith(game.rng) ?: return
    val attackerDamage = library?.scriptOf(attacker)?.modifyFightDamage(true, attacker.power) ?: attacker.power
    val defenderDamage = library?.scriptOf(defender)?.modifyFightDamage(false, defender.power) ?: defender.power
    defender.damage += attackerDamage
    attacker.damage += defenderDamage
    attacker.exhausted = true
    game.log("${attacker.cardId} readies and fights ${defender.cardId} (approximated)")
}

/** Ready and use a friendly creature (Inspiration): the greedy pick gains the most from being readied and used. */
internal fun EffectResolver.readyAndUse(game: GameState, sourcePlayer: PlayerState, sourceCard: InPlayCard, effect: ReadyAndUse) {
    val bridge = (game.playBridge ?: playBridge)
    if (bridge == null) {
        targetChooser.chooseCreature(game, effect.target, sourceCard).forEach { it.exhausted = false; game.log("${it.cardId} readies") }
        return
    }
    val best = sourcePlayer.creatures.filter { it.instanceId != sourceCard.instanceId }
        .mapNotNull { c -> valueIfReadied(game, sourcePlayer, c, bridge, fightOnly = false)?.let { c to it + (if (c.exhausted) 0.5 else 0.0) } }
        .maxByOrNull { it.second } ?: return
    best.first.exhausted = false
    game.log("${sourceCard.cardId} readies ${best.first.cardId} to use it")
    bridge.useByEffect(game, sourcePlayer, best.first.instanceId, fightOnly = false)
}

/** Use a ready friendly creature regardless of house (Dominator Bauble, Commander Remiel, Ulyq Megamouth). */
internal fun EffectResolver.useCreature(game: GameState, sourcePlayer: PlayerState, sourceCard: InPlayCard, effect: UseCreature) {
    val bridge = (game.playBridge ?: playBridge) ?: return
    val best = sourcePlayer.creatures
        .filter { it.instanceId != sourceCard.instanceId && !it.exhausted && (effect.excludeHouse == null || it.house != effect.excludeHouse) }
        .mapNotNull { c -> bridge.effectUseValue(game, sourcePlayer, c.instanceId, fightOnly = false)?.let { c to it } }
        .maxByOrNull { it.second }
    if (best == null) {
        game.log("${sourceCard.cardId} has no friendly creature to use")
        return
    }
    game.log("${sourceCard.cardId} uses ${best.first.cardId}")
    bridge.useByEffect(game, sourcePlayer, best.first.instanceId, fightOnly = false)
}

internal fun EffectResolver.stun(game: GameState, sourceCard: InPlayCard, effect: Stun) {
    val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
    targets.forEach { it.stun = true; game.log("${it.cardId} is stunned") }
}

internal fun EffectResolver.unstun(game: GameState, sourceCard: InPlayCard, effect: Unstun) {
    val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
    targets.forEach { it.stun = false; game.log("${it.cardId} is unstunned") }
}

internal fun EffectResolver.heal(game: GameState, sourceCard: InPlayCard, effect: Heal) {
    // "Heal a creature" with an open selector: the greedy chooser ranks enemies first, which would
    // heal (and, for Protectrix, shield) an opponent's creature. Healing is only worth doing on our
    // own most damaged creature; with none damaged the heal does nothing.
    val targets = if (effect.target is AnyCreature && effect.target.scope == Scope.ONE) {
        game.player(sourceCard.controllerIndex).creatures
            .filter { it.damage > 0 }
            .maxByOrNull { it.damage }
            ?.let { listOf(it) } ?: emptyList()
    } else {
        targetChooser.chooseCreature(game, effect.target, sourceCard)
    }
    targets.forEach { target ->
        val healed = if (effect.fully) target.damage else min(effect.amount, target.damage)
        target.damage = if (effect.fully) 0 else (target.damage - effect.amount).coerceAtLeast(0)
        game.lastHealAmount += healed
        game.lastHealedTargetId = target.instanceId
        game.log(
            if (effect.fully) "${sourceCard.cardId} fully heals ${target.cardId} ($healed damage)"
            else "${target.cardId} heals ${effect.amount}"
        )
    }
}

internal fun healEach(game: GameState, player: PlayerState, effect: HealEach) {
    var healedCount = 0
    game.players.flatMap { it.creatures }.forEach { target ->
        if (target.damage > 0) {
            val healed = min(effect.amount, target.damage)
            target.damage -= healed
            healedCount++
            game.log("${target.cardId} heals $healed")
        }
    }
    if (effect.gainPerHealed > 0 && healedCount > 0) {
        game.gainAmber(player, healedCount * effect.gainPerHealed, "${player.name} gains amber for $healedCount healed creature(s)")
    }
}

internal fun EffectResolver.ready(game: GameState, sourceCard: InPlayCard, effect: Ready) {
    // Readying is only worth something on an exhausted creature (batch 51, found auditing John Smyth: the greedy
    // single pick was the strongest Mars creature whether it was exhausted, so most readies did nothing).
    val widened = when (val t = effect.target) {
        is FriendlyCreatureWithHouse -> t.copy(scope = Scope.ALL)
        is OtherFriendlyCreatureWithHouse -> t.copy(scope = Scope.ALL)
        is FriendlyCreatureWithTrait -> t.copy(scope = Scope.ALL)
        else -> t.allScope()
    }
    val oneOnly = widened != effect.target
    val pool = targetChooser.chooseCreature(game, widened, sourceCard)
    val exhausted = pool.filter { it.exhausted }
    val targets = when {
        !oneOnly -> exhausted
        else -> exhausted.filter { it.controllerIndex == sourceCard.controllerIndex }
            .sortedWith(compareBy<InPlayCard> { it.stun }.thenByDescending { it.power }).take(1)
    }
    targets.forEach {
        it.exhausted = false
        game.log("${sourceCard.cardId} readies ${it.cardId}")
    }
    if (targets.isEmpty()) game.log("${sourceCard.cardId}: no exhausted creature to ready")
}

internal fun EffectResolver.exhaust(game: GameState, sourceCard: InPlayCard, effect: Exhaust) {
    val targets = targetChooser.chooseCreature(game, effect.target, sourceCard)
    val selected = effect.count?.let { n ->
        // Exhausting is only worth anything on ready creatures; enemies first, our own cheapest last.
        val (mine, theirs) = targets.filter { !it.exhausted }.partition { it.controllerIndex == sourceCard.controllerIndex }
        (theirs + mine.cheapestFirst()).take(n)
    } ?: targets
    selected.forEach { it.exhausted = true; game.log("${it.cardId} is exhausted") }
}

internal fun EffectResolver.addPowerCounters(game: GameState, sourceCard: InPlayCard, targetSelector: CreatureSelector, amount: Int) {
    if (amount <= 0) return
    // Power counters permanently raise the creature's base power; the
    // EffectRegistry then re-applies static auras on top of it.
    val targets = targetChooser.chooseCreature(game, targetSelector, sourceCard)
    targets.forEach { target ->
        target.power += amount
        target.basePower += amount
        target.powerCounters += amount
        game.log("${target.cardId} gets $amount +1 power counter(s) (power: ${target.power})")
    }
}

/**
 * Guardian Demon: heal any damaged creature, then deal that much to another one (mandatory when one exists).
 * Greedy: move our own damage onto an enemy; with none of ours damaged, only move enemy damage when it kills;
 * never heal when the damage would have to hit our own side.
 */
private fun chooseHealAndDamage(
    game: GameState,
    source: InPlayCard,
    upTo: Int
): Pair<InPlayCard, InPlayCard?>? {
    val own = game.player(source.controllerIndex).creatures
    val enemy = game.players[1 - source.controllerIndex].creatures
    fun amount(c: InPlayCard) = min(upTo, c.damage)
    fun kills(c: InPlayCard, dmg: Int) = c.damage + (dmg - c.armorLeft) >= c.power
    fun best(targets: List<InPlayCard>, dmg: Int) =
        targets.maxByOrNull { (if (kills(it, dmg)) 1000 else 0) + it.power }

    val mine = own.filter { it.damage > 0 }.maxByOrNull { amount(it) * 100 + it.power }
    if (mine != null) {
        best(enemy, amount(mine))?.let { return mine to it }
        // No enemy: the damage would have to go to another of ours, so only heal when there is no other creature.
        return if (own.size == 1) mine to null else null
    }
    return enemy.filter { it.damage > 0 }.firstNotNullOfOrNull { healed ->
        enemy.filter { it !== healed && kills(it, amount(healed)) }.maxByOrNull { it.power }
            ?.takeIf { it.power >= healed.power }?.let { healed to it }
    }
}
