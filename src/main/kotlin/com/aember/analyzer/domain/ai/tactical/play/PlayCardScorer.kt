package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.GraftCombo
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.TurnOrderPolicy
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.use.FightScorer
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard

/**
 * A card play is worth its type's base value plus every [PlayRule] that applies. A new heuristic is a new rule
 * in [rules].
 */
class PlayCardScorer(
    private val context: AiContext,
    private val turnOrder: TurnOrderPolicy,
    fights: FightScorer,
    cardValue: CardPlayValuation,
    arise: AriseValuation,
    shuffle: ShuffleValuation,
    combo: DamageComboPlanner
) {
    private val wipes = WipeRules(arise, combo)
    private val synergy = SynergyRules(fights, cardValue, shuffle)
    private val conditional = ConditionalHoldRule()
    private val graft = GraftCombo(context)

    /** Summed in this order: the floating-point total depends on it, and the log lists the notes in it. */
    private val rules: List<PlayRule> = listOf(
        TargetRules.purgesOwn,
        TargetRules.upgradeHost,
        synergy.shuffleAway,
        synergy.mimicry,
        wipes.damageCombo,
        AmberRules.leaveSteal,
        TargetRules.avoided,
        synergy.selfBan,
        KeyCheatRules.abductionWithoutForge,
        conditional,
        KeyCheatRules.forgesNow,
        EpicQuestRules.rule,
        EngineOrderRules.rule,
        EngineOrderRules.countGatedLast,
        AmberRules.forgeBonus,
        synergy.chain,
        AmberRules.wastedOnEmptyPool,
        TargetRules.removalWithoutTargets,
        CreaturePlacement.rule,
        wipes.bounce,
        AmberRules.bankRisk,
        wipes.emptyArise,
        wipes.waste,
        KeyCheatRules.holdChota,
        BonusIconRules.repeatFirst,
        BonusIconRules.repeatedCard,
        TargetRules.givesCreature, TargetRules.skipsOwnForge,
        synergy.beforeCreatures,
        KeyCheatRules.drawBeforeCheat,
        KeyCheatRules.abductionWaitsForDraw,
        AbductionRules.generosityFirst,
        AbductionRules.abductionWaitsForGenerosity,
        AbductionRules.keepsHandForAbduction,
        AmberRules.flowersByGain,
        AmberRules.halving,
        AmberRules.capBoth,
        AmberRules.jammer,
        AmberRules.mutualCapture,
        wipes.opening,
        AmberRules.soulSnatcher,
        AmberRules.grumpBuggy,
        KeyCheatRules.ownAmberCost,
        KeyCheatRules.keyImpSelfLock,
        TargetRules.onlyOwnTargets, TargetRules.forcedBuff,
        WcRules.crassosaurus,
        AmberRules.reapSteal,
        AmberRules.readyCount,
        synergy.fightTiming,
        PlayRule { play ->
            // After the doubling Graft goes while they are sure to forge and leave something.
            if (!play.settings.cards.graftCombo || play.cardId != GraftCombo.GRAFT) return@PlayRule null
            val surplus = graft.surplus(play.game, play.player)
            if (surplus <= 0) null else Adjustment(0.3 * minOf(surplus, 6), "takes their surplus")
        }
    )

    fun score(game: GameState, action: PlayCardAction): ScoredAction {
        val printed = context.library.cardData(action.cardId, game.activePlayer().deck)
            ?: return ScoredAction(action, 0.0, "play unknown card")
        // A creature played as an upgrade is scored as an upgrade.
        val catalog = if (action.asUpgrade) printed.copy(type = CardType.UPGRADE, power = null, armor = null) else printed
        val play = PlayContext(context, game, action, catalog, baseValue(catalog))
        val adjustments = rules.mapNotNull { it.evaluate(play) }
        val plain = adjustments.fold(play.base) { total, a -> total + a.delta } * context.settings.core.playCardWeight
        val wasted = adjustments.any { it.wastesCard }
        val score = turnOrder.alphaAdjust(game, action.cardId, plain, wasted)

        val header = "play ${catalog.name} (${catalog.type}, base=${format(play.base)}, " +
            "forgeBonus=${format(AmberRules.forgeBonusOf(play))})"
        val alpha = if (score != plain) "alpha ${format(score - plain)}" else null
        val notes = listOf(header) + adjustments.mapNotNull { it.note } + listOfNotNull(alpha)
        return ScoredAction(action, score, notes.joinToString(", "))
    }

    private fun baseValue(catalog: CatalogCard): Double = when (catalog.type) {
        CardType.CREATURE -> 1.0 + (catalog.power ?: 0) * 0.05
        CardType.ARTIFACT -> 0.8
        CardType.ACTION -> 1.0 + catalog.amber * 0.3
        CardType.UPGRADE -> 0.6
        else -> 0.5
    }
}
