package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.ai.tactical.choices.AmberMoves
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.*
import com.aember.analyzer.domain.ai.tactical.choices.*
import com.aember.analyzer.domain.ai.tactical.house.*
import com.aember.analyzer.domain.ai.tactical.play.*
import com.aember.analyzer.domain.ai.tactical.use.*
import com.aember.analyzer.domain.ai.tactical.valuation.ReturnValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ForcedHouseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.HouseBanValuation
import com.aember.analyzer.domain.ai.tactical.valuation.*
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.action.*
import com.aember.analyzer.domain.engine.model.*
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.TagChanges

/**
 * A heuristic AI that evaluates the board state before choosing an action.
 *
 * It considers:
 * - Forge urgency (prefer reaping when close to a key)
 * - Board control delta (potential amber generation of both players)
 * - Threat removal (high-value opponent creatures)
 * - Action abilities as tactical plays
 *
 * Decision rationale is written to the game log so it can be inspected in verbose output.
 */
class TacticalAI(
    engineLibrary: CardLibrary,
    private val settings: AISettings = AISettings.DEFAULT
) : AIPlayer {

    /** What this AI reads cards from: the engine's library, with the tag changes of the `tags` setting when it has any. */
    private val library = engineLibrary.withTags(TagChanges.parse(settings.cards.tags))

    private val context = AiContext(library, settings)
    private val mulliganEvaluator = MulliganEvaluator(library, context.wipeValue, aoaKeyCheats = context.settings.keys.aoaKeyCheats, wcKeyCheats = context.settings.keys.wcKeyCheats)
    private val arise = AriseValuation(context)
    private val shuffle = ShuffleValuation(context)
    private val cardValue = CardPlayValuation(context, arise)
    private val combo = DamageComboPlanner(context)
    private val cardChoices = CardChoices(context, arise, cardValue)
    private val boardChoices = BoardChoices(context, shuffle, cardValue)
    private val amberMoves = AmberMoves(context)
    private val houseBan = HouseBanValuation(context)
    private val forcedHouse = ForcedHouseValuation(context)
    private val stuns = context.stunValue
    private val fights = FightScorer(context)
    private val reaps = ReapScorer(context, combo)
    private val creatureActions = CreatureActionScorer(context, reaps)
    private val returnValue = ReturnValuation(context, cardValue)
    private val artifacts = ArtifactScorer(context, cardValue, returnValue)
    private val houses = HouseScorer(context)
    private val discards = DiscardScorer(context, combo)
    private val turnOrder = TurnOrderPolicy(context)
    private val plays = PlayCardScorer(context, turnOrder, fights, cardValue, arise, shuffle, combo)

    override fun chooseArchivePickup(game: GameState): Boolean = cardChoices.archivePickup(game)

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    override fun chooseArchiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        if (!settings.picks.vezymaSelective) return super.chooseArchiveFromPlay(game, player, candidates)
        return boardChoices.archiveFromPlay(game, player, candidates)
    }

    override fun chooseMulligan(game: GameState, player: PlayerState): Boolean {
        if (!settings.cards.mulligan) return false
        // card ids, not copy keys: the same hand is sampled the same way however its copies are written
        val seed = player.hand.map(CardKey::id).hashCode().toLong() * 31 + player.library.size * 7 + player.index
        val v = mulliganEvaluator.evaluate(player.hand, player.library, settings.cards.mulliganMargin, seed, player.deck)
        game.log("${player.name}'s tactical AI ${if (v.mulligan) "mulligans" else "keeps"} " +
            "(hand=${format(v.handScore)}, expected after mulligan=${format(v.expected)})")
        return v.mulligan
    }

    override fun chooseReturnHouse(game: GameState, player: PlayerState, candidates: Map<House, List<String>>): House? =
        cardChoices.returnHouse(player, candidates)

    override fun chooseCopyTarget(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.copyTarget(game, player, options)

    override fun chooseInfurnacePurge(game: GameState, player: PlayerState): Pair<Boolean, List<String>>? =
        context.purge.infurnace(game, player)

    override fun chooseRecover(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.recover(player, options)

    override fun chooseDamageTarget(game: GameState, player: PlayerState, options: List<InPlayCard>, amount: Int,
                                    optional: Boolean): InPlayCard? =
        boardChoices.damageTarget(player, options, amount, optional)

    override fun chooseEnemyTarget(game: GameState, player: PlayerState, options: List<InPlayCard>, purpose: String): InPlayCard? =
        boardChoices.enemyTarget(options, purpose)

    override fun chooseDiscardArchive(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.discardArchive(player, options)

    override fun chooseDiscardReturn(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.discardReturn(game, player, options)

    override fun chooseShuffleTargets(game: GameState, player: PlayerState, friendly: List<InPlayCard>, enemy: List<InPlayCard>,
                                      friendlyCount: Int, enemyCount: Int): Pair<List<InPlayCard>, List<InPlayCard>>? =
        boardChoices.shuffleTargets(friendly, enemy, friendlyCount, enemyCount)

    override fun declinesOptionalFight(value: Double): Boolean = settings.combat.declineBadOptionalFight && value < 0

    /** The exalt hands the opponent an amber later: taken only while the higher key cost can stop a forge. */
    override fun declinesKeyTaxExalt(game: GameState, player: PlayerState): Boolean {
        if (!settings.cards.keyTaxExaltInCheck) return false
        val opponent = game.player(1 - player.index)
        // asked while a card resolves, so the cached cost can be out of date
        val cost = ForgeRules.BASE_KEY_COST + EffectRegistry.keyCostModifier(library, game, opponent)
        return opponent.amber < cost
    }

    override fun chooseBounce(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        boardChoices.bounce(game, player, candidates)

    override fun chooseCreature(game: GameState, player: PlayerState, purpose: String, candidates: List<InPlayCard>): InPlayCard? =
        when {
            purpose == "transporter-platform" ->
                if (settings.picks.returnByWorth) returnValue.best(game, player, candidates)?.first else null
            purpose == "exile" && settings.cards.giveAwayAmberValue > 0.0 ->
                context.creatureValue.creatureToGive(game, player, candidates)
                    ?.takeIf { context.creatureValue.amberRegained(game, player, it) > 0 }
            settings.picks.amberMoveTargets -> amberMoves.choose(player, purpose, candidates)
            else -> null
        }

    override fun chooseBonusIcon(game: GameState, player: PlayerState, current: BonusIcon, options: List<BonusIcon>): BonusIcon? {
        if (!settings.picks.bonusCaptureDenial || BonusIcon.CAPTURE !in options || player.creatures.isEmpty()) return null
        // Only where keeping the icon gains us amber or a card: damage is left to the default.
        if (current != BonusIcon.AMBER && current != BonusIcon.DRAW) return null
        val opponent = game.player(1 - player.index)
        val theirCost = ForgeRules.keyCost(library, game, opponent)
        val ourCost = ForgeRules.keyCost(library, game, player)
        val completesOurs = current == BonusIcon.AMBER && player.amber + 1 == ourCost
        return if (opponent.amber in theirCost..theirCost + 1 && !completesOurs) BonusIcon.CAPTURE else null
    }

    override fun chooseCreatureToReturn(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        boardChoices.creatureToReturn(player, candidates)

    override fun chooseFlank(player: PlayerState, cardId: String): Int? = boardChoices.flank(player, cardId)

    override fun choosePlayFromDiscard(game: GameState, player: PlayerState, candidates: List<String>): String? =
        boardChoices.playFromDiscard(game, player, candidates)

    override fun chooseReshuffleHouse(game: GameState, player: PlayerState, candidates: Map<House, List<String>>): House? {
        if (!context.settings.picks.recursionOneHouse) return null
        return candidates.maxByOrNull { (_, ids) -> ids.sumOf(arise::replayValue) }?.key
    }

    override fun chooseStunHouse(game: GameState, player: PlayerState): House? =
        if (settings.wipes.stunHouseSmart) stuns.best(game, player).house else null

    override fun chooseKeyforgeryHouse(game: GameState, namer: PlayerState, owner: PlayerState): House? {
        if (!settings.picks.keyforgeryNaming) return null
        val seen = (owner.discard + owner.purged).groupingBy { CardKey.id(it) }.eachCount().toMutableMap()
        (game.players.flatMap { it.cardsInPlay() + it.creatures.flatMap { c -> c.upgrades } })
            .filter { it.ownerIndex == owner.index }.forEach { seen.merge(it.cardId, 1, Int::plus) }
        val unseen = owner.deck.cards.filter { !it.isNonDeck }.groupBy { it.effectiveHouse }.mapValues { (_, cards) ->
            cards.sumOf { (it.count - (seen[it.cardId] ?: 0)).coerceAtLeast(0) }
        }
        return unseen.maxByOrNull { it.value }?.key
    }

    override fun chooseHouseBan(game: GameState, player: PlayerState): House? = houseBan.choose(game, player)

    override fun chooseForcedHouse(game: GameState, player: PlayerState): House? = forcedHouse.choose(game, player)

    override fun chooseArchiveCard(game: GameState, player: PlayerState, hand: List<String>): String? =
        cardChoices.archiveCard(game, player, hand)

    override fun chooseHandDiscard(game: GameState, player: PlayerState, hand: List<String>): String? =
        cardChoices.handDiscard(game, player, hand)

    override fun chooseTopCard(game: GameState, player: PlayerState, top: List<String>): String? =
        cardChoices.topCard(game, player, top)

    override fun chooseBeneathCard(game: GameState, hand: List<String>): String? = cardChoices.beneathCard(game, hand)

    override fun choose(game: GameState, actions: List<Action>): Action {
        require(actions.isNotEmpty()) { "No legal actions" }

        // One decision sees a settled board (nothing mutates while scoring), so the key-cost
        // cache is valid across every read within it: start it fresh in case a mutation happened
        // since the last decision without a settlement (chooser hooks, effect plays).
        game.players.forEach { it.keyCostModifierCache = null }
        context.creatureValue.game = game

        val chooseHouseActions = actions.filterIsInstance<ChooseHouseAction>()
        if (chooseHouseActions.isNotEmpty()) {
            return chooseHouse(game, chooseHouseActions)
        }

        return chooseMainPhaseAction(game, actions)
    }

    private fun chooseHouse(game: GameState, actions: List<ChooseHouseAction>): Action {
        val scored = actions.map { it to houses.score(game, it.house) }
        val notes = scored.filter { it.second.situation.isNotEmpty() }.map { (_, s) -> "${s.house}[${s.situation}]" }
        val action = scored.maxBy { it.second.score }.first
        val player = game.activePlayer()
        val opponent = game.opponent()

        val details = scored.joinToString(", ") { (_, s) -> "${s.house}=${format(s.score)}" }
        game.log("${player.name}'s tactical AI chooses ${action.house} ($details)" +
            (if (notes.isNotEmpty()) " situation: " + notes.joinToString("; ") else "") +
            " [amber ${player.amber}-${opponent.amber}, keys ${player.keys}-${opponent.keys}, creatures ${player.creatures.size}-${opponent.creatures.size}]")
        return action
    }

    private fun chooseMainPhaseAction(game: GameState, allActions: List<Action>): Action {
        // A creature that may be played as an upgrade is one only when its creature play is not legal (Quixxle Stone, Lifeward,
        // Grommid ...): the body is worth more than the upgrade text (paired A/B, see batch 109 in docs/fidelity/anomaly-fix-log.md).
        val creatureCards = allActions.filterIsInstance<PlayCardAction>().filter { !it.asUpgrade }.map { it.cardId }.toSet()
        val actions = allActions.filterNot {
            it is PlayCardAction && it.asUpgrade && (!settings.cards.playAsUpgrade || it.cardId in creatureCards)
        }
        val scored = actions.map { scoreAction(game, it) }
        val best = turnOrder.pickBest(scored)
        val runnerUp = scored.filter { it.action != best.action }.maxByOrNull { it.score }

        val player = game.activePlayer()
        val runnerUpText = runnerUp?.let { ", runner-up ${formatAction(it.action)}=${format(it.score)}" } ?: ""
        game.log("${player.name}'s tactical AI: ${best.rationale} (score=${format(best.score)}$runnerUpText)")

        return best.action
    }

    private fun scoreUseCreature(game: GameState, action: UseCreatureAction): ScoredAction = when (action.useType) {
        is ReapUse -> reaps.score(game, action)
        is FightUse -> fights.scoreWithFightAmber(game, action)
        is ActionAbilityUse -> creatureActions.score(game, action)
        is RemoveStunUse -> ScoredAction(action, 0.3, "remove stun")
    }

    private fun scoreAction(game: GameState, action: Action): ScoredAction {
        return when (action) {
            is PlayCardAction -> plays.score(game, action)
            is UseCreatureAction -> scoreUseCreature(game, action)
            is UseArtifactAction -> artifacts.score(game, action)
            is DiscardAction -> discards.score(game, action)
            is EndTurnAction -> ScoredAction(action, 0.0, "end turn")
            else -> ScoredAction(action, 0.0, "unknown action")
        }
    }

    private fun formatAction(action: Action): String = when (action) {
        is PlayCardAction -> "play ${CardKey.id(action.cardId)}"
        is UseCreatureAction -> when (action.useType) {
            is ReapUse -> "reap"
            is FightUse -> "fight"
            is ActionAbilityUse -> "ability"
            is RemoveStunUse -> "unstun"
        }
        is UseArtifactAction -> "artifact ability"
        is DiscardAction -> "discard"
        is EndTurnAction -> "end turn"
        is ChooseHouseAction -> "house ${action.house}"
    }

}
