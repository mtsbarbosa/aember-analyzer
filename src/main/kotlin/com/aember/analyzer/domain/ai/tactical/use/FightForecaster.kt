package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.engine.model.keywordValue

data class FightForecast(
    val elusive: Boolean,
    val receiver: InPlayCard,
    val kills: Boolean,
    val dies: Boolean,
    val dealt: Int = 0,
    val taken: Int = 0
)

/** What a fight will really do, mirroring `ActionExecutor.fight` (elusive, redirect, armor, poison). */
class FightForecaster(private val library: CardLibrary) {

    fun forecast(game: GameState, attacker: InPlayCard, target: InPlayCard): FightForecast {
        val elusive = target.hasKeyword(Keyword.ELUSIVE) && !target.elusiveUsed &&
            !library.scriptFor(attacker.cardId).ignoresTauntAndElusiveWhenAttacking()
        val receiver = damageReceiver(game, target)
        if (elusive) return FightForecast(true, receiver, kills = false, dies = false)
        val assault = attacker.keywordValue(Keyword.ASSAULT)
        val hazardous = target.keywordValue(Keyword.HAZARDOUS)
        val atk = library.scriptFor(attacker.cardId).modifyFightDamage(true, attacker.power, game, target)
        val def = if (attacker.hasKeyword(Keyword.SKIRMISH)) 0 else
            library.scriptFor(target.cardId).modifyFightDamage(false, target.power, game, attacker)
        val dealt = (assault - receiver.armor).coerceAtLeast(0) + (atk - receiver.armor).coerceAtLeast(0)
        val taken = (hazardous - attacker.armor).coerceAtLeast(0) + (def - attacker.armor).coerceAtLeast(0)
        val kills = dealt >= receiver.power - receiver.damage ||
            (receiver === target && atk > 0 && attacker.hasKeyword(Keyword.POISON))
        val dies = taken >= attacker.power - attacker.damage || (def > 0 && target.hasKeyword(Keyword.POISON))
        return FightForecast(false, receiver, kills, dies, dealt, taken)
    }

    /** The neighbor that takes the target's damage (Shadow Self), else the target. */
    private fun damageReceiver(game: GameState, target: InPlayCard): InPlayCard {
        val creatures = game.player(target.controllerIndex).creatures
        val index = creatures.indexOf(target)
        if (target.traits.contains("specter") || index < 0) return target
        return listOfNotNull(creatures.getOrNull(index - 1), creatures.getOrNull(index + 1))
            .find { library.scriptFor(it.cardId).redirectsNeighborDamage() } ?: target
    }
}
