package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.ai.RemovalTargets
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.DealDamage
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.UseCreature
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

class ArtifactScorer(private val context: AiContext, private val cardValue: CardPlayValuation) {
    private val settings = context.settings

    /** Masterplan's tucked key cheat and the amber it needs. */
    private data class BeneathCheat(val cardId: String, val need: Int)

    fun score(game: GameState, action: UseArtifactAction): ScoredAction {
        val player = game.activePlayer()
        val artifact = player.artifacts.find { it.instanceId == action.instanceId }
        val text = artifact?.let { context.library.cardData(it.cardId) }?.text?.lowercaseCardText() ?: ""
        val wipesHand = text.contains("shuffle your hand") && text.contains("into your deck")
        val beneath = beneathCheat(game, player, artifact)
        val effect = artifact?.let { context.traits.actionEffect(it.cardId, action.abilityId) }
        val ownOnly = settings.cards.ownRemovalGuard && effect != null && RemovalTargets.onlyOwn(effect, game, player)
        val seed = if (!settings.picks.seedTiming || artifact?.cardId != "nepenthe-seed") null else
            cardValue.seedAdjust(game, player)
        val pointless = settings.cards.ownRemovalGuard && artifact != null && isPointless(game, player, artifact.cardId, effect)
        val penalty = if (ownOnly || pointless) settings.cards.ownRemovalPenalty else 0.0
        val base = base(player, beneath, wipesHand)
        val score = (base + (seed?.first ?: 0.0) - penalty) * settings.core.actionAbilityWeight
        val rationale = buildString {
            if (seed != null) append("seed adj=${format(seed.first)}${seed.second}; ")
            append("use artifact ${artifact?.cardId ?: action.instanceId}'s ${action.abilityId}")
            if (beneath != null) append(", beneath ${beneath.cardId} needs ${beneath.need} (amber ${player.amber})")
            if (ownOnly) append(", onlyOwnTargets")
            if (pointless) append(", pointless")
            if (wipesHand) append(", handWipe with ${player.hand.size} cards in hand")
        }
        return ScoredAction(action, score, rationale)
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
