package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.engine.dsl.StealAmber
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.ai.tactical.*
import com.aember.analyzer.domain.ai.tactical.choices.*
import com.aember.analyzer.domain.ai.tactical.use.*
import com.aember.analyzer.domain.ai.tactical.valuation.*
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.*
import com.aember.analyzer.domain.engine.model.*
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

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
    private val library: CardLibrary,
    private val settings: AISettings = AISettings.DEFAULT
) : AIPlayer {

    private val context = AiContext(library, settings)
    private val situational = context.situational
    private val traits = context.traits
    private val playTiming = context.knowledge.playTiming
    private val damageCombo = context.knowledge.damageCombo
    private val mulliganEvaluator = MulliganEvaluator(library, situational)
    private val arise = AriseValuation(context)
    private val shuffle = ShuffleValuation(context)
    private val cardValue = CardPlayValuation(context, arise)
    private val combo = DamageComboPlanner(context)
    private val cardChoices = CardChoices(context, arise, cardValue)
    private val boardChoices = BoardChoices(context, shuffle)
    private val fights = FightScorer(context)
    private val reaps = ReapScorer(context, combo)
    private val creatureActions = CreatureActionScorer(context, reaps)
    private val artifacts = ArtifactScorer(context, cardValue)

    override fun chooseArchivePickup(game: GameState): Boolean = cardChoices.archivePickup(game)

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    override fun chooseArchiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        if (!settings.picks.vezymaSelective) return super.chooseArchiveFromPlay(game, player, candidates)
        return boardChoices.archiveFromPlay(game, player, candidates)
    }

    /** Psychic Network / Yxili Marauder count ready creatures: ahead of the reaps when that pays, else not wasted. */
    private fun readyCountAdjust(player: PlayerState, opponent: PlayerState, catalog: CatalogCard): Double {
        val ready = player.creatures.count { !it.exhausted && it.house == catalog.house }
        return ScoringFormulas.readyCountAdjust(ready, opponent.amber, catalog.type, settings.cards)
    }

    /**
     * Masterplan tucks a key cheat (human logs, Torsen vs Ingrid: 3 of 5 Key Charge forges came
     * from beneath Masterplan): it waits there without a hand slot and its Omni plays it in any house.
     */
    override fun chooseMulligan(game: GameState, player: PlayerState): Boolean {
        if (!settings.cards.mulligan) return false
        val seed = player.hand.hashCode().toLong() * 31 + player.library.size * 7 + player.index
        val v = mulliganEvaluator.evaluate(player.hand, player.library, settings.cards.mulliganMargin, seed)
        game.log("${player.name}'s tactical AI ${if (v.mulligan) "mulligans" else "keeps"} " +
            "(hand=${format(v.handScore)}, expected after mulligan=${format(v.expected)})")
        return v.mulligan
    }

    override fun chooseReturnHouse(game: GameState, player: PlayerState, candidates: Map<House, List<String>>): House? =
        cardChoices.returnHouse(player, candidates)

    override fun chooseCopyTarget(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.copyTarget(game, player, options)

    override fun chooseDiscardReturn(game: GameState, player: PlayerState, options: List<String>): String? =
        cardChoices.discardReturn(game, player, options)

    override fun chooseShuffleTargets(game: GameState, player: PlayerState, friendly: List<InPlayCard>, enemy: List<InPlayCard>,
                                      friendlyCount: Int, enemyCount: Int): Pair<List<InPlayCard>, List<InPlayCard>>? =
        boardChoices.shuffleTargets(friendly, enemy, friendlyCount, enemyCount)

    override fun chooseArchiveCard(game: GameState, player: PlayerState, hand: List<String>): String? =
        cardChoices.archiveCard(game, player, hand)

    override fun chooseBeneathCard(game: GameState, hand: List<String>): String? = cardChoices.beneathCard(game, hand)

    /** Penalty when the play does not pay: the opponent must lead by at least the tax. */
    private fun leaveStealPenalty(game: GameState, player: PlayerState, id: String): Double {
        val tax = traits.leaveStealTax(id) ?: return 0.0
        val opp = game.opponent(player).amber
        val ok = if (settings.cards.leaveStealNeedsLead) opp - player.amber >= tax else opp >= tax
        return if (ok) 0.0 else settings.cards.leaveStealPenalty
    }

    override fun choose(game: GameState, actions: List<Action>): Action {
        require(actions.isNotEmpty()) { "No legal actions" }

        val chooseHouseActions = actions.filterIsInstance<ChooseHouseAction>()
        if (chooseHouseActions.isNotEmpty()) {
            return chooseHouse(game, chooseHouseActions)
        }

        return chooseMainPhaseAction(game, actions)
    }

    private fun chooseHouse(game: GameState, actions: List<ChooseHouseAction>): Action {
        val scored = actions.map { ScoredAction(it, scoreHouse(game, it.house), "score=${format(scoreHouse(game, it.house))}") }
        val notes = actions.mapNotNull { a ->
            houseSituation(game, a.house).second.takeIf { it.isNotEmpty() }?.let { "${a.house}[$it]" }
        }
        val best = scored.maxBy { it.score }
        val action = best.action as ChooseHouseAction
        val player = game.activePlayer()

        val details = scored.joinToString(", ") { "${(it.action as ChooseHouseAction).house}=${format(it.score)}" }
        game.log("${player.name}'s tactical AI chooses ${action.house} ($details)" +
            (if (notes.isNotEmpty()) " situation: " + notes.joinToString("; ") else "") +
            " [amber ${player.amber}-${game.opponent().amber}, keys ${player.keys}-${game.opponent().keys}, creatures ${player.creatures.size}-${game.opponent().creatures.size}]")
        return action
    }

    private fun chooseMainPhaseAction(game: GameState, actions: List<Action>): Action {
        val scored = actions.map { scoreAction(game, it) }
        var best = scored.maxBy { it.score }
        if (settings.cards.alphaOmegaOrder && endsStepAfterPlay(best.action)) {
            // Omega ends the step: everything else worth doing goes first.
            val first = scored.filter { it.action !is EndTurnAction && it.score > 0.0 && !endsStepAfterPlay(it.action) && !sameCard(it.action, best.action) }
                .maxByOrNull { it.score }
            if (first != null) best = first
        }
        val runnerUp = scored.filter { it.action != best.action }.maxByOrNull { it.score }

        val player = game.activePlayer()
        val runnerUpText = runnerUp?.let { ", runner-up ${formatAction(it.action)}=${format(it.score)}" } ?: ""
        game.log("${player.name}'s tactical AI: ${best.rationale} (score=${format(best.score)}$runnerUpText)")

        return best.action
    }

    /** An Omega play that can wait (an Alpha one cannot: it is now or not this turn). */
    private fun endsStepAfterPlay(action: Action) =
        action is PlayCardAction && traits.hasKeyword(action.cardId, "omega") && !traits.hasKeyword(action.cardId, "alpha")

    private fun sameCard(action: Action, play: Action) =
        action is DiscardAction && play is PlayCardAction && action.cardId == play.cardId

    /**
     * Score change for Alpha cards ([AISettings.alphaOmegaOrder]). [score] is the normal play score,
     * [wasted] that another rule already found the play pointless.
     */
    private fun alphaAdjust(game: GameState, cardId: String, score: Double, wasted: Boolean): Double {
        if (!settings.cards.alphaOmegaOrder || game.actionsThisPhase > 0 || !traits.hasKeyword(cardId, "alpha")) return score
        val player = game.activePlayer()
        val opponent = game.opponent()
        // Binate Rupture doubles both pools: only good when ours is bigger and theirs does not reach a forge.
        if (cardId == "binate-rupture") {
            val cost = ForgeRules.keyCost(library, game, opponent)
            val gives = opponent.amber < cost && opponent.amber * 2 >= cost
            return if (player.amber > opponent.amber && !gives) score + settings.cards.alphaFirstBonus else -1.0
        }
        if (traits.hasKeyword(cardId, "omega")) {
            val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect as? StealAmber ?: return score
            val stolen = minOf(effect.amount, opponent.amber)
            val cost = ForgeRules.keyCost(library, game, opponent)
            val denies = opponent.amber >= cost && opponent.amber - stolen < cost
            val house = player.activeHouse
            val reapers = player.creatures.count { it.house == house && !it.exhausted && !it.stun }
            val others = player.hand.count { it != cardId && library.cardData(it)?.house == house }
            // A steal is worth twice its amber (theirs down, ours up).
            return if (denies || stolen * 2 > reapers + others * 0.5) score + settings.cards.alphaFirstBonus else -1.0
        }
        return if (!wasted && score > settings.core.discardWeight) score + settings.cards.alphaFirstBonus else score
    }

    private fun scoreHouse(game: GameState, house: House): Double {
        val player = game.activePlayer()

        // Cards in hand that can be played this turn
        val playableCards = player.hand.count { cardId ->
            val card = player.deck.cards.find { it.cardId == cardId }
            card?.effectiveHouse == house
        }

        // Creatures in hand of this house (future tempo)
        val creaturesInHand = player.hand.count { cardId ->
            val deckCard = player.deck.cards.find { it.cardId == cardId }
            val catalog = library.cardData(cardId)
            deckCard?.effectiveHouse == house && catalog?.type == CardType.CREATURE
        }

        // Unexhausted creatures of this house that can act
        val activeCreatures = player.creatures.count {
            !it.exhausted && !it.stun && it.house == house
        }

        // Artifacts of this house with usable abilities
        val activeArtifacts = player.artifacts.count {
            !it.exhausted && it.house == house
        }

        val chainSynergy = hasHouseChainSynergy(player, house)

        val baseScore = playableCards * settings.core.playCardWeight +
            activeCreatures * (settings.core.reapWeight + settings.core.fightWeight) * 0.5 +
            creaturesInHand * settings.core.playCardWeight * 0.7 +
            activeArtifacts * settings.core.actionAbilityWeight

        // Small flat penalty for houses that offer plays but no creatures, unless the hand
        // has chain synergy (e.g. Library Access) that makes the turn productive anyway.
        val hasNoTempo = activeCreatures == 0 && creaturesInHand == 0
        val setupPenalty = if (hasNoTempo && !chainSynergy && playableCards > 0) -0.25 * playableCards else 0.0

        val situation = if (settings.house.houseSituational) houseSituation(game, house).first else 0.0
        return (baseScore + setupPenalty + situation).coerceAtLeast(0.0)
    }

    private fun houseSituation(game: GameState, house: House): Pair<Double, String> {
        if (!settings.house.houseSituational) return 0.0 to ""
        val player = game.activePlayer()
        val opponent = game.opponent()
        val keyCost = ForgeRules.keyCost(library, game, player)
        val hand = player.hand.mapNotNull { id ->
            val dc = player.deck.cards.find { it.cardId == id }
            val cat = library.cardData(id)
            if (dc?.effectiveHouse == house && cat != null) id to cat else null
        }
        val notes = mutableListOf<String>()
        var total = 0.0

        // 1. Key proximity: ready reapers + amber icons that can fund a key.
        val reapers = player.creatures.count { !it.exhausted && !it.stun && it.house == house }
        val pips = hand.sumOf { it.second.amber }
        val expected = reapers + pips
        if (expected > 0 && player.amber < keyCost) {
            var bonus = expected * settings.house.houseAmberWeight * (player.amber.toDouble() / keyCost)
            if (player.amber + expected >= keyCost) bonus += settings.house.houseKeyBonus
            if (bonus > 0) { total += bonus; notes += "key+${format(bonus)}(reap $reapers pips $pips)" }
        }

        // 2. Race: steal / capture / denial when the opponent leads or threatens a key.
        val threatensKey = opponent.amber >= keyCost - 2
        val behind = opponent.keys > player.keys || opponent.amber > player.amber + 2
        if ((threatensKey || behind) && opponent.amber > 0) {
            val factor = if (threatensKey) 1.0 else 0.5
            val denial = hand.count { (_, cat) ->
                val txt = cat.text.lowercase()
                situational.amberControlThreat(cat) > 0 ||
                    (settings.house.houseDenialSymbol && CardTraits.symbolAmberDenial(txt)) ||
                    Regex("cannot (fight|use|play|choose|forge)|must choose|skip").containsMatchIn(txt)
            }
            if (denial > 0) {
                val bonus = denial * settings.house.houseDenialBonus * factor
                total += bonus; notes += "deny+${format(bonus)}($denial)"
            }
        }

        // 2b. "Steal all but N" cards (Too Much to Protect) are worth what they would take: a house choice
        // that lets the opponent keep a 10+ bank while the card sits in hand is a missed turn.
        if (settings.house.houseStealAware) {
            val allBut = Regex("steal all but (\\d+)")
            var stealable = 0
            hand.forEach { (_, cat) ->
                val keep = allBut.find(cat.text.lowercase())?.groupValues?.get(1)?.toIntOrNull()
                if (keep != null) stealable += (opponent.amber - keep).coerceAtLeast(0)
            }
            if (stealable > 0) {
                val bonus = minOf(settings.house.houseStealCap, stealable * settings.house.houseStealWeight)
                total += bonus; notes += "steal+${format(bonus)}($stealable)"
            }
        }

        // 3. Threat: removal and favorable wipes when the enemy board outweighs ours.
        val enemyWorth = opponent.creatures.sumOf { situational.creatureWorth(it) }
        val ownWorth = player.creatures.sumOf { situational.creatureWorth(it) }
        val pressure = (enemyWorth - ownWorth).coerceAtLeast(0.0)
        var threat = 0.0
        hand.forEach { (id, cat) ->
            val tag = situational.tagFor(cat)
            if (tag != null && settings.wipes.situationalValuation) {
                val net = if (tag == SituationalTag.WIPE_FULL) situational.wipeDelta(game, tag, id)
                else situational.wipeImpact(id, game)?.let { it.first - it.second } ?: 0.0
                val chainNet = net - situational.wipeChainCost(id)
                if (chainNet > 0) threat += minOf(settings.wipes.wipeFavorCap, chainNet * settings.wipes.wipeFavorBonus)
            } else {
                val txt = cat.text.lowercase()
                val removal = txt.contains("destroy a creature") || Regex("deal \\d+<d>").containsMatchIn(txt) ||
                    txt.contains("return an enemy creature") || txt.contains("stun")
                if (removal && opponent.creatures.isNotEmpty()) {
                    threat += minOf(settings.house.houseThreatCap, pressure * settings.house.houseThreatWeight)
                }
            }
        }
        if (settings.wipes.bounceCaptured) {
            val bounce = hand.sumOf { (id, _) -> situational.bounceValue(id, game) }
            if (bounce > 0) { threat += bounce }
        }
        if (threat > 0) { total += threat; notes += "threat+${format(threat)}" }

        // 4. Dead cards: effects that cannot do anything right now do not count as a playable card.
        var dead = 0.0
        hand.forEach { (id, cat) ->
            var d = ScoringFormulas.opponentAmberPenalty(cat, opponent.amber, settings.keys) + removalPenalty(cat, game)
            val tag = situational.tagFor(cat)
            if (tag != null && settings.wipes.situationalValuation) {
                val net = if (tag == SituationalTag.WIPE_FULL) situational.wipeDelta(game, tag, id)
                else situational.wipeImpact(id, game)?.let { it.first - it.second } ?: 0.0
                if (net <= 0) d += 0.5
            }
            dead += d
        }
        if (dead > 0) { total -= dead * settings.core.playCardWeight; notes += "dead-${format(dead * settings.core.playCardWeight)}" }
        return total to notes.joinToString(" ")
    }

    private fun hasHouseChainSynergy(player: PlayerState, house: House): Boolean {
        return player.hand.any { cardId ->
            val deckCard = player.deck.cards.find { it.cardId == cardId }
            val catalog = library.cardData(cardId)
            if (deckCard?.effectiveHouse != house || catalog == null) return@any false
            val text = catalog.text.lowercase()
            (text.contains("each time you play") && text.contains("draw a card")) ||
                text.contains("play the top card of your deck")
        }
    }

    private fun scoreUseCreature(game: GameState, action: UseCreatureAction): ScoredAction = when (action.useType) {
        is ReapUse -> reaps.score(game, action)
        is FightUse -> fights.scoreWithFightAmber(game, action)
        is ActionAbilityUse -> creatureActions.score(game, action)
        is RemoveStunUse -> ScoredAction(action, 0.3, "remove stun")
    }

    private fun removalPenalty(catalog: CatalogCard, game: GameState): Double =
        ScoringFormulas.removalTargetPenalty(catalog, game.players.sumOf { it.creatures.size }, game.opponent().creatures.size)

    private fun sameHouseInHand(player: PlayerState, house: House): Int =
        player.hand.count { cardId -> player.deck.cards.find { it.cardId == cardId }?.effectiveHouse == house }

    private fun scoreAction(game: GameState, action: Action): ScoredAction {
        return when (action) {
            is PlayCardAction -> scorePlayCard(game, action)
            is UseCreatureAction -> scoreUseCreature(game, action)
            is UseArtifactAction -> artifacts.score(game, action)
            is DiscardAction -> scoreDiscard(game, action)
            is EndTurnAction -> ScoredAction(action, 0.0, "end turn")
            else -> ScoredAction(action, 0.0, "unknown action")
        }
    }

    /**
     * Where an upgrade goes (owner, Jammer Pack: it must sit on an elusive / powerful creature, the aura dies with the host).
     * Static upgrades value the host's expected lifetime (elusive, power, armor, not stunned); upgrades granting a Reap:
     * ability also want a creature that can reap this turn. Relative to the mean of our creatures, so the play level
     * against discarding is unchanged.
     */
    private fun upgradeTargetAdjust(player: PlayerState, catalog: CatalogCard, targetId: String?): Double {
        val target = player.creatures.firstOrNull { it.instanceId == targetId } ?: return 0.0
        val reapUpgrade = Regex("gains,?\\s*[\u201c\"]?\\s*(Reap|Fight/Reap)", RegexOption.IGNORE_CASE).containsMatchIn(catalog.text)
        fun score(c: InPlayCard) = ScoringFormulas.upgradeHostScore(c, reapUpgrade, settings.picks)
        return score(target) - player.creatures.map(::score).average()
    }

    /**
     * "Purge each friendly <house> creature, steal 1 per creature" (One Last Job): the owner never plays it with those
     * creatures on board, they are worth more than the one-off steal. Penalty = what is given up minus what is stolen.
     */
    private fun purgeOwnApplies(player: PlayerState): Boolean =
        settings.cards.purgeOwnDecks == "*" || settings.cards.purgeOwnDecks.split('|').any { it.isNotBlank() && player.deck.name.contains(it, ignoreCase = true) }

    private fun purgeOwnPenalty(game: GameState, player: PlayerState, cardId: String): Double {
        val purge = traits.playEffect(cardId)?.let(traits::purgeOwnEffect) ?: return 0.0
        val victims = player.creatures.filter { it.house == purge.house }
        if (victims.isEmpty()) return 0.0
        val lost = victims.sumOf { settings.cards.purgeOwnCreatureValue + situational.creatureWorth(it) }
        val gained = minOf(victims.size, game.opponent().amber).toDouble()
        return maxOf(0.0, lost - gained)
    }

    /**
     * Dimension Door turns the reaps still to come into steals, so it is worth playing only once the opponent's
     * bank covers every creature left to reap (before that, reap normally first: a reap past their bank pays
     * nothing). It then jumps ahead of reaping; with nothing to gain it is left as discard fodder.
     */
    private fun reapStealAdjust(game: GameState, player: PlayerState): Double {
        val reapers = player.creatures.count { !it.exhausted && !it.stun && it.house == player.activeHouse }
        val worthIt = !player.reapAmberStolenFromOpponent && reapers > 0 &&
            game.opponent(player).amber >= reapers && !game.opponent(player).amberCannotBeStolen
        return ScoringFormulas.reapStealAdjust(worthIt, reapers, settings.combat)
    }

    /**
     * A card that lets creatures fight is worth the ready creatures it newly enables; one that pays for fights,
     * the ready creatures that can already fight. Either way only fights worth taking count, and with none the
     * card is left as discard fodder.
     */
    private fun fightTimingAdjust(game: GameState, player: PlayerState, cardId: String, catalog: CatalogCard): Double {
        val allowance = traits.fightAllowance(cardId)
        val opens = allowance.opens
        val fighters = player.creatures.filter { creature ->
            val canAlready = creature.house == player.activeHouse || player.allMayFightThisTurn ||
                creature.house == player.mayFightHouseThisTurn
            !creature.exhausted && !creature.stun && canAlready != opens && fights.hasWorthwhileFight(game, creature, if (opens) 0 else 1)
        }
        val count = if (allowance.oneHouse) fighters.groupingBy { it.house }.eachCount().values.maxOrNull() ?: 0 else fighters.size
        return when {
            count > 0 -> settings.combat.fightTimingBonus + 0.5 * (count - 1)
            catalog.type == CardType.ACTION -> -settings.combat.fightTimingWastePenalty
            else -> 0.0
        }
    }

    private fun scorePlayCard(game: GameState, action: PlayCardAction): ScoredAction {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val catalog = library.cardData(action.cardId)
            ?: return ScoredAction(action, 0.0, "play unknown card")

        val base = when (catalog.type) {
            CardType.CREATURE -> 1.0 + (catalog.power ?: 0) * 0.05
            CardType.ARTIFACT -> 0.8
            CardType.ACTION -> 1.0 + catalog.amber * 0.3
            CardType.UPGRADE -> 0.6
            else -> 0.5
        }

        // Slightly prefer cards that help forge when close
        val forgeBonus = ScoringFormulas.forgeBonus(player.amber, catalog.amber, settings.core)

        // Contextual penalty: effects that steal/capture/force opponent to lose amber are
        // wasted when the opponent has no amber.
        val opponentAmberPenalty = ScoringFormulas.opponentAmberPenalty(catalog, opponent.amber, settings.keys)

        // Bonus for cards that get stronger with more cards of the same house in hand.
        val chainBonus = ScoringFormulas.chainSynergyBonus(catalog, sameHouseInHand(player, catalog.house))

        // Cards that cost our own amber to play (Truebaru: "you must lose 3A"): the amber is
        // valued like reversed pips, and spoiling a forge that was affordable costs extra.
        // Key cheats lose 1A too but pay it back with their forge (keyCheatBonus).
        val selfCostPenalty = if (settings.keys.selfAmberCost && situational.keyCheatNeed(action.cardId, game, player) == null) {
            val cost = traits.selfAmberCost(action.cardId)
            if (cost <= 0) 0.0 else {
                val keyCost = ForgeRules.keyCost(library, game, player)
                val spoilsForge = player.amber >= keyCost && player.amber - cost < keyCost
                cost * settings.keys.selfAmberCostPerAmber + (if (spoilsForge) settings.keys.selfAmberCostForgePenalty else 0.0)
            }
        } else 0.0

        // Penalty for removal cards that lack enough targets.
        val removalPenalty = removalPenalty(catalog, game)

        // Placement bonus: high-value creatures next to protectors are more survivable.
        val placementBonus = scoreCreaturePlacement(action, catalog, player)
        val bounceBonus = if (settings.wipes.bounceCaptured) situational.bounceValue(action.cardId, game) else 0.0
        // Arise! has no amber pip and always costs a chain: with no creature in the discard pile it is dead weight
        // (owner: discarded quite often).
        val ariseEmpty = if (settings.picks.ariseDiscardWhenDead && traits.isAriseCard(action.cardId)) {
            val (now, withWipe) = arise.worth(game, player)
            when {
                withWipe < settings.picks.ariseMinValue -> settings.picks.ariseEmptyPenalty   // dead card: discard it
                now < settings.picks.ariseMinValue -> settings.picks.ariseWaitPenalty         // only good after the wipe: wipe first
                else -> 0.0
            }
        } else 0.0
        val bankRisk = if (settings.keys.bankRestraint && catalog.amber > 0) situational.bankExposurePenalty(game, player, catalog.amber) else 0.0

        // Waste avoidance (Phase 6a): wiping while our own board is worth more than
        // the enemy's throws the card away; into an empty enemy board it is a pure waste.
        val wipeWastePenalty = if (settings.wipes.situationalValuation && settings.wipes.wipeWasteAvoidance) {
            situational.tagFor(catalog)?.let { tag ->
                WipeJudge.penalty(
                    WipeBoard(
                        tag, situational.wipeDelta(game, tag, action.cardId), situational.wipeImpact(action.cardId, game),
                        situational.wipeChainCost(action.cardId), opponent.creatures.size, player.creatures.size,
                        catalog.type == CardType.ACTION
                    ),
                    settings.wipes
                )
            } ?: 0.0
        } else 0.0

        // A key cheat that forges right now is worth far more than a generic action.
        val cheatNeed = situational.keyCheatNeed(action.cardId, game, player)
        val keyCheatBonus = if (cheatNeed != null && player.amber >= cheatNeed) settings.keys.keyCheatPlayBonus else 0.0

        // Chota Hazri without the amber to forge is a key cheat, not a body: hold it like Key Charge.
        val chotaHoldPenalty = if (settings.keys.chotaHoldAsKeyCheat && action.cardId == "chota-hazri" &&
            cheatNeed != null && player.amber < cheatNeed) 10.0 else 0.0

        // Full Moon / Hunting Witch pay per creature played afterwards: play them first.
        val sequencingBonus = if (settings.cards.creatureTriggerSequencing && playTiming.has(action.cardId, PlayTiming.BEFORE_CREATURES)) {
            val others = player.hand.count { id ->
                id != action.cardId && library.cardData(id)?.let { it.type == CardType.CREATURE && it.house == player.activeHouse } == true
            }
            minOf(settings.cards.creatureTriggerBonusCap, others * settings.cards.creatureTriggerBonus)
        } else 0.0

        // Hand-size draws (Battle Fleet) go before a Key Abduction that cannot forge yet; the Abduction waits for them.
        val abductionWaiting = player.hand.any { id ->
            id == "key-abduction" && situational.keyCheatNeed(id, game, player)?.let { player.amber < it } == true
        }
        val drawBeforeCheat = if (settings.keys.drawBeforeCheat && abductionWaiting &&
            playTiming.has(action.cardId, PlayTiming.BEFORE_KEY_CHEAT)) settings.keys.drawBeforeCheatBonus else 0.0
        val abductionWaitsForDraw = if (settings.keys.drawBeforeCheat && action.cardId == "key-abduction" &&
            cheatNeed != null && player.amber < cheatNeed &&
            player.hand.any { it != action.cardId && playTiming.has(it, PlayTiming.BEFORE_KEY_CHEAT) &&
                library.cardData(it)?.house == player.activeHouse }) settings.keys.drawBeforeCheatBonus else 0.0

        // Effervescent Principle halves BOTH banks (losses rounded down) and gives us a chain: it is a swing card.
        val halvingAdjust = if (settings.keys.halvingGate && action.cardId == "effervescent-principle") {
            ScoringFormulas.halvingAdjust(opponent.amber, player.amber, settings.keys)
        } else 0.0

        // Jammer Pack: +2 key cost. Worth most when the opponent could forge now and not after it.
        val jammerAdjust = if (settings.keys.jammerTiming && action.cardId == "jammer-pack") {
            ScoringFormulas.jammerAdjust(opponent.amber, ForgeRules.keyCost(library, game, opponent), settings.keys)
        } else 0.0

        // Control cards with an unmet condition are held (play score drops below ending the turn).
        val conditional = if (settings.keys.conditionalHold) situational.conditionalCard(action.cardId, game, player) else null
        val conditionalPenalty = if (conditional != null && !conditional.useful && conditional.worthHolding) base + settings.keys.conditionalHoldKeep
            else if (conditional != null && !conditional.useful) 1.0
            else -(conditional?.playBonus ?: 0.0)

        // Key Abduction bounces every Mars creature (ours included). Without a forge it is only worth
        // its amber icon, so it is played only while the bounce does not cost us more than it costs them.
        val abductionPenalty = if (action.cardId == "key-abduction" && cheatNeed != null && player.amber < cheatNeed) {
            val own = player.creatures.count { it.house == com.aember.analyzer.domain.model.House.MARS }
            val enemy = opponent.creatures.count { it.house == com.aember.analyzer.domain.model.House.MARS }
            (0.5 * (own - enemy)).coerceIn(0.0, base + 0.3)
        } else 0.0

        // Grommid forbids our own creature plays: every other creature in hand becomes dead weight
        // (the AI used to discard whole hands of Mars creatures after playing it).
        val selfBanPenalty = if (action.cardId == "grommid") {
            val stuck = traits.otherCreaturesIn(player.hand, action.cardId)
            // Squawker readies it this turn for an early fight, so the ban is expected to be short.
            val exit = if (settings.cards.grommidExit && player.hand.contains("squawker") && player.activeHouse == House.MARS) settings.cards.grommidSquawkerShare else 1.0
            val ban = (0.2 * stuck * exit).coerceAtMost(base + 0.2)
            ban + grommidTimingPenalty(game, player, action.cardId)
        } else 0.0

        val shuffleInfo = if (settings.picks.shuffleSmart && catalog.type == CardType.ACTION && traits.isShuffleCard(action.cardId))
            shuffle.adjust(game, player, opponent) else null
        val shuffleAdj = shuffleInfo?.first ?: 0.0

        val mimicryInfo = if (settings.picks.mimicryHold && action.cardId == "mimicry") cardValue.mimicryAdjust(game, player) else null
        val comboInfo = if (settings.wipes.damagerCombo) combo.adjust(game, player, action.cardId) else null
        val leaveStealCost = if (settings.cards.leaveStealGate) leaveStealPenalty(game, player, action.cardId) else 0.0
        val avoidPenalty = if (settings.cards.avoidPlays.isNotEmpty() && action.cardId in settings.cards.avoidPlays.split('|')) 20.0 else 0.0

        val upgradeAdj = if (settings.picks.upgradeTargeting && catalog.type == CardType.UPGRADE) upgradeTargetAdjust(player, catalog, action.targetCreatureId) else 0.0

        val playEffect = traits.playEffect(action.cardId)
        val ownOnly = settings.cards.ownRemovalGuard && playEffect != null && RemovalTargets.onlyOwn(playEffect, game, player)
        val ownOnlyPenalty = if (ownOnly) settings.cards.ownRemovalPenalty else 0.0
        val reapSteal = if (settings.combat.reapStealTiming && playEffect != null && traits.opensReapSteal(playEffect))
            reapStealAdjust(game, player) else null

        val readyCount = if (settings.cards.useCountTiming && playTiming.has(action.cardId, PlayTiming.BEFORE_USE))
            readyCountAdjust(player, opponent, catalog) else 0.0

        val fightAdj = if (settings.combat.fightTiming && playTiming.has(action.cardId, PlayTiming.BEFORE_FIGHT))
            fightTimingAdjust(game, player, action.cardId, catalog) else 0.0

        val purgeOwn = if (settings.cards.purgeOwnCreatures && purgeOwnApplies(player)) purgeOwnPenalty(game, player, action.cardId) else 0.0

        val plain = (base - purgeOwn + upgradeAdj + shuffleAdj + (mimicryInfo?.first ?: 0.0) + (comboInfo?.first ?: 0.0) - leaveStealCost - avoidPenalty - selfBanPenalty - abductionPenalty - conditionalPenalty + keyCheatBonus + forgeBonus + chainBonus - opponentAmberPenalty - removalPenalty + placementBonus + bounceBonus - bankRisk - ariseEmpty - wipeWastePenalty - chotaHoldPenalty + sequencingBonus + drawBeforeCheat - abductionWaitsForDraw - halvingAdjust + jammerAdjust - selfCostPenalty - ownOnlyPenalty + (reapSteal ?: 0.0) + readyCount + fightAdj) * settings.core.playCardWeight
        val wasted = opponentAmberPenalty > 0 || removalPenalty > 0 || conditionalPenalty > 0 || wipeWastePenalty > 0 || ownOnly
        val score = alphaAdjust(game, action.cardId, plain, wasted)
        val rationale = buildString {
            append("play ${catalog.name} (${catalog.type}, base=${format(base)}, forgeBonus=${format(forgeBonus)})")
            if (chotaHoldPenalty > 0) append(", chotaHeldAsKeyCheat(amber ${player.amber} < need $cheatNeed)")
            if (sequencingBonus > 0) append(", sequencingBonus=${format(sequencingBonus)}")
            if (keyCheatBonus > 0) append(", keyCheatBonus=${format(keyCheatBonus)}")
            if (conditional != null) append(", conditional[${conditional.note}, useful=${conditional.useful}]")
            if (chainBonus > 0) append(", chainBonus=${format(chainBonus)}")
            if (opponentAmberPenalty > 0) append(", oppAmberPenalty=${format(opponentAmberPenalty)}")
            if (removalPenalty > 0) append(", removalPenalty=${format(removalPenalty)}")
            if (placementBonus != 0.0) append(", placementBonus=${format(placementBonus)}")
            if (bounceBonus != 0.0) append(", bounce=${format(bounceBonus)}")
            if (bankRisk > 0.0) append(", bankRisk=${format(bankRisk)}")
            if (ariseEmpty > 0.0) append(", deadArise=${format(ariseEmpty)}")
            if (settings.wipes.situationalValuation && situational.tagFor(catalog) != null) {
                val impact = situational.wipeImpact(action.cardId, game)
                append(", wipe[creatures own=${player.creatures.size} enemy=${opponent.creatures.size}")
                if (impact != null) append(", hitsEnemy=${format(impact.first)} hitsOwn=${format(impact.second)}")
                append("]")
            }
            if (wipeWastePenalty > 0) append(", wipeWaste=${format(wipeWastePenalty)}")
            if (selfCostPenalty > 0) append(", selfAmberCost=${format(selfCostPenalty)}")
            if (leaveStealCost > 0) append(", traits.leaveStealTax(opponent lead ${opponent.amber - player.amber} < ${traits.leaveStealTax(action.cardId)}) -${format(leaveStealCost)}")
            if (comboInfo != null) append(", ${comboInfo.second} adj=${format(comboInfo.first)}")
            if (mimicryInfo != null) append(", ${mimicryInfo.second} adj=${format(mimicryInfo.first)}")
            if (shuffleInfo != null) append(", ${shuffleInfo.second} adj=${format(shuffleAdj)}")
            if (ownOnly) append(", onlyOwnTargets -${format(ownOnlyPenalty)}")
            if (readyCount != 0.0) append(", readyCount ${format(readyCount)}")
            if (fightAdj != 0.0) append(", fightTiming ${format(fightAdj)}")
            if (reapSteal != null) append(", reapSteal ${format(reapSteal)}")
            if (purgeOwn > 0) append(", purgesOwn -${format(purgeOwn)}")
            if (score != plain) append(", alpha ${format(score - plain)}")
            if (upgradeAdj != 0.0) append(", upgradeTarget ${format(upgradeAdj)}")
        }
        return ScoredAction(action, score, rationale)
    }

    /**
     * Discards pick the least valuable card. Situational wipes are kept while other
     * cards of their house are in hand (the house is coming back) instead of being
     * discarded as fodder.
     */
    private fun scoreDiscard(game: GameState, action: DiscardAction): ScoredAction {
        var keepValue = 0.0
        if (settings.wipes.situationalValuation) {
            val tag = situational.tagFor(action.cardId)?.takeIf { it == SituationalTag.WIPE_FULL }
            val house = tag?.let { library.cardData(action.cardId)?.house }
            if (house != null && situational.houseComesBack(game.activePlayer(), house, excludeCardId = action.cardId)) {
                keepValue = settings.wipes.wipeKeepValue
            }
        }
        // Key cheats wait in hand while the amber on hand is close to what they need.
        val me = game.activePlayer()
        val cheatNeed = situational.keyCheatNeed(action.cardId, game, me)
        var cheatHold = 0.0
        if (cheatNeed != null && (situational.holdsKeyCheatsAlways(me) || me.amber >= cheatNeed - settings.keys.keyCheatHoldWindow)) {
            cheatHold = settings.keys.keyCheatKeepValue
            keepValue += cheatHold
        }
        // A ready-count card waits for the creatures already on board to ready again instead of being thrown away.
        if (settings.cards.useCountTiming && playTiming.has(action.cardId, PlayTiming.BEFORE_USE) &&
            me.creatures.any { it.house == library.cardData(action.cardId)?.house }) keepValue += settings.cards.readyCountKeep
        if (settings.picks.mimicryHold && action.cardId == "mimicry") keepValue += settings.picks.mimicryKeep
        if (settings.cards.leaveStealGate && leaveStealPenalty(game, me, action.cardId) > 0) keepValue -= settings.cards.leaveStealDiscard
        if (settings.wipes.damagerCombo && settings.wipes.situationalValuation && situational.wipeChainCost(action.cardId) > 0 &&
            situational.tagFor(action.cardId) == SituationalTag.WIPE_SOFT) {
            val comboNet = if (damageCombo.isPayoffEach(action.cardId)) combo.bestNet(game, me, action.cardId) else null
            val dead = situational.wipeDelta(game, SituationalTag.WIPE_SOFT, action.cardId) <= situational.wipeChainCost(action.cardId) &&
                (comboNet == null || comboNet <= DamageComboPlanner.MIN_NET)
            if (dead) keepValue -= settings.wipes.deadChainWipeDiscard
        }
        val conditional = if (settings.keys.conditionalHold) situational.conditionalCard(action.cardId, game, me) else null
        if (conditional != null && !conditional.useful && conditional.worthHolding) keepValue += settings.keys.conditionalHoldKeep
        val rationale = buildString {
            if (conditional != null) append("discard ${action.cardId} (conditional card, ${conditional.note}, keepValue=${format(keepValue)})")
            else if (cheatHold > 0) append("discard ${action.cardId} (holds key cheat: amber ${me.amber}, needs $cheatNeed, keepValue=${format(keepValue)})")
            else if (keepValue > 0) append("discard ${action.cardId} (keepValue=${format(keepValue)})") else append("discard")
            if (settings.wipes.situationalValuation && situational.tagFor(action.cardId) != null) {
                val me = game.activePlayer()
                val enemy = game.player(1 - me.index)
                append(" ${action.cardId} wipe[creatures own=${me.creatures.size} enemy=${enemy.creatures.size}")
                situational.wipeImpact(action.cardId, game)?.let {
                    append(", hitsEnemy=${format(it.first)} hitsOwn=${format(it.second)}")
                }
                append("]")
            }
        }
        return ScoredAction(action, settings.core.discardWeight - keepValue, rationale)
    }

    /**
     * Scores creature placement. High-value creatures get a small bonus for being placed
     * adjacent to a protector (taunt / Shadow Self), because they are more likely to survive.
     */
    private fun scoreCreaturePlacement(action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        if (catalog.type != CardType.CREATURE) return 0.0
        if (player.creatures.isEmpty()) return 0.0
        if (settings.combat.protectorPlacement) {
            val flank = flankNeighborScore(action, catalog, player)
            if (flank != 0.0) return flank
        }
        if (!traits.isHighValueCreature(catalog)) return 0.0

        val protectors = player.creatures.mapIndexed { index, creature ->
            val isProtector = creature.hasKeyword(Keyword.TAUNT) ||
                library.scriptFor(creature.cardId).protectsNeighbors()
            index to isProtector
        }.filter { it.second }

        if (protectors.isEmpty()) return 0.0

        val preferredIndex = ScoringFormulas.preferredPlacement(protectors.map { it.first }, player.creatures.size)

        return if (action.placementIndex == preferredIndex) 0.3 else 0.0
    }

    /**
     * Owner's Grommid rule: it is played last (our creatures first, because it blocks them), and discarded when the
     * board is behind, or when it cannot be readied (no Squawker) and there is no strong Mars board on the table or
     * in hand to carry it.
     */
    private fun grommidTimingPenalty(game: GameState, player: PlayerState, selfId: String): Double {
        if (!settings.cards.grommidTiming) return 0.0
        val house = player.activeHouse
        val sameHouseInHand = player.hand.count { id ->
            id != selfId && library.cardData(id)?.let { it.type == CardType.CREATURE && it.house == house } == true
        }
        val marsStrength = player.creatures.count { it.house == House.MARS && it.cardId != selfId } + sameHouseInHand
        val behind = game.opponent().creatures.sumOf { situational.creatureWorth(it) } -
            player.creatures.sumOf { situational.creatureWorth(it) } > settings.cards.grommidBehindMargin
        val canReady = player.hand.contains("squawker") && house == House.MARS
        val weak = behind || (!canReady && marsStrength < settings.cards.grommidMinMars)
        return sameHouseInHand * settings.cards.grommidPlayLastPenalty + if (weak) settings.cards.grommidDiscardPenalty else 0.0
    }

    /** A creature worth shielding: high value by printed stats, holding captured amber, or itself a capture engine (Ether Spider). */
    private fun worthProtecting(creature: InPlayCard): Boolean {
        val card = library.cardData(creature.cardId) ?: return false
        if (traits.isProtector(creature.cardId, card)) return false
        return creature.capturedAmber > 0 || library.scriptFor(creature.cardId).capturesOpponentAmberGains() || traits.isHighValueCreature(card)
    }

    /**
     * Protector-aware flank choice (human logs: a protector is played beside the creature it shields, and a valuable
     * creature's corner is kept free for a protector still to come). Playing a protector next to an unprotected valuable
     * flank creature earns [AISettings.protectorPlacementBonus]; any other creature loses it for covering such a flank
     * while a protector is still in hand or deck.
     */
    private fun flankNeighborScore(action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        val creatures = player.creatures
        val n = creatures.size
        val left = action.placementIndex <= 0
        val neighbor = if (left) creatures.first() else creatures.last()
        val inner = if (n < 2) null else if (left) creatures[1] else creatures[n - 2]
        val shielded = traits.isProtector(neighbor.cardId, library.cardData(neighbor.cardId)) ||
            (inner != null && traits.isProtector(inner.cardId, library.cardData(inner.cardId)))
        if (shielded || !worthProtecting(neighbor)) return 0.0
        if (traits.isProtector(catalog.id, catalog)) return settings.combat.protectorPlacementBonus
        val protectorComing = (player.hand + player.library).any { id -> id != catalog.id && library.cardData(id)?.let { traits.isProtector(id, it) && it.type == CardType.CREATURE } == true }
        return if (protectorComing) -settings.combat.protectorPlacementBonus else 0.0
    }

    private fun formatAction(action: Action): String = when (action) {
        is PlayCardAction -> "play ${action.cardId}"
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
