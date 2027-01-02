package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightPreview
import com.aember.analyzer.domain.engine.action.FightRules
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.dsl.TurnTrigger
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/** Fight actions: by a forecast of the real fight, or (switched off) by printed power. */
class FightScorer(private val context: AiContext) {
    private val library = context.library
    private val core = context.settings.core
    private val combat = context.settings.combat
    private val cards = context.settings.cards
    private val rules = FightRules(library)

    private data class Fight(val game: GameState, val attacker: InPlayCard, val target: InPlayCard) {
        val player: PlayerState get() = game.activePlayer()
        val label get() = "fight ${attacker.cardId}(P${attacker.power}) vs ${target.cardId}(P${target.power})"
    }

    /** The fight itself plus what Warsong-style triggers pay for it. */
    fun scoreWithFightAmber(game: GameState, action: UseCreatureAction): ScoredAction {
        val fight = score(game, action)
        val amber = if (!combat.fightTiming) 0 else
            game.activePlayer().turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_FIGHTS] ?: 0
        if (amber == 0) return fight
        return ScoredAction(action, fight.score + amber * core.reapWeight, "${fight.rationale}, fightAmber=$amber")
    }

    /** Whether [creature] has a fight worth taking, counting [extraAmber] it would pay. */
    fun hasWorthwhileFight(game: GameState, creature: InPlayCard, extraAmber: Int): Boolean =
        ActionGenerator(library).generateCreatureUses(game, creature, library.scriptOf(creature), fightOnly = true)
            .filterIsInstance<UseCreatureAction>()
            .filter { it.useType is FightUse }
            .any { score(game, it).score + extraAmber * core.reapWeight >= combat.fightWorthwhile }

    fun score(game: GameState, action: UseCreatureAction): ScoredAction {
        val fightUse = action.useType as FightUse
        val attacker = game.activePlayer().creatures.find { it.instanceId == action.instanceId }
            ?: return ScoredAction(action, 0.0, "fight with missing creature")
        val target = game.opponent().creatures.find { it.instanceId == fightUse.targetInstanceId }
            ?: return ScoredAction(action, 0.0, "fight missing target")
        val fight = Fight(game, attacker, target)
        val (score, rationale) = if (combat.fightForecast) forecastScore(fight) else powerScore(fight)
        val threat = context.creatureValue.amberControlThreat(library.cardData(target.cardId))
        val note = if (threat > 0.0) ", amberControl=${format(threat)}" else ""
        return ScoredAction(action, score, rationale + note)
    }

    private fun powerScore(fight: Fight): Pair<Double, String> {
        val attacker = fight.attacker
        val target = fight.target
        val targetThreat = context.creatureValue.creatureWorth(target)
        val willKill = attacker.power >= target.power
        val killValue = if (willKill) targetThreat * core.threatRemovalWeight else targetThreat * 0.3
        val survivalBonus = if (target.power < attacker.power) 0.5 else 0.0
        val attackerThreat = context.creatureValue.creatureWorth(attacker)
        val riskPenalty = if (target.power >= attacker.power) attackerThreat * 0.5 else 0.0
        val boardDelta = boardControlDelta(fight.game)
        val score = (killValue + survivalBonus - riskPenalty + boardDelta) * core.fightWeight
        return score to "${fight.label}, threat=${format(targetThreat)}, willKill=$willKill, " +
            "boardDelta=${format(boardDelta)}, survival=${format(survivalBonus)}, risk=${format(riskPenalty)}"
    }

    private fun forecastScore(fight: Fight): Pair<Double, String> {
        val forecast = withRebuilds(fight, rules.preview(fight.game, fight.attacker, fight.target))
        // Assault and hazardous still land on an elusive creature, and can decide the fight on their own.
        val onlyPopsElusive = forecast.elusive && !forecast.kills && !forecast.dies
        return if (onlyPopsElusive) elusiveScore(fight) else landedScore(fight, forecast)
    }

    /** Takes back the deaths a rebuilding creature does not die (tag REBUILDS, another creature beside it). */
    private fun withRebuilds(fight: Fight, f: FightPreview): FightPreview {
        if (!combat.rebuildAware) return f
        val (game, attacker) = fight
        return f.copy(
            kills = f.kills && !rebuilds(game.opponent(), f.receiver),
            dies = f.dies && !rebuilds(game.activePlayer(), attacker)
        )
    }

    private fun rebuilds(owner: PlayerState, card: InPlayCard): Boolean =
        owner.creatures.size > 1 && library.cardData(card.cardId)?.tags?.contains(CardTag.REBUILDS) == true

    private fun deathPays(card: InPlayCard): Int =
        library.cardData(card.cardId)?.tags?.amount(CardTag.DEATH_PAYS) ?: 0

    private fun forgesOnDeath(game: GameState, attacker: InPlayCard): Boolean =
        combat.deathForgeWeight > 0.0 &&
            library.cardData(attacker.cardId)?.tags?.contains(CardTag.DEATH_FORGES) == true &&
            game.activePlayer().amber >= ForgeRules.keyCost(library, game, game.activePlayer())

    /** What the amber on a dying [attacker] costs when it goes back to the opponent. */
    private fun releasedCost(game: GameState, attacker: InPlayCard): Double =
        if (EffectRegistry.amberGoesToSupplyOnDestroy(library, game, attacker)) 0.0
        else attacker.capturedAmber * combat.releasedAmberWeight

    /** Nothing is dealt either way; it only opens the target for a second attacker. */
    private fun elusiveScore(fight: Fight): Pair<Double, String> {
        val (game, attacker, target) = fight
        val finisher = otherFighters(game, attacker).any { it.power >= target.power - target.damage }
        val hasTrigger = library.cardData(attacker.cardId)?.tags?.contains(CardTag.FIGHT) == true
        val pop = if (!finisher) 0.0 else
            context.creatureValue.creatureWorth(target) * core.threatRemovalWeight * combat.elusivePopShare
        val score = (pop + if (hasTrigger) 0.5 else 0.0) * core.fightWeight
        return score to "${fight.label}, elusive, finisher=$finisher, fightTrigger=$hasTrigger"
    }

    private fun landedScore(fight: Fight, f: FightPreview): Pair<Double, String> {
        val (game, attacker, target) = fight
        val targetThreat = context.creatureValue.creatureWorth(target)
        val killedThreat = context.creatureValue.creatureWorth(f.receiver)
        val gang = isGangKill(fight, f)
        val pointless = combat.fightPayoffOnly && !f.kills && !gang && !hasPayoff(fight, f)
        val killValue = if (f.kills) killedThreat * core.threatRemovalWeight
            else if (gang) killedThreat * core.threatRemovalWeight * combat.gangKillShare
            else if (pointless) 0.0
            else targetThreat * 0.3
        val survivalBonus = if (!f.dies && !pointless) 0.5 else 0.0
        val stuck = stuckBehindBan(fight)
        val exitGain = banExitGain(attacker, f, stuck)
        val riskPenalty = if (f.dies && stuck == 0) context.creatureValue.creatureWorth(attacker) * 0.5 else 0.0
        // Fighting for board control only pays when the fight removes a creature: a fight that
        // neither kills nor survives just loses our creature (Silvertooth into a 6-power taunt).
        val boardDelta = if (!f.kills && !gang) 0.0 else boardControlDelta(game)
        val wipeNet = wipeOnDeathNet(game, f, gang)
        // A kill that wipes the board is worth what the wipe is worth: the trade terms above mean nothing then.
        // What the deaths pay: theirs costs us, ours gets us something back.
        val paid = combat.deathPaysWeight * (
            (if (f.dies) deathPays(attacker) else 0) - (if (f.kills || gang) deathPays(f.receiver) else 0))
        val forge = if (f.dies && forgesOnDeath(game, attacker)) combat.deathForgeWeight else 0.0
        val released = if (f.dies) releasedCost(game, attacker) else 0.0
        val score = if (wipeNet != null) wipeNet * core.threatRemovalWeight * core.fightWeight else
            (killValue + survivalBonus - riskPenalty + boardDelta + exitGain + paid + forge - released) * core.fightWeight
        val rationale = buildString {
            append("${fight.label}, threat=${format(targetThreat)}, willKill=${f.kills}, gang=$gang, dies=${f.dies}")
            if (pointless) append(", noPayoff")
            if (exitGain > 0) append(", banExit=${format(exitGain)}")
            if (wipeNet != null) append(", wipeOnDeath=${format(wipeNet)}")
            if (paid != 0.0) append(", deathPays=${format(paid)}")
            if (forge > 0) append(", deathForges=${format(forge)}")
            if (released > 0) append(", givesBack=${format(released)}")
            if (f.receiver !== target) append(", damageGoesTo=${f.receiver.cardId}")
            append(", boardDelta=${format(boardDelta)}, survival=${format(survivalBonus)}, risk=${format(riskPenalty)}")
        }
        return score to rationale
    }

    /**
     * Gang kill (human Giulia logs: a bad turn spent killing Ether Spider, which deals no damage when
     * fighting): a fight that cannot kill alone still counts when the other ready fighters finish the target.
     */
    private fun isGangKill(fight: Fight, f: FightPreview): Boolean {
        val (game, attacker, target) = fight
        if (!combat.gangKill || f.kills || f.receiver !== target) return false
        if (combat.rebuildAware && rebuilds(game.opponent(), target)) return false
        val worthIt = library.scriptFor(target.cardId).capturesOpponentAmberGains() ||
            target.capturedAmber >= combat.gangKillMinCaptured
        if (!worthIt) return false
        val others = otherFighters(game, attacker)
            .sumOf { rules.preview(game, it, target).dealt }
        return f.dealt + others >= target.power - target.damage
    }

    /** What a fight that does not kill can still be for. */
    private fun hasPayoff(fight: Fight, f: FightPreview): Boolean {
        val (game, attacker, target) = fight
        if (library.cardData(attacker.cardId)?.tags?.contains(CardTag.FIGHT) == true) return true
        val others = otherFighters(game, attacker)
        return target.ward && f.receiver === target && others.isNotEmpty() || f.receiver === target &&
                f.dealt + others.sumOf { rules.preview(game, it, target).dealt } >= target.power - target.damage
    }

    private fun otherFighters(game: GameState, attacker: InPlayCard): List<InPlayCard> {
        val player = game.activePlayer()
        return player.creatures.filter {
            it.instanceId != attacker.instanceId && !it.exhausted && !it.stun && it.house == player.activeHouse
        }
    }

    /** Creatures in hand held back by Grommid's own ban ("you cannot play creatures"), if Grommid attacks. */
    private fun stuckBehindBan(fight: Fight): Int =
        if (!cards.grommidExit || fight.attacker.cardId != "grommid") 0
        else context.traits.otherCreaturesIn(fight.player.hand, fight.attacker.cardId)

    /** The ban ends when Grommid dies: with creatures stuck in hand its death, or damage toward it, is a gain. */
    private fun banExitGain(attacker: InPlayCard, f: FightPreview, stuck: Int): Double {
        if (stuck <= 0) return 0.0
        val share = if (f.dies) 1.0 else
            (f.taken.toDouble() / (attacker.power - attacker.damage).coerceAtLeast(1)).coerceAtMost(1.0)
        return cards.grommidStuckValue * stuck * share
    }

    /** Their board minus ours when this fight kills a creature whose death destroys every creature, else null. */
    private fun wipeOnDeathNet(game: GameState, f: FightPreview, gang: Boolean): Double? {
        if (!combat.wipeOnDeathAware || !(f.kills || gang)) return null
        if (library.cardData(f.receiver.cardId)?.tags?.contains(CardTag.WIPES_ON_DEATH) != true) return null
        return game.opponent().creatures.sumOf { context.creatureValue.creatureWorth(it) } -
            game.activePlayer().creatures.sumOf { context.creatureValue.creatureWorth(it) }
    }

    private fun boardControlDelta(game: GameState): Double {
        val player = game.activePlayer()
        val delta = if (combat.fightBoardAhead) {
            (player.creatures.size - game.opponent().creatures.size).coerceAtLeast(0)
        } else {
            readyCreatures(game.opponent()) - readyCreatures(player)
        }
        return delta * core.boardControlWeight
    }

    private fun readyCreatures(player: PlayerState): Int = player.creatures.count { !it.exhausted && !it.stun }
}
