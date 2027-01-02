package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.CreaturePlacement
import com.aember.analyzer.domain.ai.tactical.play.NeighborCombo
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/** Which creatures and artifacts in play to shuffle away or archive. */
class BoardChoices(
    private val context: AiContext,
    private val shuffle: ShuffleValuation,
    private val cardValue: CardPlayValuation
) {
    private val library = context.library

    /**
     * A creature for [amount] damage: the best enemy it kills; else the enemy it wounds that is worth most per hit
     * still needed (so repeated hits finish one off); with no enemy, our own creature that loses least. Creatures
     * already dealt lethal damage are left alone. With [optional] our own creatures are never picked.
     */
    fun damageTarget(player: PlayerState, options: List<InPlayCard>, amount: Int, optional: Boolean): InPlayCard? {
        if (!context.settings.picks.damageTargetSmart) return null
        val standing = options.filter { it.damage < it.power }
        val enemies = standing.filter { it.controllerIndex != player.index }
        fun needed(card: InPlayCard) = card.power - card.damage + card.armorLeft
        fun worth(card: InPlayCard) = context.creatureValue.creatureWorth(card)
        val open = enemies.filter { !it.ward && !it.immuneToDamageThisTurn }
        open.filter { amount >= needed(it) }
            .maxByOrNull(::worth)
            ?.let { return it }
        open.filter { amount > it.armorLeft }
            .maxByOrNull { worth(it) / ((needed(it) + amount - 1) / amount) }
            ?.let { return it }
        enemies.maxByOrNull(::worth)
               ?.let { return it }
        if (optional) return null
        return standing.minByOrNull {
            (if (amount >= needed(it)) 100.0 else 0.0) + worth(it) }
    }

    /** The enemy card to destroy or abduct: the creature worth most, or for a destroy an artifact worth more. */
    fun enemyTarget(options: List<InPlayCard>, purpose: String): InPlayCard? {
        val picks = context.settings.picks
        val on = if (purpose == "abduct") picks.abductByWorth else picks.destroyTargetSmart
        if (!on) return null
        return options.maxByOrNull {
            if (it.type == CardType.ARTIFACT) picks.destroyArtifactWorth
            else context.creatureValue.creatureWorth(it)
        }
    }

    fun shuffleTargets(
        friendly: List<InPlayCard>,
        enemy: List<InPlayCard>,
        friendlyCount: Int,
        enemyCount: Int
    ): Pair<List<InPlayCard>, List<InPlayCard>>? {
        if (!context.settings.picks.shuffleSmart) return null
        return friendly.sortedBy(shuffle::keepOwn).take(friendlyCount) to
            enemy.sortedByDescending(shuffle::enemyScore).take(enemyCount)
    }

    /**
     * Drummernaut: the creature that gains most from being played again. A Play: ability is worth repeating, unless
     * the card is Alpha (we have already acted this step); captured amber would go to the opponent.
     */
    fun creatureToReturn(player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        if (!context.settings.picks.giantReturnSmart) return null
        return candidates.maxByOrNull { returnValue(player, it) }
    }

    private fun returnValue(player: PlayerState, card: InPlayCard): Double {
        val alpha = context.traits.hasKeyword(card.cardId, "alpha")
        val replay = when {
            alpha -> -1.0
            library.cardData(card.cardId)?.tags?.contains(CardTag.PLAY) != true -> 0.0
            card.house == player.activeHouse -> 2.0
            else -> 0.5
        }
        return replay + 0.2 * card.damage - 0.2 * card.power - card.capturedAmber - 0.5 * card.upgrades.size
    }

    /**
     * Hit and Run: the creature to take back is a loss of its body (and of a ready reap) against a replay of its Play:
     * effect and bonus icon; the active house replays it this turn, another house only on a later turn. A damaged
     * creature is also healed by the trip.
     */
    fun bounce(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        val picks = context.settings.picks
        if (!picks.bounceReplaySmart || candidates.isEmpty()) return null
        return candidates.maxByOrNull { bounceValue(game, player, it) }
    }

    private fun bounceValue(game: GameState, player: PlayerState, c: InPlayCard): Double {
        val picks = context.settings.picks
        val catalog = library.cardData(c.cardId, player.deck)
        val alpha = context.traits.hasKeyword(c.cardId, "alpha")
        val sameHouse = c.house == player.activeHouse
        val replay = if (alpha || catalog == null) 0.0
        else (cardValue.playEffectValue(c.cardId, game, player) + catalog.amber * picks.bounceBonusIconValue) *
            (if (sameHouse) 1.0 else picks.bounceOffHouseShare)
        val ready = if (!c.exhausted && sameHouse) picks.bounceReadyLoss else 0.0
        val loss = context.creatureValue.creatureWorth(c) + ready + 0.5 * c.upgrades.size
        val healed = 0.3 * c.damage
        return replay + healed - loss
    }

    /** Flank for a creature an effect puts into play, scored as for a play from hand; null = the left flank. */
    fun flank(player: PlayerState, cardId: String): Int? {
        if (!context.settings.combat.effectPlacement || player.creatures.isEmpty()) return null
        val card = library.cardData(cardId, player.deck)?.takeIf { it.type == CardType.CREATURE } ?: return null
        val end = player.creatures.size
        val places =
            if (card.keywords.any { it.startsWith("deploy") }) (0..end).toList()
            else listOf(0, end)
        return places.maxByOrNull {
            CreaturePlacement.score(context,
                PlayCardAction(cardId, placementIndex = it), card, player) }
    }

    /** Exhume: the discarded creature that does the most now. */
    fun playFromDiscard(game: GameState, player: PlayerState, candidates: List<String>): String? {
        if (!context.settings.picks.exhumeSmart) return null
        return candidates.maxByOrNull { playNowValue(game, player, it) }
    }

    private fun playNowValue(game: GameState, player: PlayerState, id: String): Double {
        val card = library.cardData(id, player.deck) ?: return 0.0
        val opponent = game.opponent(player)
        var value = 0.15 * (card.power ?: 0) + card.amber
        if (CardTag.PLAY in card.tags) value += 0.5
        if (CardTag.PLAY_STEAL in card.tags && opponent.amber >= 4) value += 1.0
        if (CardTag.READIES_NEIGHBOR in card.tags) {
            val flanks = listOfNotNull(player.creatures.firstOrNull(), player.creatures.lastOrNull())
            val best = flanks.maxByOrNull { NeighborCombo.readyWorth(context, player, card, it) }
            if (best != null) {
                if (opponent.creatures.isNotEmpty()) value += 1.5
                // The loop partner sends it back to hand: a fight now and the combo again later.
                if (NeighborCombo.loops(context, card, best))
                    value += if (card.house == player.activeHouse) 4.0 else 2.0
                else if (best.exhausted && best.house == player.activeHouse) value += 1.0
            }
        }
        if (CardTag.RETURNS_GIANT in card.tags) {
            val giants = player.creatures.filter { "giant" in it.traits }
            value += when {
                giants.any { library.cardData(it.cardId)?.tags?.contains(CardTag.PLAY) == true } -> 2.0
                giants.isNotEmpty() -> -0.3
                else -> 0.0
            }
        }
        if (CardTag.ALLOWS_OFF_HOUSE_PLAY in card.tags) {
            val usable = player.hand.any {
                val other = library.cardData(it, player.deck)
                other != null && other.house != player.activeHouse && other.house != card.house
            }
            value += if (usable) 1.5 else -0.3
        }
        return value
    }

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    fun archiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        candidates.map { it to archiveValue(game, player, it) }
            .filter { it.second > 0.0 }.maxByOrNull { it.second }?.first

    private fun archiveValue(game: GameState, player: PlayerState, card: InPlayCard): Double {
        val data = library.cardData(card.cardId) ?: return 0.0
        val capture = data.tags.amount(CardTag.PLAY_CAPTURE)
        val replay = when {
            capture != null -> 0.7 * minOf(capture, game.opponent(player).amber)
            context.traits.hasPlayEffect(card.cardId) -> 1.0
            else -> 0.0
        }
        val heal = if (card.power > 0) 1.5 * card.damage / card.power else 0.0
        return replay + data.amber + heal - lossCost(player, card)
    }

    private fun lossCost(player: PlayerState, card: InPlayCard): Double {
        val usable = !card.exhausted && !card.stun && card.house == player.activeHouse
        return 0.8 + card.capturedAmber + (if (usable) 1.0 else 0.0) +
            (if (library.scriptFor(card.cardId).cardEntersStunned()) 1.0 else 0.0) + 0.8 * card.upgrades.size
    }
}
