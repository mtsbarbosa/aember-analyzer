package com.aember.analyzer.domain.ai.tactical.house

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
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
        val quest = context.epicQuest
        val finish = context.settings.keys.epicQuestFinish
                && quest.active(player)
                && quest.usable(player)
                && house == quest.goal?.house
                && quest.reachableWithArchive(player)
        val release = if (quest.active(player) && context.settings.keys.epicQuestStock)
            quest.archivedWipe(game, player, context.wipeValue)?.takeIf { it.first == house } else null
        val bonus =
            (if (finish) context.settings.keys.epicQuestHouseBonus else 0.0) +
            (if (release != null) context.settings.keys.epicQuestReleaseBonus else 0.0)
        val cheat = keyCheatBonus(game, player, house)
        val total = (handScore(player, house) + adjust + bonus + cheat).coerceAtLeast(0.0)
        val noted = if (cheat > 0) "$notes keyCheatForge" else notes
        return HouseScore(house, total,
            if (finish) "$noted epicQuestForge"
            else if (release != null) "$noted epicQuestRelease" else noted)
    }

    /** A card of [house] can forge this turn. Archived cards of ours count: they are picked up after the choice. */
    private fun keyCheatBonus(game: GameState, player: PlayerState, house: House): Double {
        if (houses.houseKeyCheatBonus <= 0.0) return 0.0
        val abducted = player.abductedCardIds.toMutableList()
        val hand = player.hand + player.archives.filterNot { abducted.remove(it) }
        val forges = hand.any { id ->
            if (player.effectiveHouseOf(id) != house) return@any false
            if (CardKey.id(id) == "key-abduction") return@any context.abduction.ready(game, player, hand)
            val need = context.keyCheats.keyCheatNeed(id, game, player)
            need != null && player.amber >= need
        }
        return if (forges) houses.houseKeyCheatBonus else 0.0
    }

    private fun handScore(player: PlayerState, house: House): Double {
        val playable = player.handCountOfHouse(house)
        val creaturesInHand = player.hand.count {
            player.effectiveHouseOf(it) == house && library.cardData(it)?.type == CardType.CREATURE
        }
        val activeCreatures = player.creatures.count { !it.exhausted && !it.stun && it.house == house }
        val activeArtifacts = player.artifacts.count {
            !it.exhausted
                    && it.house == house
                    && !(houses.houseSupportArtifacts
                    && it.cardId in context.knowledge.supportArtifacts)
        }
        val base = playable * core.playCardWeight +
            activeCreatures * (core.reapWeight + core.fightWeight) * houses.houseReadyCreatureFactor +
            creaturesInHand * core.playCardWeight * houses.houseHandCreatureFactor +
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
        card.tags.any(CardTag.DRAWS_PER_PLAY, CardTag.PLAYS_TOP_CARD)
    }
}
