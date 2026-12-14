package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.DealDamage
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.UseCreature
import com.aember.analyzer.domain.engine.dsl.AllCreaturesMayFightThisTurn
import com.aember.analyzer.domain.engine.dsl.ChosenHouseMayFightThisTurn
import com.aember.analyzer.domain.engine.dsl.TurnTrigger
import com.aember.analyzer.domain.engine.dsl.RepeatCount
import com.aember.analyzer.domain.engine.dsl.LoseAmberOpponent
import com.aember.analyzer.domain.engine.dsl.CaptureEach
import com.aember.analyzer.domain.engine.dsl.StealAmber
import com.aember.analyzer.domain.engine.dsl.GainAmber
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.dsl.ReapStealsInstead
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.DslCardScript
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

    private val situational = SituationalValuation(library, settings)
    private val mulliganEvaluator = MulliganEvaluator(library, situational)
    private val playTiming = PlayTimingTags()

    /**
     * Key cheats stay archived (safe from discards and fodder cycling) until the amber on hand is
     * within the hold window of what they need; everything else is taken right away.
     */
    override fun chooseArchivePickup(game: GameState): Boolean {
        val player = game.activePlayer()
        val abducted = player.abductedCardIds.toMutableList()
        // Taking is all or nothing: worth it when some card of ours there is wanted. Abducted creatures alone stay
        // (taking them hands them back).
        return player.archives.filterNot { abducted.remove(it) }.any { !keptInArchives(it, game, player) }
    }

    private fun keptInArchives(id: String, game: GameState, player: PlayerState): Boolean {
        if (settings.picks.archiveDeadArise && isAriseCard(id)) {
            // an archived Arise! waits until the discard pile has something worth returning
            val raw = player.discard.mapNotNull { library.cardData(it) }.filter { it.type == CardType.CREATURE }
                .groupBy { it.house }.maxOfOrNull { (_, cs) -> cs.sumOf { creatureReplayValue(it.id) } } ?: 0.0
            return raw < settings.picks.ariseMinValue
        }
        val need = situational.keyCheatNeed(id, game, player) ?: return false
        return player.amber < need - settings.keys.keyCheatHoldWindow
    }

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    override fun chooseArchiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        if (!settings.picks.vezymaSelective) return super.chooseArchiveFromPlay(game, player, candidates)
        return candidates.map { it to archiveFromPlayValue(game, player, it) }
            .filter { it.second > 0.0 }.maxByOrNull { it.second }?.first
    }

    private fun archiveFromPlayValue(game: GameState, player: PlayerState, card: InPlayCard): Double {
        val c = library.cardData(card.cardId) ?: return 0.0
        val capture = Regex("""Play:[^.]*Capture (\d+)""").find(c.text)?.groupValues?.get(1)?.toInt()
        val replay = when {
            capture != null -> 0.7 * minOf(capture, game.opponent(player).amber)
            hasPlayEffect(card.cardId) -> 1.0
            else -> 0.0
        }
        val heal = if (card.power > 0) 1.5 * card.damage / card.power else 0.0
        val usable = !card.exhausted && !card.stun && card.house == player.activeHouse
        val cost = 0.8 + card.capturedAmber + (if (usable) 1.0 else 0.0) +
            (if (library.scriptFor(card.cardId).cardEntersStunned()) 1.0 else 0.0) + 0.8 * card.upgrades.size
        return replay + c.amber + heal - cost
    }

    /** Psychic Network / Yxili Marauder count ready creatures: ahead of the reaps when that pays, else not wasted. */
    private fun readyCountAdjust(player: PlayerState, opponent: PlayerState, catalog: CatalogCard): Double {
        val ready = player.creatures.count { !it.exhausted && it.house == catalog.house }
        val gain = minOf(ready, opponent.amber)
        return when {
            gain > 0 -> settings.cards.readyCountBonus + 0.5 * gain
            catalog.type == CardType.ACTION -> -settings.cards.readyCountWastePenalty
            else -> 0.0
        }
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

    /**
     * Arise!: the house whose discarded creatures are worth replaying most (owner: Charettes back to hand on a Dis
     * turn, then replayed for their captures). Creatures of the active house can be replayed this turn, the others
     * wait for a future turn of their house.
     */
    override fun chooseReturnHouse(game: GameState, player: PlayerState, candidates: Map<House, List<String>>): House? {
        if (!settings.picks.ariseSmartHouse) return null
        return candidates.maxByOrNull { (house, ids) -> returnHouseWorth(player, house, ids) }?.key
    }

    /**
     * Rough worth, in amber, of playing [id] right now ([asCopy]: Mimicry copying it, so no bonus icons and no house
     * restriction). Steals and captures count only what the opponent has to lose; key cheats only when they forge.
     */
    private fun cardPlayValue(id: String, game: GameState, me: PlayerState, asCopy: Boolean): Double {
        val c = library.cardData(id) ?: return 0.0
        val opp = game.opponent(me)
        val houseFactor = if (asCopy || c.house == me.activeHouse) 1.0 else settings.picks.pickOffHouseFactor
        if (c.type == CardType.CREATURE) return creatureReplayValue(id) * houseFactor
        if (c.type == CardType.ARTIFACT) return 0.6 * houseFactor + c.amber
        if (c.type == CardType.UPGRADE) return 0.4 * houseFactor + c.amber
        val text = c.text.lowercase()
        val pip = if (asCopy) 0.0 else c.amber.toDouble()
        val need = situational.keyCheatNeed(id, game, me)
        var v = 0.0
        if (need != null) {
            v = if (me.amber + pip >= need) 6.0 else if (me.amber >= need - settings.keys.keyCheatHoldWindow) 1.0 else 0.2
            return v * houseFactor + pip
        }
        // A steal that only follows a condition ("if this damage destroys that creature, steal 1") is worth a fraction.
        val stealShare = if (Regex("""if [^.]*,\s*steal""").containsMatchIn(text)) settings.picks.pickConditionalStealShare else 1.0
        Regex("""steal all but (\d+)""").find(text)?.let { v += maxOf(0, opp.amber - it.groupValues[1].toInt()) }
            ?: Regex("""steal (\d+)""").find(text)?.let { v += minOf(it.groupValues[1].toInt(), opp.amber) * stealShare }
        Regex("""capture (\d+)""").find(text)?.let { v += 0.8 * minOf(it.groupValues[1].toInt(), opp.amber) }
        Regex("""opponent loses (\d+)""").find(text)?.let { v += minOf(it.groupValues[1].toInt(), opp.amber) }
        if (text.contains("opponent skips the") && text.contains("forge")) {
            v += if (opp.amber >= ForgeRules.keyCost(library, game, opp) - 1) 2.5 else 0.3
        }
        Regex("""play:[^.]*gain (\d+)<a>""").find(text)?.let { v += 0.8 * it.groupValues[1].toInt() }
        situational.tagFor(c)?.let { tag ->
            v += (situational.wipeDelta(game, tag, id) - situational.wipeChainCost(id)).coerceIn(0.0, 3.0)
        } ?: run {
            if (Regex("damage|destroy|stun|exhaust|return|archive").containsMatchIn(text))
                v += if (opp.creatures.size >= 2) 1.0 else if (opp.creatures.size == 1) 0.7 else 0.0
        }
        if (playTiming.has(id, PlayTiming.BEFORE_CREATURES)) {
            v += minOf(1.5, 0.4 * me.hand.count { h -> library.cardData(h)?.let { it.type == CardType.CREATURE && it.house == me.activeHouse } == true })
        }
        if (text.contains("draw")) v += 0.5
        if (v == 0.0) v = 0.3
        return v * houseFactor + pip
    }

    override fun chooseCopyTarget(game: GameState, player: PlayerState, options: List<String>): String? =
        if (!settings.picks.discardPickSmart) null else options.maxByOrNull { cardPlayValue(it, game, player, true) }

    override fun chooseDiscardReturn(game: GameState, player: PlayerState, options: List<String>): String? =
        if (!settings.picks.discardPickSmart) null else options.maxByOrNull { cardPlayValue(it, game, player, false) }

    private fun bestMimicryValue(game: GameState, me: PlayerState): Double? =
        game.opponent(me).discard.filter { library.cardData(it)?.type == CardType.ACTION }
            .maxOfOrNull { cardPlayValue(it, game, me, true) }

    /** Mimicry waits while the opponent's discard has nothing worth copying; a great copy is played first. */
    private fun mimicryAdjust(game: GameState, me: PlayerState): Pair<Double, String> {
        val best = bestMimicryValue(game, me)
        val adj = when {
            best == null -> -1.5
            best < settings.picks.mimicryMinValue -> -(settings.picks.mimicryMinValue - best) * 1.5 - 0.3
            else -> minOf(1.0, (best - settings.picks.mimicryMinValue) * settings.picks.pickValueWeight)
        }
        return adj to "mimicry[best copy=${best?.let(::format) ?: "none"}]"
    }

    /** Nepenthe Seed: best card it would return, and whether a better card in hand should be played first. */
    private fun seedAdjust(game: GameState, me: PlayerState, artifact: InPlayCard?): Pair<Double, String> {
        val options = me.discard.distinct()
        val best = options.maxOfOrNull { cardPlayValue(it, game, me, false) } ?: 0.0
        val incoming = me.hand.filter { id ->
            library.cardData(id)?.let { it.type == CardType.ACTION && it.house == me.activeHouse } == true
        }.maxOfOrNull { cardPlayValue(it, game, me, false) } ?: 0.0
        val adj = when {
            best < settings.picks.seedMinValue -> -1.2
            incoming >= best + settings.picks.seedWaitMargin && incoming >= 1.5 -> -0.8
            else -> minOf(1.0, (best - settings.picks.seedMinValue) * settings.picks.pickValueWeight)
        }
        return adj to ", seed[best return=${format(best)}, best in hand=${format(incoming)}]"
    }

    private val damageCombo = DamageComboTags()

    /** A spread-damage source usable this turn: a hand card of the active house that is played, or a ready creature of it that reaps. */
    private data class SpreadSource(val tag: DamageComboTag.Spread, val creature: InPlayCard?)

    private fun spreadSources(player: PlayerState, exclude: String? = null): List<SpreadSource> {
        val fromHand = player.hand.filter { it != exclude && library.cardData(it)?.house == player.activeHouse }
            .mapNotNull { id -> damageCombo.spread(id)?.takeIf { it.onPlay }?.let { SpreadSource(it, null) } }
        val onBoard = player.creatures.filter { !it.exhausted && !it.stun && it.house == player.activeHouse }
            .mapNotNull { c -> damageCombo.spread(c.cardId)?.takeIf { it.onReap }?.let { SpreadSource(it, c) } }
        return fromHand + onBoard
    }

    /** Net worth of spread-then-destroy-each-damaged: every creature the spread touches (or already damaged) dies, minus the chain. */
    private fun comboNet(game: GameState, player: PlayerState, payoffId: String, source: SpreadSource): Double {
        fun dies(c: InPlayCard) = c.damage > 0 || c.armor < source.tag.damage
        val enemy = game.opponent(player).creatures.filter(::dies).sumOf { situational.creatureWorth(it) }
        val own = player.creatures.filter { it !== source.creature && dies(it) }.sumOf { situational.creatureWorth(it) }
        return enemy - own - situational.wipeChainCost(payoffId)
    }

    private fun bestComboNet(game: GameState, player: PlayerState, payoffId: String): Double? =
        spreadSources(player, payoffId).maxOfOrNull { comboNet(game, player, payoffId, it) }

    private fun hasDamagedEnemy(game: GameState, player: PlayerState) = game.opponent(player).creatures.any { it.damage > 0 }

    /**
     * Spread damage and damage-based destruction are tagged (`ai/damage-combo.txt`) and bound here: the payoff
     * waits while a spread source is available and the combined result pays (a board disadvantage), the source
     * is played (or reaped) first. A single-target payoff with nothing damaged waits for any spread source.
     */
    private fun comboAdjust(game: GameState, player: PlayerState, cardId: String): Pair<Double, String>? {
        if (damageCombo.isPayoffEach(cardId)) {
            val net = bestComboNet(game, player, cardId) ?: return null
            return if (net > 0.3) -settings.wipes.comboWaitPenalty to "comboWait[net=${format(net)}]" else null
        }
        if (damageCombo.isPayoffOne(cardId)) {
            if (hasDamagedEnemy(game, player) || spreadSources(player, cardId).isEmpty() || game.opponent(player).creatures.isEmpty()) return null
            return -settings.wipes.comboWaitPenalty * 0.8 to "comboWait[no damaged target]"
        }
        return spreadFirstBonus(game, player, cardId)?.let { it to "comboFirst" }
    }

    /** Bonus for using a spread source before its payoff: the played card, or the reaping creature. */
    private fun spreadFirstBonus(game: GameState, player: PlayerState, cardId: String): Double? {
        val tag = damageCombo.spread(cardId) ?: return null
        val payoffs = player.hand.filter { it != cardId && library.cardData(it)?.house == player.activeHouse }
        val each = payoffs.filter(damageCombo::isPayoffEach).maxOfOrNull { id ->
            comboNet(game, player, id, SpreadSource(tag, null))
        }
        if (each != null && each > 0.3) return settings.wipes.comboPlayBonus
        val one = payoffs.any(damageCombo::isPayoffOne) && !hasDamagedEnemy(game, player) && game.opponent(player).creatures.isNotEmpty()
        return if (one) settings.wipes.comboPlayBonus * 0.75 else null
    }

    private val leaveSteal = Regex("leaves play: your opponent steals (\\d+)", RegexOption.IGNORE_CASE)
    private val playSteal = Regex("play: steal (\\d+)", RegexOption.IGNORE_CASE)

    /** Amber the opponent steals back when this creature leaves play, for cards that also steal when played (Magda the Rat); else null. */
    private fun leaveStealTax(id: String): Int? {
        val text = library.cardData(id)?.text ?: return null
        if (!playSteal.containsMatchIn(text)) return null
        return leaveSteal.find(text)?.groupValues?.get(1)?.toInt()
    }

    /** Penalty when the play does not pay: the opponent must lead by at least the tax. */
    private fun leaveStealPenalty(game: GameState, player: PlayerState, id: String): Double {
        val tax = leaveStealTax(id) ?: return 0.0
        val opp = game.opponent(player).amber
        val ok = if (settings.cards.leaveStealNeedsLead) opp - player.amber >= tax else opp >= tax
        return if (ok) 0.0 else settings.cards.leaveStealPenalty
    }

    private val enemyPlayHarm = Regex("capture|steal|destroy|damage|stun|return|archive|lose|exhaust|discard", RegexOption.IGNORE_CASE)

    private fun hasPlayEffect(id: String): Boolean {
        val c = library.cardData(id) ?: return false
        return c.text.contains("Play:") && Regex("capture|steal|gain|draw|destroy|damage|stun|ready|return", RegexOption.IGNORE_CASE).containsMatchIn(c.text)
    }

    /** What shuffling one of our creatures away costs (negative: it is a gain, because its Play: effect is replayed sooner). */
    private fun keepOwn(c: InPlayCard): Double =
        situational.creatureWorth(c) + 0.3 + c.capturedAmber * 0.5 - (if (hasPlayEffect(c.cardId)) settings.picks.shuffleReplayValue else 0.0)

    private fun keepOwnInHand(id: String): Double {
        val c = library.cardData(id) ?: return 0.0
        var worth = (c.power ?: 0) * 0.1 + 0.3
        val t = c.text.lowercase()
        if ("skirmish" in t) worth += 1.0
        if ("hazardous" in t) worth += 1.0
        if ("elusive" in t) worth += 0.5
        if ("taunt" in t) worth += 0.5
        if ("assault" in t) worth += 0.5
        return worth - (if (hasPlayEffect(id)) settings.picks.shuffleReplayValue else 0.0)
    }

    /** What shuffling an enemy creature away is worth to us: its board worth, its captured amber (released to us), minus a Play: effect that would hurt us when replayed. */
    private fun shuffleEnemyScore(c: InPlayCard): Double {
        val harm = library.cardData(c.cardId)?.let {
            if (it.text.contains("Play:") && enemyPlayHarm.containsMatchIn(it.text.substringAfter("Play:"))) settings.picks.shuffleEnemyPlayHarm else 0.0
        } ?: 0.0
        return situational.creatureWorth(c) + 0.5 + c.capturedAmber * 0.5 - harm
    }

    override fun chooseShuffleTargets(game: GameState, player: PlayerState, friendly: List<InPlayCard>, enemy: List<InPlayCard>,
                                      friendlyCount: Int, enemyCount: Int): Pair<List<InPlayCard>, List<InPlayCard>>? {
        if (!settings.picks.shuffleSmart) return null
        return friendly.sortedBy(::keepOwn).take(friendlyCount) to enemy.sortedByDescending(::shuffleEnemyScore).take(enemyCount)
    }

    private fun isShuffleCard(id: String): Boolean {
        val effect = (library.scriptFor(id) as? com.aember.analyzer.domain.engine.dsl.DslCardScript)?.definition?.playEffect
        return effect is com.aember.analyzer.domain.engine.dsl.ShuffleCreaturesIntoDeck
    }

    /**
     * Lost in the Woods timing and value (owner): the mandatory friendly picks make it a card to play after cheap
     * creatures (they become the fodder), or first when the board is empty (only the enemy is shuffled).
     * Returns (adjustment, note).
     */
    private fun shuffleAdjust(game: GameState, player: PlayerState, opponent: PlayerState): Pair<Double, String> {
        fun lowest(keeps: List<Double>) = keeps.sorted().take(2).sum()
        val board = player.creatures.map(::keepOwn)
        val inHand = player.hand.filter { id ->
            library.cardData(id)?.let { it.type == CardType.CREATURE && it.house == player.activeHouse } == true
        }.map(::keepOwnInHand)
        val now = lowest(board)
        val after = lowest(board + inHand)
        val gain = opponent.creatures.map(::shuffleEnemyScore).sortedDescending().take(2).sum()
        val raw = settings.picks.shuffleWeight * (gain - now + (after - now))
        val adj = raw.coerceIn(-settings.picks.shuffleCap, settings.picks.shuffleCap)
        return adj to "shuffle[gain=${format(gain)} lossNow=${format(now)} lossAfterPlays=${format(after)}]"
    }

    private fun creatureReplayValue(id: String): Double {
        val c = library.cardData(id) ?: return 0.0
        val playEffect = c.text.contains("Play:") && Regex("capture|steal|gain|draw|destroy|damage|stun|ready|return", RegexOption.IGNORE_CASE).containsMatchIn(c.text)
        return 0.5 + 0.5 * c.amber + (if (playEffect) settings.picks.ariseReplayValue else 0.0) + (c.power ?: 0) * 0.03
    }

    private fun returnHouseWorth(player: PlayerState, house: House, ids: List<String>): Double =
        ids.sumOf(::creatureReplayValue) * (if (house == player.activeHouse) 1.0 else settings.picks.ariseOffHouseShare)

    /**
     * What an Arise! played now would bring back: the best house among the discarded creatures, plus our own board
     * when a full wipe of the active house (Gateway to Dis) is in hand and would put 3+ or valuable creatures there
     * (owner: otherwise Arise! is discarded).
     */
    private fun ariseWorth(game: GameState, player: PlayerState): Pair<Double, Double> {
        val byHouse = mutableMapOf<House, MutableList<String>>()
        player.discard.forEach { id ->
            val c = library.cardData(id) ?: return@forEach
            if (c.type == CardType.CREATURE) byHouse.getOrPut(c.house) { mutableListOf() }.add(id)
        }
        fun best() = byHouse.maxOfOrNull { (house, ids) -> returnHouseWorth(player, house, ids) } ?: 0.0
        val discardOnly = best()
        val wipeInHand = player.hand.any { id ->
            val c = library.cardData(id) ?: return@any false
            c.house == player.activeHouse && situational.tagFor(c) == SituationalTag.WIPE_FULL &&
                game.opponent().creatures.size >= settings.wipes.wipeFullMinEnemy &&
                situational.wipeDelta(game, SituationalTag.WIPE_FULL, id) > situational.wipeChainCost(id)
        }
        val valuable = player.creatures.any { creatureReplayValue(it.cardId) >= settings.picks.ariseMinValue }
        if (wipeInHand && (player.creatures.size >= 3 || valuable)) {
            player.creatures.forEach { cr -> library.cardData(cr.cardId)?.let { byHouse.getOrPut(it.house) { mutableListOf() }.add(cr.cardId) } }
        }
        return discardOnly to best()
    }

    private fun isAriseCard(id: String): Boolean {
        val effect = (library.scriptFor(id) as? com.aember.analyzer.domain.engine.dsl.DslCardScript)?.definition?.playEffect
        return effect is com.aember.analyzer.domain.engine.dsl.ReturnChosenHouseCreaturesFromDiscard
    }

    /**
     * Which card an archive-from-hand effect hides (owner: a dead Arise! is worth archiving in archiving decks, unless
     * a key cheat or a scalable amber controller is a better pick): key cheats, then "steal all but N" / Doorstep style
     * controllers, then an Arise! with nothing to return yet.
     */
    override fun chooseArchiveCard(game: GameState, player: PlayerState, hand: List<String>): String? {
        if (!settings.picks.archiveDeadArise) return null
        hand.firstOrNull { it in setOf("key-charge", "chota-hazri", "key-of-darkness") }?.let { return it }
        hand.firstOrNull { id ->
            val t = library.cardData(id)?.text.orEmpty().lowercase()
            t.contains("steal all but") || t.contains("reduced to 5") || id == "doorstep-to-heaven"
        }?.let { return it }
        return hand.firstOrNull { isAriseCard(it) && ariseWorth(game, player).first < settings.picks.ariseMinValue }
    }

    override fun chooseBeneathCard(game: GameState, hand: List<String>): String? {
        if (!settings.keys.masterplanKeyCheat) return null
        val player = game.activePlayer()
        return hand.firstOrNull { situational.keyCheatNeed(it, game, player) != null }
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

    private fun hasKeyword(cardId: String, keyword: String) =
        library.cardData(cardId)?.keywords?.any { it.startsWith(keyword) } == true

    /** An Omega play that can wait (an Alpha one cannot: it is now or not this turn). */
    private fun endsStepAfterPlay(action: Action) =
        action is PlayCardAction && hasKeyword(action.cardId, "omega") && !hasKeyword(action.cardId, "alpha")

    private fun sameCard(action: Action, play: Action) =
        action is DiscardAction && play is PlayCardAction && action.cardId == play.cardId

    /**
     * Score change for Alpha cards ([AISettings.alphaOmegaOrder]). [score] is the normal play score,
     * [wasted] that another rule already found the play pointless.
     */
    private fun alphaAdjust(game: GameState, cardId: String, score: Double, wasted: Boolean): Double {
        if (!settings.cards.alphaOmegaOrder || game.actionsThisPhase > 0 || !hasKeyword(cardId, "alpha")) return score
        val player = game.activePlayer()
        val opponent = game.opponent()
        // Binate Rupture doubles both pools: only good when ours is bigger and theirs does not reach a forge.
        if (cardId == "binate-rupture") {
            val cost = ForgeRules.keyCost(library, game, opponent)
            val gives = opponent.amber < cost && opponent.amber * 2 >= cost
            return if (player.amber > opponent.amber && !gives) score + settings.cards.alphaFirstBonus else -1.0
        }
        if (hasKeyword(cardId, "omega")) {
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

    /**
     * Reads the board and the key race for [house]: reach a key, deny when behind, answer a
     * threatening board, and discount cards that cannot do anything right now. Returns the
     * score adjustment and a short explanation for the log.
     */
    /**
     * Steal / capture / "opponent loses" written with the <A> symbol (Core text never says "amber").
     * "Steal all but N" is excluded: it is credited by its actual steal size in [houseSituation].
     */
    private fun symbolAmberDenial(text: String): Boolean =
        text.contains("<a>") && !text.contains("steal all but") &&
            (text.contains("steal") || text.contains("capture") || Regex("opponent loses").containsMatchIn(text))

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
                    (settings.house.houseDenialSymbol && symbolAmberDenial(txt)) ||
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
            var d = opponentAmberEffectPenalty(cat, opponent) + removalTargetPenalty(cat, game)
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

    private fun scoreAction(game: GameState, action: Action): ScoredAction {
        return when (action) {
            is PlayCardAction -> scorePlayCard(game, action)
            is UseCreatureAction -> scoreUseCreature(game, action)
            is UseArtifactAction -> scoreUseArtifact(game, action)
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
        fun score(c: InPlayCard): Double {
            val survival = (if (c.hasKeyword(Keyword.ELUSIVE)) 1.5 else 0.0) + minOf(c.power, 9) * 0.15 +
                c.armor * 0.3 + (if (c.stun) -0.4 else 0.0) - c.damage * 0.1
            val ready = if (!c.exhausted && !c.stun) settings.picks.upgradeReadyBonus else 0.0
            return if (reapUpgrade) ready + 0.5 * survival * settings.picks.upgradeSurvivalWeight
            else survival * settings.picks.upgradeSurvivalWeight
        }
        return score(target) - player.creatures.map(::score).average()
    }

    /**
     * "Purge each friendly <house> creature, steal 1 per creature" (One Last Job): the owner never plays it with those
     * creatures on board, they are worth more than the one-off steal. Penalty = what is given up minus what is stolen.
     */
    private fun purgeOwnApplies(player: PlayerState): Boolean =
        settings.cards.purgeOwnDecks == "*" || settings.cards.purgeOwnDecks.split('|').any { it.isNotBlank() && player.deck.name.contains(it, ignoreCase = true) }

    private fun purgeOwnPenalty(game: GameState, player: PlayerState, cardId: String): Double {
        val effect = (library.scriptFor(cardId) as? com.aember.analyzer.domain.engine.dsl.DslCardScript)?.definition?.playEffect ?: return 0.0
        fun find(e: com.aember.analyzer.domain.engine.dsl.Effect): com.aember.analyzer.domain.engine.dsl.PurgeFriendlyHouseCreaturesAndSteal? = when (e) {
            is com.aember.analyzer.domain.engine.dsl.PurgeFriendlyHouseCreaturesAndSteal -> e
            is com.aember.analyzer.domain.engine.dsl.Sequence -> e.effects.firstNotNullOfOrNull(::find)
            else -> null
        }
        val purge = find(effect) ?: return 0.0
        val victims = player.creatures.filter { it.house == purge.house }
        if (victims.isEmpty()) return 0.0
        val lost = victims.sumOf { settings.cards.purgeOwnCreatureValue + situational.creatureWorth(it) }
        val gained = minOf(victims.size, game.opponent().amber).toDouble()
        return maxOf(0.0, lost - gained)
    }

    private fun opensReapSteal(effect: Effect): Boolean =
        effect == ReapStealsInstead || (effect is Sequence && effect.effects.any(::opensReapSteal))

    /**
     * Dimension Door turns the reaps still to come into steals, so it is worth playing only once the opponent's
     * bank covers every creature left to reap (before that, reap normally first: a reap past their bank pays
     * nothing). It then jumps ahead of reaping; with nothing to gain it is left as discard fodder.
     */
    private fun reapStealAdjust(game: GameState, player: PlayerState): Double {
        val reapers = player.creatures.count { !it.exhausted && !it.stun && it.house == player.activeHouse }
        val worthIt = !player.reapAmberStolenFromOpponent && reapers > 0 &&
            game.opponent(player).amber >= reapers && !game.opponent(player).amberCannotBeStolen
        return if (worthIt) settings.combat.reapStealBonus + 0.5 * reapers else -settings.combat.reapStealWastePenalty
    }

    /** Warsong: amber each friendly fight pays for the rest of the turn. */
    private fun fightAmber(player: PlayerState): Int =
        player.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_FIGHTS] ?: 0

    /**
     * A card that lets creatures fight is worth the ready creatures it newly enables; one that pays for fights,
     * the ready creatures that can already fight. Either way only fights worth taking count, and with none the
     * card is left as discard fodder.
     */
    private fun fightTimingAdjust(game: GameState, player: PlayerState, cardId: String, catalog: CatalogCard): Double {
        val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect
        val effects = (effect as? Sequence)?.effects ?: listOfNotNull(effect)
        val anyHouse = AllCreaturesMayFightThisTurn in effects
        val oneHouse = effects.any { it is ChosenHouseMayFightThisTurn }
        val opens = anyHouse || oneHouse
        val fighters = player.creatures.filter { creature ->
            val canAlready = creature.house == player.activeHouse || player.allMayFightThisTurn ||
                creature.house == player.mayFightHouseThisTurn
            !creature.exhausted && !creature.stun && canAlready != opens && hasWorthwhileFight(game, creature, if (opens) 0 else 1)
        }
        val count = if (oneHouse) fighters.groupingBy { it.house }.eachCount().values.maxOrNull() ?: 0 else fighters.size
        return when {
            count > 0 -> settings.combat.fightTimingBonus + 0.5 * (count - 1)
            catalog.type == CardType.ACTION -> -settings.combat.fightTimingWastePenalty
            else -> 0.0
        }
    }

    private fun hasWorthwhileFight(game: GameState, creature: InPlayCard, extraAmber: Int): Boolean =
        ActionGenerator(library).generateCreatureUses(game, creature, library.scriptOf(creature), fightOnly = true)
            .filterIsInstance<UseCreatureAction>()
            .filter { it.useType is FightUse }
            .any { scoreFight(game, it).score + extraAmber * settings.core.reapWeight >= settings.combat.fightWorthwhile }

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
        val forgeBonus = if (player.amber >= settings.core.forgeUrgencyThreshold) {
            catalog.amber * settings.core.forgeUrgencyBonus * 0.2
        } else 0.0

        // Contextual penalty: effects that steal/capture/force opponent to lose amber are
        // wasted when the opponent has no amber.
        val opponentAmberPenalty = opponentAmberEffectPenalty(catalog, opponent)

        // Bonus for cards that get stronger with more cards of the same house in hand.
        val chainBonus = chainSynergyBonus(catalog, player)

        // Cards that cost our own amber to play (Truebaru: "you must lose 3A"): the amber is
        // valued like reversed pips, and spoiling a forge that was affordable costs extra.
        // Key cheats lose 1A too but pay it back with their forge (keyCheatBonus).
        val selfCostPenalty = if (settings.keys.selfAmberCost && situational.keyCheatNeed(action.cardId, game, player) == null) {
            val cost = selfAmberCost(action.cardId)
            if (cost <= 0) 0.0 else {
                val keyCost = ForgeRules.keyCost(library, game, player)
                val spoilsForge = player.amber >= keyCost && player.amber - cost < keyCost
                cost * settings.keys.selfAmberCostPerAmber + (if (spoilsForge) settings.keys.selfAmberCostForgePenalty else 0.0)
            }
        } else 0.0

        // Penalty for removal cards that lack enough targets.
        val removalPenalty = removalTargetPenalty(catalog, game)

        // Placement bonus: high-value creatures next to protectors are more survivable.
        val placementBonus = scoreCreaturePlacement(action, catalog, player)
        val bounceBonus = if (settings.wipes.bounceCaptured) situational.bounceValue(action.cardId, game) else 0.0
        // Arise! has no amber pip and always costs a chain: with no creature in the discard pile it is dead weight
        // (owner: discarded quite often).
        val ariseEmpty = if (settings.picks.ariseDiscardWhenDead &&
            (library.scriptFor(action.cardId) as? com.aember.analyzer.domain.engine.dsl.DslCardScript)?.definition?.playEffect
                is com.aember.analyzer.domain.engine.dsl.ReturnChosenHouseCreaturesFromDiscard) {
            val (now, withWipe) = ariseWorth(game, player)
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
                val delta = situational.wipeDelta(game, tag, action.cardId)
                // Soft (filtered) wipes are played readily: only a net loss is penalised,
                // and the pure-waste constant applies when there is nothing to hit.
                val waste = if (tag == SituationalTag.WIPE_FULL) {
                    if (opponent.creatures.isEmpty()) settings.wipes.wipeWastePenalty else 0.0
                } else {
                    if (situational.wipeImpact(action.cardId, game)?.first?.let { it <= 0.0 } == true) settings.wipes.wipeWastePenalty * 0.5 else 0.0
                }
                // A wipe that does not pay for itself has no effect value: it is played only for
                // its amber icon / creature body (or discarded). A full wipe must net more than its
                // chain cost; a soft wipe must take out more enemy worth than own worth.
                val impact = situational.wipeImpact(action.cardId, game)
                val unworthy = if (tag == SituationalTag.WIPE_FULL && settings.wipes.wipeByCount) {
                    // Human Gateway plays (Torsen vs Ingrid logs): never into fewer than 2 enemy
                    // creatures, readily into even-sized boards (own 5 vs enemy 4, 4 vs 3).
                    val enemyCount = opponent.creatures.size
                    if (settings.wipes.wipeChainAware) enemyCount < settings.wipes.wipeFullMinEnemy || delta <= situational.wipeChainCost(action.cardId)
                    else enemyCount < settings.wipes.wipeFullMinEnemy ||
                        (delta <= settings.wipes.wipeFullMinDelta && enemyCount + settings.wipes.wipeCountSlack < player.creatures.size)
                } else if (tag == SituationalTag.WIPE_FULL) {
                    delta <= (if (settings.wipes.wipeChainAware) situational.wipeChainCost(action.cardId) else settings.wipes.wipeFullMinDelta)
                } else {
                    impact != null && impact.first - impact.second <= (if (settings.wipes.wipeChainAware) situational.wipeChainCost(action.cardId) else 0.0)
                }
                val effectValue = if (catalog.type == CardType.ACTION) 1.0 else 0.0
                // A wipe that pays for itself earns a bonus scaling with the net worth it removes,
                // so a lost board is wiped before filler plays (and before own creatures enter).
                val net = if (tag == SituationalTag.WIPE_FULL) delta else impact?.let { it.first - it.second } ?: 0.0
                val favor = if (!unworthy && net > 0.0) minOf(settings.wipes.wipeFavorCap, net * settings.wipes.wipeFavorBonus) else 0.0
                val lossPenalty = if (tag == SituationalTag.WIPE_FULL && settings.wipes.wipeByCount && !unworthy) 0.0 else maxOf(0.0, -delta)
                lossPenalty + waste + (if (unworthy) effectValue else 0.0) - favor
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
            val swing = opponent.amber / 2 - player.amber / 2
            if (swing < settings.keys.halvingMinSwing) (settings.keys.halvingMinSwing - swing) * settings.keys.halvingPenaltyPerPoint
            else -minOf(settings.keys.halvingBonusCap, (swing - settings.keys.halvingMinSwing + 1) * settings.keys.halvingBonusPerPoint)
        } else 0.0

        // Jammer Pack: +2 key cost. Worth most when the opponent could forge now and not after it.
        val jammerAdjust = if (settings.keys.jammerTiming && action.cardId == "jammer-pack") {
            val oppCost = com.aember.analyzer.domain.engine.ForgeRules.keyCost(library, game, opponent)
            when {
                opponent.amber >= oppCost - 1 && opponent.amber < oppCost + 2 -> settings.keys.jammerDenyBonus
                opponent.amber <= settings.keys.jammerEarlyAmber -> -settings.keys.jammerEarlyPenalty
                else -> 0.0
            }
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
            val stuck = stuckCreatures(player, action.cardId)
            // Squawker readies it this turn for an early fight, so the ban is expected to be short.
            val exit = if (settings.cards.grommidExit && player.hand.contains("squawker") && player.activeHouse == House.MARS) settings.cards.grommidSquawkerShare else 1.0
            val ban = (0.2 * stuck * exit).coerceAtMost(base + 0.2)
            ban + grommidTimingPenalty(game, player, action.cardId)
        } else 0.0

        val shuffleInfo = if (settings.picks.shuffleSmart && catalog.type == CardType.ACTION && isShuffleCard(action.cardId))
            shuffleAdjust(game, player, opponent) else null
        val shuffleAdj = shuffleInfo?.first ?: 0.0

        val mimicryInfo = if (settings.picks.mimicryHold && action.cardId == "mimicry") mimicryAdjust(game, player) else null
        val comboInfo = if (settings.wipes.damagerCombo) comboAdjust(game, player, action.cardId) else null
        val leaveStealCost = if (settings.cards.leaveStealGate) leaveStealPenalty(game, player, action.cardId) else 0.0
        val avoidPenalty = if (settings.cards.avoidPlays.isNotEmpty() && action.cardId in settings.cards.avoidPlays.split('|')) 20.0 else 0.0

        val upgradeAdj = if (settings.picks.upgradeTargeting && catalog.type == CardType.UPGRADE) upgradeTargetAdjust(player, catalog, action.targetCreatureId) else 0.0

        val playEffect = (library.scriptFor(action.cardId) as? DslCardScript)?.definition?.playEffect
        val ownOnly = settings.cards.ownRemovalGuard && playEffect != null && RemovalTargets.onlyOwn(playEffect, game, player)
        val ownOnlyPenalty = if (ownOnly) settings.cards.ownRemovalPenalty else 0.0
        val reapSteal = if (settings.combat.reapStealTiming && playEffect != null && opensReapSteal(playEffect))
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
            if (leaveStealCost > 0) append(", leaveStealTax(opponent lead ${opponent.amber - player.amber} < ${leaveStealTax(action.cardId)}) -${format(leaveStealCost)}")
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
            val comboNet = if (damageCombo.isPayoffEach(action.cardId)) bestComboNet(game, me, action.cardId) else null
            val dead = situational.wipeDelta(game, SituationalTag.WIPE_SOFT, action.cardId) <= situational.wipeChainCost(action.cardId) &&
                (comboNet == null || comboNet <= 0.3)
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
     * Bonus for cards that reward playing many cards of the same house this turn,
     * e.g. Library Access (draw on each Logos play) and Wild Wormhole (play top card).
     */
    private fun chainSynergyBonus(catalog: CatalogCard, player: PlayerState): Double {
        val text = catalog.text.lowercase()
        val sameHouseCardsInHand = player.hand.count { cardId ->
            val deckCard = player.deck.cards.find { it.cardId == cardId }
            deckCard?.effectiveHouse == catalog.house
        }
        return when {
            text.contains("each time you play a") && text.contains("draw a card") -> {
                sameHouseCardsInHand * 0.3
            }
            text.contains("play the top card of your deck") -> {
                sameHouseCardsInHand * 0.15
            }
            else -> 0.0
        }
    }

    /**
     * Penalizes removal cards when there are not enough worthwhile targets on the board.
     */
    private fun removalTargetPenalty(catalog: CatalogCard, game: GameState): Double {
        val text = catalog.text.lowercase()
        val totalCreatures = game.players.sumOf { it.creatures.size }
        val enemyCreatures = game.opponent().creatures.size

        val isBouncingDeathquark = text.contains("destroy a creature") && text.contains("destroy another creature")
        if (isBouncingDeathquark && totalCreatures < 2) return 0.8

        val isNeutronShark = catalog.id == "neutron-shark" ||
            (text.contains("destroy a creature") && text.contains("destroy the top card of your deck"))
        if (isNeutronShark && totalCreatures < 1) return 0.8

        // Generic one-shot removal is slightly worse into an empty board.
        if (text.contains("destroy a creature") && enemyCreatures == 0) return 0.4

        return 0.0
    }

    /**
     * Detects cards whose Play effect relies on the opponent having amber (steal, capture,
     * or force the opponent to lose amber). When the opponent has none, the effect is wasted.
     */
    internal fun opponentAmberEffectPenalty(catalog: CatalogCard, opponent: PlayerState): Double {
        if (opponent.amber > 0) return 0.0
        val text = catalog.text.lowercase()
        // Card text writes amber as the <A> symbol ("Steal 1<A>"), never as the word.
        val mentionsAmber = text.contains("amber") || text.contains("<a>")
        val takesOpponentAmber = text.contains("opponent loses") || text.contains("steal") || text.contains("capture")
        if (!mentionsAmber || !takesOpponentAmber) return 0.0
        // "If this damage destroys that creature, steal 1<A>": the steal is a bonus, the card still works.
        if (Regex("""\bif [^.]*(destroy|damage|you do)[^.]*,\s*(steal|capture)""").containsMatchIn(text)) return 0.0
        // A body or artifact keeps its board value; only actions are fully wasted.
        return if (catalog.type == CardType.ACTION) settings.keys.oppAmberWasteAction else settings.keys.oppAmberWasteBody
    }

    private fun scoreUseCreature(game: GameState, action: UseCreatureAction): ScoredAction {
        return when (action.useType) {
            is ReapUse -> scoreReap(game, action)
            is FightUse -> scoreFight(game, action).let { fight ->
                val amber = if (settings.combat.fightTiming) fightAmber(game.activePlayer()) else 0
                if (amber == 0) fight else ScoredAction(action, fight.score + amber * settings.core.reapWeight, "${fight.rationale}, fightAmber=$amber")
            }
            is ActionAbilityUse -> scoreCreatureAbility(game, action)
            is RemoveStunUse -> ScoredAction(action, 0.3, "remove stun")
        }
    }

    private fun scoreReap(game: GameState, action: UseCreatureAction): ScoredAction {
        val player = game.activePlayer()
        // An opposing Ether Spider captures the amber of every reap: it is stored on the spider, not gained.
        val captured = settings.combat.captureAwareReap &&
            game.opponent().creatures.any { library.scriptFor(it.cardId).capturesOpponentAmberGains() }
        // While Dimension Door is up a reap only takes from the opponent: with an empty bank it pays nothing.
        val nothingToSteal = settings.combat.reapStealTiming && player.reapAmberStolenFromOpponent &&
            (game.opponent().amber == 0 || game.opponent().amberCannotBeStolen)
        val amberValue = if (nothingToSteal) 0.0 else if (captured) settings.combat.capturedReapValue else 1.0

        val forgeUrgency = if (captured || nothingToSteal) 0.0 else forgeUrgency(player)

        val bankRisk = if (settings.keys.bankRestraint && !captured) situational.bankExposurePenalty(game, player, 1) else 0.0
        val reaper = if (settings.wipes.damagerCombo) player.creatures.firstOrNull { it.instanceId == action.instanceId } else null
        val comboReap = reaper?.takeIf { damageCombo.spread(it.cardId)?.onReap == true }
            ?.let { spreadFirstBonus(game, player, it.cardId) } ?: 0.0
        val score = (amberValue + forgeUrgency - bankRisk + comboReap) * settings.core.reapWeight
        val rationale = "reap (amber=${player.amber}, urgency=${format(forgeUrgency)}${if (captured) ", captured" else ""}${if (bankRisk > 0) ", bankRisk=${format(bankRisk)}" else ""}${if (comboReap > 0) ", comboFirst=${format(comboReap)}" else ""})"
        return ScoredAction(action, score, rationale)
    }

    private fun scoreFight(game: GameState, action: UseCreatureAction): ScoredAction {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val fightUse = action.useType as FightUse
        val attacker = player.creatures.find { it.instanceId == action.instanceId }
            ?: return ScoredAction(action, 0.0, "fight with missing creature")
        val target = opponent.creatures.find { it.instanceId == fightUse.targetInstanceId }
            ?: return ScoredAction(action, 0.0, "fight missing target")

        if (settings.combat.fightForecast) return scoreForecastFight(game, action, attacker, target)

        val targetThreat = evaluateCreatureThreat(target)
        val willKill = attacker.power >= target.power
        val killValue = if (willKill) targetThreat * settings.core.threatRemovalWeight else targetThreat * 0.3

        val survivalBonus = if (target.power < attacker.power) 0.5 else 0.0
        val attackerThreat = evaluateCreatureThreat(attacker)
        val riskPenalty = if (target.power >= attacker.power) attackerThreat * 0.5 else 0.0

        val myProduction = amberGenerationPotential(player)
        val opponentProduction = amberGenerationPotential(opponent)
        val boardControlDelta = (opponentProduction - myProduction) * settings.core.boardControlWeight

        val score = (killValue + survivalBonus - riskPenalty + boardControlDelta) * settings.core.fightWeight
        val amberControlThreat = evaluateAmberControlThreat(library.cardData(target.cardId))
        val rationale = buildString {
            append("fight ${attacker.cardId}(P${attacker.power}) vs ${target.cardId}(P${target.power})")
            append(", threat=${format(targetThreat)}")
            append(", willKill=$willKill")
            append(", boardDelta=${format(boardControlDelta)}")
            append(", survival=${format(survivalBonus)}")
            append(", risk=${format(riskPenalty)}")
            if (amberControlThreat > 0.0) append(", amberControl=${format(amberControlThreat)}")
        }
        return ScoredAction(action, score, rationale)
    }

    /** What a fight will really do, mirroring `ActionExecutor.fight` (elusive, redirect, armor, poison). */
    private data class FightForecast(
        val elusive: Boolean,
        val receiver: InPlayCard,
        val kills: Boolean,
        val dies: Boolean,
        val dealt: Int = 0,
        val taken: Int = 0
    )

    private fun forecastFight(game: GameState, attacker: InPlayCard, target: InPlayCard): FightForecast {
        val elusive = target.hasKeyword(Keyword.ELUSIVE) && !target.elusiveUsed &&
            !library.scriptFor(attacker.cardId).ignoresTauntAndElusiveWhenAttacking()
        val owner = game.player(target.controllerIndex)
        val idx = owner.creatures.indexOf(target)
        val receiver = if (target.traits.contains("specter") || idx < 0) target else
            listOfNotNull(owner.creatures.getOrNull(idx - 1), owner.creatures.getOrNull(idx + 1))
                .find { library.scriptFor(it.cardId).redirectsNeighborDamage() } ?: target
        if (elusive) return FightForecast(true, receiver, kills = false, dies = false)
        val assault = attacker.keywordValue(Keyword.ASSAULT)
        val hazardous = target.keywordValue(Keyword.HAZARDOUS)
        val atk = library.scriptFor(attacker.cardId).modifyFightDamage(true, attacker.power, game, target)
        val def = if (attacker.hasKeyword(Keyword.SKIRMISH)) 0 else
            library.scriptFor(target.cardId).modifyFightDamage(false, target.power, game, attacker)
        val dealt = (assault - receiver.armor).coerceAtLeast(0) + (atk - receiver.armor).coerceAtLeast(0)
        val taken = (hazardous - attacker.armor).coerceAtLeast(0) + (def - attacker.armor).coerceAtLeast(0)
        val kills = dealt >= receiver.power - receiver.damage ||
            (receiver === target && atk > 0 && attacker.hasKeyword(Keyword.POISON))
        val dies = taken >= attacker.power - attacker.damage || (def > 0 && target.hasKeyword(Keyword.POISON))
        return FightForecast(false, receiver, kills, dies, dealt, taken)
    }

    private fun scoreForecastFight(game: GameState, action: UseCreatureAction, attacker: InPlayCard, target: InPlayCard): ScoredAction {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val f = forecastFight(game, attacker, target)
        val targetThreat = evaluateCreatureThreat(target)
        val hasFightTrigger = Regex("(Fight|Fight/Reap|Play/Fight|Play/Fight/Reap):")
            .containsMatchIn(library.cardData(attacker.cardId)?.text.orEmpty())
        val rationale = StringBuilder("fight ${attacker.cardId}(P${attacker.power}) vs ${target.cardId}(P${target.power})")
        val score: Double
        if (f.elusive) {
            // Nothing is dealt either way; it only opens the target for a second attacker.
            val finisher = player.creatures.any {
                it.instanceId != attacker.instanceId && !it.exhausted && !it.stun &&
                    it.house == player.activeHouse && it.power >= target.power - target.damage
            }
            val pop = if (finisher) targetThreat * settings.core.threatRemovalWeight * settings.combat.elusivePopShare else 0.0
            score = (pop + if (hasFightTrigger) 0.5 else 0.0) * settings.core.fightWeight
            rationale.append(", elusive, finisher=$finisher, fightTrigger=$hasFightTrigger")
        } else {
            val killedThreat = evaluateCreatureThreat(f.receiver)
            // Gang kill (human Giulia logs: a bad turn spent killing Ether Spider, which deals no damage
            // when fighting): a fight that cannot kill alone still counts when the other ready fighters
            // finish the target this turn.
            val gang = settings.combat.gangKill && !f.kills && f.receiver === target &&
                (library.scriptFor(target.cardId).capturesOpponentAmberGains() || target.capturedAmber >= settings.combat.gangKillMinCaptured) && run {
                val others = player.creatures.filter {
                    it.instanceId != attacker.instanceId && !it.exhausted && !it.stun && it.house == player.activeHouse
                }.sumOf { forecastFight(game, it, target).let { o -> if (o.elusive) 0 else o.dealt } }
                f.dealt + others >= target.power - target.damage
            }
            val killValue = if (f.kills) killedThreat * settings.core.threatRemovalWeight
                else if (gang) killedThreat * settings.core.threatRemovalWeight * settings.combat.gangKillShare
                else targetThreat * 0.3
            val survivalBonus = if (!f.dies) 0.5 else 0.0
            // Grommid's own ban ("you cannot play creatures") ends when it dies: while creatures sit in hand its
            // death, or damage toward it, is a gain (owner: killed it as early as possible).
            val stuck = if (settings.cards.grommidExit && attacker.cardId == "grommid") stuckCreatures(player, attacker.cardId) else 0
            val exitGain = if (stuck > 0) settings.cards.grommidStuckValue * stuck *
                (if (f.dies) 1.0 else (f.taken.toDouble() / (attacker.power - attacker.damage).coerceAtLeast(1)).coerceAtMost(1.0)) else 0.0
            val riskPenalty = if (f.dies && stuck == 0) evaluateCreatureThreat(attacker) * 0.5 else 0.0
            // Fighting for board control only pays when the fight removes a creature: a fight that
            // neither kills nor survives just loses our creature (Silvertooth into a 6-power taunt).
            val boardControlDelta = if (!f.kills && !gang) 0.0 else
                (amberGenerationPotential(opponent) - amberGenerationPotential(player)) * settings.core.boardControlWeight
            score = (killValue + survivalBonus - riskPenalty + boardControlDelta + exitGain) * settings.core.fightWeight
            rationale.append(", threat=${format(targetThreat)}, willKill=${f.kills}, gang=$gang, dies=${f.dies}")
            if (exitGain > 0) rationale.append(", banExit=${format(exitGain)}")
            if (f.receiver !== target) rationale.append(", damageGoesTo=${f.receiver.cardId}")
            rationale.append(", boardDelta=${format(boardControlDelta)}, survival=${format(survivalBonus)}, risk=${format(riskPenalty)}")
        }
        val amberControlThreat = evaluateAmberControlThreat(library.cardData(target.cardId))
        if (amberControlThreat > 0.0) rationale.append(", amberControl=${format(amberControlThreat)}")
        return ScoredAction(action, score, rationale.toString())
    }

    /** Amber the card's own play effect makes us lose unconditionally (top-level LoseAmber on ourselves). */
    private fun selfAmberCost(cardId: String): Int {
        val effect = (library.scriptFor(cardId) as? com.aember.analyzer.domain.engine.dsl.DslCardScript)?.definition?.playEffect ?: return 0
        val top = (effect as? com.aember.analyzer.domain.engine.dsl.Sequence)?.effects ?: listOf(effect)
        return top.filterIsInstance<com.aember.analyzer.domain.engine.dsl.LoseAmber>()
            .filter { it.player == com.aember.analyzer.domain.engine.dsl.SelfPlayer }.sumOf { it.amount }
    }

    /** Amber an action moves: what we gain and what the opponent loses (steal, capture, loss). */
    private data class AmberSwing(val gained: Int, val taken: Int)

    private fun amberSwing(effect: Effect, game: GameState, player: PlayerState): AmberSwing? {
        val opponent = game.opponent(player)
        return when (effect) {
            is GainAmber -> AmberSwing(effect.amount, 0)
            is StealAmber -> {
                val stolen = if (opponent.amberCannotBeStolen) 0 else minOf(effect.amount, opponent.amber)
                AmberSwing(stolen, stolen)
            }
            // "Choose an enemy creature: it captures from its own side."
            is CaptureEach -> AmberSwing(
                0, if (opponent.creatures.isEmpty()) 0 else minOf(effect.amountPerEach, opponent.amber)
            )
            is LoseAmberOpponent -> AmberSwing(0, minOf(effect.amount, opponent.amber))
            is RepeatCount -> (effect.effect as? LoseAmberOpponent)?.let {
                AmberSwing(0, minOf(it.amount * effect.count(game, player), opponent.amber))
            }
            else -> null
        }
    }

    /** The action's value on the reap scale, or null when its effect does not move amber. */
    private fun creatureActionValue(game: GameState, action: UseCreatureAction, abilityId: String): ScoredAction? {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val creature = player.creatures.firstOrNull { it.instanceId == action.instanceId } ?: return null
        val effect = (library.scriptFor(creature.cardId) as? DslCardScript)?.definition
            ?.actionAbilities?.find { it.first == abilityId }?.second ?: return null
        val swing = amberSwing(effect, game, player) ?: return null
        if (swing.gained == 0 && swing.taken == 0) {
            return ScoredAction(action, 0.1, "use ${creature.cardId}'s action, nothing to gain or take")
        }
        val captured = settings.combat.captureAwareReap &&
            opponent.creatures.any { library.scriptFor(it.cardId).capturesOpponentAmberGains() }
        val gained = swing.gained * (if (captured) settings.combat.capturedReapValue else 1.0)
        val urgency = if (captured || swing.gained == 0) 0.0 else forgeUrgency(player)
        val cost = ForgeRules.keyCost(library, game, opponent)
        val denies = swing.taken > 0 && opponent.amber >= cost && opponent.amber - swing.taken < cost
        val score = (gained + settings.combat.actionDenyShare * swing.taken + urgency +
            (if (denies) settings.combat.actionForgeDenyBonus else 0.0)) * settings.core.reapWeight
        return ScoredAction(
            action, score,
            "use ${creature.cardId}'s action (gain ${swing.gained}, take ${swing.taken}${if (denies) ", stops a forge" else ""})"
        )
    }

    private fun forgeUrgency(player: PlayerState): Double = when {
        player.amber >= 6 -> 0.0 // already forging this turn, extra amber less urgent
        player.amber >= settings.core.forgeUrgencyThreshold -> settings.core.forgeUrgencyBonus
        player.amber >= settings.core.forgeUrgencyThreshold - 1 -> settings.core.secondKeyUrgencyBonus
        else -> 0.0
    }

    private fun scoreCreatureAbility(game: GameState, action: UseCreatureAction): ScoredAction {
        val use = action.useType as ActionAbilityUse
        if (settings.combat.creatureActionByEffect) creatureActionValue(game, action, use.abilityId)?.let { return it }
        // Omni is often powerful; generic action abilities get a moderate tactical score
        val abilityBase = if (use.abilityId == "Omni") 1.2 else 0.9
        val score = abilityBase * settings.core.actionAbilityWeight
        val rationale = "use ${action.instanceId}'s ${use.abilityId}"
        return ScoredAction(action, score, rationale)
    }

    private fun scoreUseArtifact(game: GameState, action: UseArtifactAction): ScoredAction {
        val player = game.activePlayer()
        val artifact = player.artifacts.find { it.instanceId == action.instanceId }
        val catalog = artifact?.let { library.cardData(it.cardId) }
        val text = catalog?.text?.lowercase() ?: ""
        val wipesHand = text.contains("shuffle your hand") && text.contains("into your deck")
        // Masterplan with a key cheat beneath: fire the Omni only when the cheat forges now.
        val beneathCheat = artifact?.takeIf { settings.keys.masterplanKeyCheat && it.cardId == "masterplan" }
            ?.beneathCardIds?.firstOrNull()
            ?.let { id -> situational.keyCheatNeed(id, game, player)?.let { id to it } }
        val base = when {
            beneathCheat != null && player.amber >= beneathCheat.second -> 1.0 + settings.keys.keyCheatPlayBonus
            beneathCheat != null -> -1.0
            wipesHand && player.hand.size <= 1 -> 1.4
            wipesHand -> 0.1
            else -> 1.0
        }
        val ownOnly = settings.cards.ownRemovalGuard && artifact != null &&
            (library.scriptFor(artifact.cardId) as? DslCardScript)?.definition
                ?.actionAbilities?.find { it.first == action.abilityId }?.second
                ?.let { RemovalTargets.onlyOwn(it, game, player) } == true
        val seedInfo = if (settings.picks.seedTiming && artifact?.cardId == "nepenthe-seed") seedAdjust(game, player, artifact) else null
        val pointless = settings.cards.ownRemovalGuard && artifact != null && isPointlessUse(game, player, artifact.cardId, action.abilityId)
        val penalty = if (ownOnly || pointless) settings.cards.ownRemovalPenalty else 0.0
        val score = (base + (seedInfo?.first ?: 0.0) - penalty) * settings.core.actionAbilityWeight
        val rationale = buildString {
            if (seedInfo != null) append("seed adj=${format(seedInfo.first)}${seedInfo.second}; ")
            append("use artifact ${artifact?.cardId ?: action.instanceId}'s ${action.abilityId}")
            if (beneathCheat != null) append(", beneath ${beneathCheat.first} needs ${beneathCheat.second} (amber ${player.amber})")
            if (ownOnly) append(", onlyOwnTargets")
            if (pointless) append(", pointless")
            if (wipesHand) append(", handWipe with ${player.hand.size} cards in hand")
        }
        return ScoredAction(action, score, rationale)
    }

    /** A mandatory "deal damage to a creature" with no enemy to take it, or "use a friendly creature" with none ready. */
    private fun isPointlessUse(game: GameState, player: PlayerState, cardId: String, abilityId: String): Boolean {
        val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition
            ?.actionAbilities?.find { it.first == abilityId }?.second
        val target = (effect as? DealDamage)?.target
        return when {
            target is AnyCreature && target.scope == Scope.ONE ->
                game.opponent(player).creatures.isEmpty() && player.creatures.isNotEmpty()
            effect is UseCreature -> player.creatures.none { !it.exhausted }
            else -> false
        }
    }

    private fun evaluateCreatureThreat(creature: InPlayCard): Double {
        return situational.creatureWorth(creature)
    }

    /**
     * Detects ongoing amber-control effects from card text.
     * Higher values make the AI prioritize removing lock/tax creatures
     * like Ether Spider, Drumble, and Grabber-Jammer.
     */
    private fun evaluateAmberControlThreat(catalog: CatalogCard?): Double {
        return situational.amberControlThreat(catalog)
    }

    private fun amberGenerationPotential(player: PlayerState): Int {
        return player.creatures.count { !it.exhausted && !it.stun }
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
        if (!isHighValueCreature(catalog)) return 0.0

        val protectors = player.creatures.mapIndexed { index, creature ->
            val isProtector = creature.hasKeyword(Keyword.TAUNT) ||
                library.scriptFor(creature.cardId).protectsNeighbors()
            index to isProtector
        }.filter { it.second }

        if (protectors.isEmpty()) return 0.0

        val leftProtector = protectors.minByOrNull { it.first }?.first == 0
        val rightProtector = protectors.maxByOrNull { it.first }?.first == player.creatures.size - 1

        val preferredIndex = when {
            leftProtector && rightProtector -> if (player.creatures.size <= 2) 0 else player.creatures.size
            leftProtector -> 0
            rightProtector -> player.creatures.size
            else -> player.creatures.size
        }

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

    private fun stuckCreatures(player: PlayerState, selfId: String): Int =
        player.hand.count { id -> id != selfId && library.cardData(id)?.type == CardType.CREATURE }

    private fun isProtectorCard(cardId: String, catalog: CatalogCard?): Boolean =
        library.scriptFor(cardId).protectsNeighbors() || catalog?.keywords?.any { it.equals("taunt", ignoreCase = true) } == true

    /** A creature worth shielding: high value by printed stats, holding captured amber, or itself a capture engine (Ether Spider). */
    private fun worthProtecting(creature: InPlayCard): Boolean {
        val card = library.cardData(creature.cardId) ?: return false
        if (isProtectorCard(creature.cardId, card)) return false
        return creature.capturedAmber > 0 || library.scriptFor(creature.cardId).capturesOpponentAmberGains() || isHighValueCreature(card)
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
        val shielded = isProtectorCard(neighbor.cardId, library.cardData(neighbor.cardId)) ||
            (inner != null && isProtectorCard(inner.cardId, library.cardData(inner.cardId)))
        if (shielded || !worthProtecting(neighbor)) return 0.0
        if (isProtectorCard(catalog.id, catalog)) return settings.combat.protectorPlacementBonus
        val protectorComing = (player.hand + player.library).any { id -> id != catalog.id && library.cardData(id)?.let { isProtectorCard(id, it) && it.type == CardType.CREATURE } == true }
        return if (protectorComing) -settings.combat.protectorPlacementBonus else 0.0
    }

    private fun isHighValueCreature(catalog: CatalogCard): Boolean {
        if ((catalog.power ?: 0) >= 4) return true
        val text = catalog.text.lowercase()
        val recurringAmber = (text.contains("reap:") || text.contains("fight:")) &&
            text.contains("amber") &&
            (text.contains("gain") || text.contains("steal") || text.contains("capture"))
        if (recurringAmber) return true
        val keywords = catalog.keywords.map { it.lowercase() }
        if (keywords.contains("skirmish") || keywords.contains("assault") || keywords.contains("hazardous")) return true
        return false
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

    private fun format(value: Double): String = String.format("%.2f", value)

    private data class ScoredAction(
        val action: Action,
        val score: Double,
        val rationale: String
    )
}
