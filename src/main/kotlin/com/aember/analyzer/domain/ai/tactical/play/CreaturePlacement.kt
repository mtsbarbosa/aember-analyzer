package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import kotlin.math.abs

/** Which flank a creature takes: valuable creatures next to protectors (taunt / Shadow Self) live longer. */
internal object CreaturePlacement {

    val rule = PlayRule { play ->
        val bonus = score(play.context, play.action, play.catalog, play.player)
        Adjustment(bonus, if (bonus != 0.0) "placementBonus=${format(bonus)}" else null)
    }

    /** What [action]'s flank is worth, on top of playing the card at all. */
    fun score(context: AiContext, action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        if (catalog.type != CardType.CREATURE) return 0.0
        val deploying = context.settings.combat.deployPlacement && catalog.keywords.any { it.startsWith("deploy") }
        val deploy = if (deploying) deploy(context, action, catalog, player) else 0.0
        if (player.creatures.isEmpty()) return deploy
        // The flank rules below do not apply to a position inside the line.
        if (deploying && action.placementIndex > 0 && action.placementIndex < player.creatures.size) return deploy
        val combo = if (context.settings.combat.neighborPlacement) NeighborCombo.score(context, action, catalog, player) else 0.0
        return deploy + combo + protection(context, action, catalog, player) + offFlank(context, action, player) +
            centering(context, action, player)
    }

    /** The flank that leaves a creature that wants the center nearer to it than the other flank would. */
    private fun centering(context: AiContext, action: PlayCardAction, player: PlayerState): Double {
        val combat = context.settings.combat
        if (!combat.centerPlacement) return 0.0
        val size = player.creatures.size
        var bonus = 0.0
        player.creatures.forEachIndexed { index, creature ->
            if (context.library.cardData(creature.cardId)?.tags?.contains(CardTag.WANTS_CENTER) != true) return@forEachIndexed
            // Twice the distance from the middle of the line of size + 1, with the new card to its left or to its right.
            val before = abs(2 * (index + 1) - size)
            val after = abs(2 * index - size)
            val isBefore = action.placementIndex <= index
            if ((if (isBefore) before else after) < (if (isBefore) after else before)) bonus += combat.centerPlacementBonus
        }
        return bonus
    }

    /** What the creatures on either side of a Deploy position are worth to the card. */
    private fun deploy(context: AiContext, action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        val combat = context.settings.combat
        val creatures = player.creatures
        val at = action.placementIndex
        val neighbors = listOfNotNull(creatures.getOrNull(at - 1), creatures.getOrNull(at))
        if (CardTag.DIES_ON_FLANK in catalog.tags) return when {
            neighbors.size == 2 -> combat.deployCenterBonus
            // Creatures of the house still in hand go down first, to give it two sides.
            creatures.size >= 2 || player.hand.any { isOtherCreature(context, it, catalog, player) } ->
                -combat.deployFlankPenalty
            else -> 0.0
        }
        if (CardTag.ARCHIVES_NEIGHBORS in catalog.tags) {
            val replayed = neighbors.sumOf { n ->
                val tags = context.library.cardData(n.cardId)?.tags
                if (tags != null && (CardTag.PLAY in tags || CardTag.PLAY_COMBINED in tags)) combat.deployNeighborBonus else 0.0
            }
            val pair = neighbors.size == 2 && neighbors[0].house == neighbors[1].house
            return replayed + if (pair) combat.deployCenterBonus * 2 else 0.0
        }
        return if (CardTag.WANTS_NEIGHBORS in catalog.tags) combat.deployNeighborBonus * neighbors.size else 0.0
    }

    private fun isOtherCreature(context: AiContext, id: String, catalog: CatalogCard, player: PlayerState): Boolean {
        val card = context.library.cardData(id, player.deck) ?: return false
        return CardKey.id(id) != catalog.id && card.type == CardType.CREATURE && card.house == player.activeHouse
    }

    /** Titan Librarian style engines: covered by the next creature played onto their side, and played before it. */
    private fun offFlank(context: AiContext, action: PlayCardAction, player: PlayerState): Double {
        val combat = context.settings.combat
        if (!combat.offFlankEngine) return 0.0
        val left = action.placementIndex <= 0
        val covered = if (left) player.creatures.first() else player.creatures.last()
        var bonus = 0.0
        if (context.library.cardData(covered.cardId)?.tags?.contains(CardTag.OFF_FLANK_ENGINE) == true &&
            player.creatures.isNotEmpty()
        ) bonus += combat.offFlankCoverBonus
        return bonus
    }

    private fun protection(context: AiContext, action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        if (context.settings.combat.protectorPlacement) {
            val flank = flankNeighborScore(context, action, catalog, player)
            if (flank != 0.0) return flank
        }
        if (!context.traits.isHighValueCreature(catalog)) return 0.0

        val protectors = player.creatures.indices.filter { index ->
            val creature = player.creatures[index]
            creature.hasKeyword(Keyword.TAUNT) || context.library.scriptFor(creature.cardId).protectsNeighbors()
        }
        if (protectors.isEmpty()) return 0.0

        val preferred = ScoringFormulas.preferredPlacement(protectors, player.creatures.size)
        return if (action.placementIndex == preferred) 0.3 else 0.0
    }

    /**
     * Protector-aware flank choice (human logs: a protector is played beside the creature it shields, and a
     * valuable creature's corner is kept free for a protector still to come). Playing a protector next to an
     * unprotected valuable flank creature earns a bonus; any other creature loses it for covering such a flank
     * while a protector is still in hand or deck.
     */
    private fun flankNeighborScore(
        context: AiContext,
        action: PlayCardAction,
        catalog: CatalogCard,
        player: PlayerState
    ): Double {
        val creatures = player.creatures
        val n = creatures.size
        val left = action.placementIndex <= 0
        val neighbor = if (left) creatures.first() else creatures.last()
        val inner = if (n < 2) null else if (left) creatures[1] else creatures[n - 2]
        val shielded = isProtector(context, neighbor.cardId) ||
            (inner != null && isProtector(context, inner.cardId))
        if (shielded || !worthProtecting(context, neighbor)) return 0.0
        val bonus = context.settings.combat.protectorPlacementBonus
        if (context.traits.isProtector(catalog.id, catalog)) return bonus
        val protectorComing = (player.hand + player.library).any { id ->
            CardKey.id(id) != catalog.id && context.library.cardData(id)
                ?.let { context.traits.isProtector(id, it) && it.type == CardType.CREATURE } == true
        }
        return if (protectorComing) -bonus else 0.0
    }

    private fun isProtector(context: AiContext, cardId: String) =
        context.traits.isProtector(cardId, context.library.cardData(cardId))

    /** High value by printed stats, holding captured amber, or itself a capture engine (Ether Spider). */
    private fun worthProtecting(context: AiContext, creature: InPlayCard): Boolean {
        val card = context.library.cardData(creature.cardId) ?: return false
        return !context.traits.isProtector(creature.cardId, card) && (creature.capturedAmber > 0 ||
                context.library.scriptFor(creature.cardId).capturesOpponentAmberGains() ||
                context.traits.isHighValueCreature(card))
    }
}
