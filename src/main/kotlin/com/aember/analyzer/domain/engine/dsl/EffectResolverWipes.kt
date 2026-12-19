package com.aember.analyzer.domain.engine.dsl

import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.hasKeyword

/** Board-wide effects: filtered destroys and "each other creature" damage. */
internal fun EffectResolver.registerWipeEffects() {
    register<DestroyEach> { game, player, _, effect -> destroyEach(game, player, effect) }
    register<DestroyAllButStrongestEachSide> { game, player, _, _ ->
        game.players.forEach { side ->
            val keep = side.creatures.maxByOrNull { it.power } ?: return@forEach
            side.creatures.filter { it !== keep }.forEach { markDestroyed(game, player, it) }
        }
    }
    register<DestroyEqualPowerBest> { game, player, _, _ ->
        val me = player.index
        val powers = game.players.flatMap { it.creatures }.map { it.power }.toSet()
        val best = powers.maxByOrNull { p ->
            game.players.flatMap { s -> s.creatures.filter { it.power == p }.map { if (s.index == me) -(p + 1) else p + 1 } }.sum()
        }
        val net = best?.let { p ->
            game.players.flatMap { s -> s.creatures.filter { it.power == p }.map { if (s.index == me) -(p + 1) else p + 1 } }.sum()
        } ?: 0
        if (best != null && net > 0) {
            game.players.flatMap { it.creatures }.filter { it.power == best }.forEach { markDestroyed(game, player, it) }
        } else {
            game.log("${player.name} chooses a power value matching no creature")
        }
    }
    register<DealDamageToEachOther> { game, _, sourceCard, effect ->
        game.players.flatMap { it.creatures.toList() }.filter { it !== sourceCard }.forEach {
            applyDamage(game, it, effect.amount)
            game.log("${sourceCard.cardId} deals ${effect.amount} damage to ${it.cardId}")
        }
    }
}

internal fun matches(filter: CreatureFilter, c: InPlayCard): Boolean = when (filter) {
    DamagedCreatures -> c.damage > 0
    UndamagedCreatures -> c.damage == 0
    is PowerAtLeast -> c.power >= filter.power
    is PowerAtMost -> c.power <= filter.power
    ElusiveCreatures -> c.hasKeyword(Keyword.ELUSIVE)
    CreaturesWithAmber -> c.capturedAmber > 0
    is CreaturesOfHouse -> c.house == filter.house
    is CreaturesWithTrait -> c.traits.contains(filter.trait)
}

internal fun markDestroyed(game: GameState, source: PlayerState, target: InPlayCard) {
    if (!game.markDestroyed(target)) return
    game.log("${source.name} destroys ${target.cardId}")
}

internal fun EffectResolver.destroyEach(game: GameState, player: PlayerState, effect: DestroyEach) {
    val targets = game.players.flatMap { it.creatures }.filter { matches(effect.filter, it) }
    if (effect.onlyIfFavorable || effect.elseGainAmber > 0) {
        val enemy = targets.filter { it.controllerIndex != player.index }.sumOf { it.power }
        val own = targets.filter { it.controllerIndex == player.index }.sumOf { it.power }
        if (enemy <= own) {
            if (effect.elseGainAmber > 0) gainAmber(game, player, effect.elseGainAmber)
            return
        }
    }
    targets.forEach { markDestroyed(game, player, it) }
    if (effect.amberPerDestroyed) {
        game.players.forEach { side ->
            val n = targets.count { it.controllerIndex == side.index }
            if (n > 0) gainAmber(game, side, n)
        }
    }
}
