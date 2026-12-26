package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.tactical.valuation.ControlCardValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CreatureValuation
import com.aember.analyzer.domain.ai.tactical.valuation.EpicQuestPlan
import com.aember.analyzer.domain.ai.tactical.valuation.KeyCheatValuation
import com.aember.analyzer.domain.ai.tactical.valuation.StunValuation
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/** What every part of the tactical AI reads: cards, settings and tags. None of it changes during a match. */
class AiContext(
    val library: CardLibrary,
    val settings: AISettings,
    val knowledge: AiKnowledge = AiKnowledge.bundled
) {
    val creatureValue = CreatureValuation(library, settings)
    val epicQuest = EpicQuestPlan(library, settings)
    val wipeValue = WipeValuation(library, settings, knowledge, creatureValue, epicQuest = epicQuest)
    val stunValue = StunValuation(settings)
    val keyCheats = KeyCheatValuation(library, settings, knowledge)
    val abduction = com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo(keyCheats, settings)
    val controlCards = ControlCardValuation(library, settings)
    val traits = CardTraits(library, settings)
    val purge = com.aember.analyzer.domain.ai.tactical.valuation.PurgeValuation(library, settings, traits)
}

internal fun format(value: Double): String = String.format("%.2f", value)

/** Cards in hand that belong to [house] for this deck (mavericks included). */
internal fun PlayerState.handCountOfHouse(house: House): Int = hand.count { effectiveHouseOf(it) == house }

internal fun PlayerState.effectiveHouseOf(cardId: String): House? =
    deck.cards.find { it.cardId == cardId }?.effectiveHouse

internal fun removalPenalty(catalog: CatalogCard, game: GameState): Double =
    ScoringFormulas.removalTargetPenalty(catalog, game.players.sumOf { it.creatures.size }, game.opponent().creatures.size)
