package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.RemovalTargets
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.blocksOwnForge
import com.aember.analyzer.domain.ai.tactical.mostIconsToRepeat
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ReturnValuation
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.dsl.AllowUseUpToTwoMarsCards
import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.CardsOfHousePlayedThisTurn
import com.aember.analyzer.domain.engine.dsl.Conditional
import com.aember.analyzer.domain.engine.dsl.DealDamage
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.MayUseHouseThisTurn
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.dsl.UseCreature
import com.aember.analyzer.domain.engine.dsl.CustomEffect
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

class ArtifactScorer(
    private val context: AiContext,
    private val cardValue: CardPlayValuation,
    private val returnValue: ReturnValuation
) {
    private val settings = context.settings

    /** Masterplan's tucked key cheat and the amber it needs. */
    private data class BeneathCheat(val cardId: String, val need: Int)

    fun score(game: GameState, action: UseArtifactAction): ScoredAction {
        val player = game.activePlayer()
        val artifact = player.artifacts.find { it.instanceId == action.instanceId }
        val tags = artifact?.let { context.library.cardData(it.cardId) }?.tags
        val wipesHand = tags != null && CardTag.SHUFFLES_OWN_HAND in tags
        val beneath = beneathCheat(game, player, artifact)
        val effect = artifact?.let { context.traits.actionEffect(it.cardId, action.abilityId) }
        val ownOnly = settings.cards.ownRemovalGuard && effect != null && RemovalTargets.onlyOwn(effect, game, player,
            library = context.library.takeIf { settings.cards.ownTargetsByCandidates })
        val seed = if (!settings.picks.seedTiming || artifact?.cardId != "nepenthe-seed") null else
            seedValue(game, player)
        val pointless = settings.cards.ownRemovalGuard && artifact != null && isPointless(game, player, artifact.cardId, effect)
        val omni = if (artifact != null && action.abilityId == "Omni") context.traits.omniEffect(artifact.cardId) else null
        val badWipe = context.wipeValue.holdsOmniWipe(omni, game)
        val deadOmni = omni != null && settings.wipes.omniConditionGuard && omniCountMissing(omni, player) != null
        val noGrantee = settings.cards.mayUseGuard && omni != null && grantsNothing(omni, player, action.instanceId)
        val penalty = if (ownOnly || pointless || badWipe || deadOmni || noGrantee) settings.cards.ownRemovalPenalty else 0.0
        val base = base(player, beneath, wipesHand)
        val questForge = if (omni != null && artifact?.cardId == "epic-quest" && settings.keys.epicQuestFinish &&
            omniCountMissing(omni, player) == null) settings.keys.keyCheatPlayBonus else 0.0
        // Goes just before the card whose icons it doubles; with none to double it waits.
        val icons = if (settings.cards.iconRepeatTiming && tags != null && CardTag.REPEATS_ICONS in tags)
            mostIconsToRepeat(context.library, player) else null
        // The Sting goes when it stops a forge of ours and stays, collecting theirs, until then.
        val stops = if (settings.cards.forgeSkipTiming && tags != null && CardTag.SKIPS_OWN_FORGE in tags &&
            player.artifacts.any { it.instanceId == action.instanceId }) context.blocksOwnForge(game, player) else null
        // Makes creatures usable and is destroyed doing it: only with someone to use.
        val unlocked = if (settings.combat.unlockNeedsTarget) (omni as? CustomEffect)?.unlocks?.invoke(game, player) else null
        val returns = if (settings.picks.returnByWorth) (effect as? CustomEffect)?.returns else null
        val back = returns?.let { returnValue.best(game, player, it(game, player)) }
        val timed = when {
            returns != null -> if (back != null && back.second > settings.picks.returnMinValue) 1.0 else -1.0
            unlocked != null -> if (unlocked.isEmpty()) -1.0 else 1.0 + 0.5 * unlocked.size
            stops == true -> 2.0
            stops == false -> -1.0
            icons == null -> base
            icons == 0 -> -1.0
            else -> 1.8 + 0.3 * icons
        }
        val score = (timed + (seed?.first ?: 0.0) - penalty + questForge) * settings.core.actionAbilityWeight
        val rationale = buildString {
            if (seed != null) append("seed adj=${format(seed.first)}${seed.second}; ")
            append("use artifact ${artifact?.cardId ?: action.instanceId}'s ${action.abilityId}")
            if (beneath != null) append(", beneath ${beneath.cardId} needs ${beneath.need} (amber ${player.amber})")
            if (ownOnly) append(", onlyOwnTargets")
            if (pointless) append(", pointless")
            if (badWipe) append(", board not worth wiping")
            if (deadOmni) append(", condition not met")
            if (noGrantee) append(", nothing to make usable")
            if (back != null) append(", best return ${back.first.cardId} ${format(back.second)}")
            if (wipesHand) append(", handWipe with ${player.hand.size} cards in hand")
        }
        return ScoredAction(action, score, rationale)
    }

    /** The count of cards of a house still missing for an Omni gated on it ("if you have played N or more X cards this turn"); null when met or not gated. */
    private fun omniCountMissing(omni: Effect, player: PlayerState): Int? {
        val condition = (omni as? Conditional)?.condition as? CardsOfHousePlayedThisTurn ?: return null
        return (condition.amount - (player.cardsPlayedThisTurnByHouse[condition.house] ?: 0)).takeIf { it > 0 }
    }

    /** A "use cards of a house this turn" Omni on a turn of that house, or with no ready card of it to use. */
    private fun grantsNothing(omni: Effect, player: PlayerState, self: String): Boolean {
        val parts = (omni as? Sequence)?.effects ?: listOf(omni)
        val grant = parts.firstOrNull { it is AllowUseUpToTwoMarsCards || it is MayUseHouseThisTurn } ?: return false
        val house = (grant as? MayUseHouseThisTurn)?.house ?: House.MARS
        if (player.activeHouse == house) return true
        val artifacts = if (grant is AllowUseUpToTwoMarsCards) player.artifacts.filter { it.instanceId != self } else emptyList()
        return (player.creatures + artifacts).none { it.house == house && !it.exhausted }
    }

    /** Nepenthe Seed: best card it would return, and whether a better card in hand should be played first. */
    private fun seedValue(game: GameState, me: PlayerState): Pair<Double, String> {
        val picks = settings.picks
        val best = me.discard.distinct().maxOfOrNull { cardValue.value(it, game, me, false) } ?: 0.0
        val incoming = me.hand.filter { id ->
            context.library.cardData(id, me.deck)?.let { it.type == CardType.ACTION && it.house == me.activeHouse } == true
        }.maxOfOrNull { cardValue.value(it, game, me, false) } ?: 0.0
        val adjust = when {
            best < picks.seedMinValue -> -1.2
            incoming >= best + picks.seedWaitMargin && incoming >= 1.5 -> -0.8
            else -> minOf(1.0, (best - picks.seedMinValue) * picks.pickValueWeight)
        }
        return adjust to ", seed[best return=${format(best)}, best in hand=${format(incoming)}]"
    }

    private fun base(player: PlayerState, beneath: BeneathCheat?, wipesHand: Boolean): Double = when {
        // Masterplan with a key cheat beneath: fire the Omni only when the cheat forges now.
        beneath != null && player.amber >= beneath.need -> 1.0 + settings.keys.keyCheatPlayBonus
        beneath != null -> -1.0
        wipesHand && player.hand.size <= 1 -> 1.4
        wipesHand -> 0.1
        else -> 1.0
    }

    private fun beneathCheat(game: GameState, player: PlayerState, artifact: InPlayCard?): BeneathCheat? {
        if (!settings.keys.masterplanKeyCheat || artifact?.cardId != "masterplan") return null
        val id = artifact.beneathCardIds.firstOrNull() ?: return null
        return context.keyCheats.keyCheatNeed(id, game, player)?.let { BeneathCheat(id, it) }
    }

    /**
     * A mandatory "deal damage to a creature" with no enemy to take it, "use a friendly creature" with none ready, or
     * Signal Fire when it would only take reaping away (Brobnar turn) or has no fight to open.
     */
    private fun isPointless(game: GameState, player: PlayerState, cardId: String, effect: Effect?): Boolean {
        if (cardId == "signal-fire") {
            return player.activeHouse == House.BROBNAR || game.opponent(player).creatures.isEmpty() ||
                player.creatures.none { it.house == House.BROBNAR && !it.exhausted }
        }
        val target = (effect as? DealDamage)?.target
        return when {
            target is AnyCreature && target.scope == Scope.ONE ->
                game.opponent(player).creatures.isEmpty() && player.creatures.isNotEmpty()
            effect is UseCreature -> player.creatures.none { !it.exhausted }
            else -> false
        }
    }
}
