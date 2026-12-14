package com.aember.analyzer.domain.ai.tactical.house

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.tactical.handCountOfHouse
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** A house's score and what about the situation moved it (for the log). */
data class HouseScore(val house: House, val score: Double, val situation: String)

/** How much a turn of a house offers: cards to play and things to use, then what the board asks for. */
class HouseScorer(private val context: AiContext) {
    private val library = context.library
    private val core = context.settings.core
    private val houses = context.settings.house
    private val situation = HouseSituation(context)

    fun score(game: GameState, house: House): HouseScore {
        val player = game.activePlayer()
        val (adjust, notes) = situation.read(game, house)
        val total = (handScore(player, house) + adjust).coerceAtLeast(0.0)
        return HouseScore(house, total, notes)
    }

    private fun handScore(player: PlayerState, house: House): Double {
        val playable = player.handCountOfHouse(house)
        val creaturesInHand = player.hand.count {
            player.effectiveHouseOf(it) == house && library.cardData(it)?.type == CardType.CREATURE
        }
        val activeCreatures = player.creatures.count { !it.exhausted && !it.stun && it.house == house }
        val activeArtifacts = player.artifacts.count {
            !it.exhausted && it.house == house && !(houses.houseSupportArtifacts && it.cardId in context.knowledge.supportArtifacts)
        }
        val base = playable * core.playCardWeight +
            activeCreatures * (core.reapWeight + core.fightWeight) * 0.5 +
            creaturesInHand * core.playCardWeight * 0.7 +
            activeArtifacts * core.actionAbilityWeight * houses.houseArtifactFactor
        // Small flat penalty for houses that offer plays but no creatures, unless the hand has chain synergy
        // (e.g. Library Access) that makes the turn productive anyway.
        val noTempo = activeCreatures == 0 && creaturesInHand == 0
        val penalised = noTempo && !hasChainSynergy(player, house) && playable > 0
        return base + if (penalised) -0.25 * playable else 0.0
    }

    private fun hasChainSynergy(player: PlayerState, house: House): Boolean = player.hand.any { id ->
        val card = library.cardData(id)
        if (player.effectiveHouseOf(id) != house || card == null) return@any false
        val text = card.text.lowercaseCardText()
        (text.contains("each time you play") && text.contains("draw a card")) ||
            text.contains("play the top card of your deck")
    }
}
