package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/**
 * Tags for cards whose play value depends heavily on the board situation
 * (board wipes and soft resets). Loaded from `ai/situational-cards.txt`.
 */
enum class SituationalTag { WIPE_FULL, WIPE_SOFT }

/**
 * Heuristic situational valuation (Phase 6a, no lookahead). First increment:
 * waste avoidance — a wipe played while our own board is worth more than the
 * enemy's throws the card away; into an empty enemy board it is a pure waste.
 *
 * A richer hold/forced/decay design was tried and A/B-measured worse
 * (tier Spearman 0.537 → 0.46-0.49): in this AI-vs-AI key race, eager board
 * resets are strong, so wipes are still played eagerly on even boards.
 */
class SituationalValuation(
    private val library: CardLibrary,
    private val settings: AISettings
) {

    val tags: Map<String, SituationalTag> by lazy { load() }

    fun tagFor(cardId: String): SituationalTag? = tags[cardId]

    fun tagFor(catalog: CatalogCard?): SituationalTag? = catalog?.let { tags[it.id] }

    /**
     * Creature worth used by both fight evaluation and wipe deltas:
     * power + captured amber + keywords + amber-control text threat.
     */
    fun creatureWorth(creature: InPlayCard): Double {
        var worth = creature.power * 0.1 + creature.capturedAmber * 0.5
        if (creature.hasKeyword(Keyword.SKIRMISH)) worth += 1.0
        if (creature.hasKeyword(Keyword.HAZARDOUS)) worth += 1.0
        if (creature.hasKeyword(Keyword.ELUSIVE)) worth += 0.5
        if (creature.hasKeyword(Keyword.TAUNT)) worth += 0.5
        if (creature.hasKeyword(Keyword.ASSAULT)) worth += 0.5
        worth += amberControlThreat(library.cardData(creature.cardId)) * settings.core.amberControlThreatWeight
        return worth
    }

    /**
     * Enemy board worth destroyed minus own board worth lost for a wipe of [tag].
     * When the card's play effect is understood ([wipeImpact]) only the creatures it
     * would really hit count, so a filtered wipe (Save the Pack, Curiosity...) is
     * judged on its actual victims and not on the whole board.
     */
    fun wipeDelta(game: GameState, tag: SituationalTag, cardId: String? = null): Double {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val impact = cardId?.let { wipeImpact(it, game) }
        val enemy = impact?.first ?: opponent.creatures.sumOf { creatureWorth(it) }
        val own = impact?.second ?: player.creatures.sumOf { creatureWorth(it) }
        val factor = if (tag == SituationalTag.WIPE_FULL) 1.0 else settings.wipes.wipeSoftFactor
        return (enemy - own) * factor
    }

    /** Cost of the chains a wipe gains (Gateway to Dis and Coward's End: 3, Save the Pack: 1), in the same worth units. */
    fun wipeChainCost(cardId: String): Double {
        if (!settings.wipes.wipeChainAware) return 0.0
        val text = library.cardData(cardId)?.text ?: return 0.0
        val n = Regex("gain (\\d+) chains?", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull() ?: return 0.0
        return n * settings.wipes.wipeChainUnit
    }

    /**
     * (enemy worth lost, own worth lost) for the card's play effect, or null when the
     * effect is not a recognised board effect.
     */
    fun wipeImpact(cardId: String, game: GameState): Pair<Double, Double>? {
        val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect ?: return null
        val me = game.activePlayer().index
        val all = game.players.flatMap { it.creatures }
        var enemy = 0.0
        var own = 0.0
        var understood = false
        fun hit(victims: List<InPlayCard>, weight: Double = 1.0) {
            understood = true
            victims.forEach {
                // Captured amber on a dying creature goes to the other side: a full point of swing, not the half point
                // creatureWorth carries (chain wipes: "with a lot of amber captured it is definitely not worth it").
                val capturedSwing = if (settings.wipes.wipeChainAware) it.capturedAmber * (settings.wipes.wipeCapturedWeight - 0.5) else 0.0
                val worth = (creatureWorth(it) + capturedSwing) * weight
                if (it.controllerIndex == me) own += worth else enemy += worth
            }
        }
        fun walk(e: Effect) {
            when (e) {
                is Sequence -> e.effects.forEach(::walk)
                is DestroyEach -> hit(all.filter { matches(e.filter, it) })
                is DestroyAllButStrongestEachSide -> hit(game.players.flatMap { s ->
                    val keep = s.creatures.maxByOrNull { it.power }
                    s.creatures.filter { it !== keep }
                })
                is Destroy -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) hit(all)
                is DestroyWeakCreatures -> hit(all.filter { it.power <= e.powerThreshold })
                // Three Fates: the N most powerful creatures of BOTH sides (same order as the resolver).
                is DestroyMostPowerful -> if (settings.wipes.mostPowerfulWipe) hit(all.sortedByDescending { it.power + it.damage }.take(e.amount))
                is DealDamage -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) {
                    hit(all.filter { it.power - it.damage <= (e.amount - it.armor).coerceAtLeast(0) })
                }
                is ReturnToHand -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) {
                    hit(all, 0.5)
                    if (settings.wipes.replayBounce) own -= replayCredit(game, all.filter { it.controllerIndex == me })
                }
                is CustomEffect -> if (settings.wipes.aoaWipes) e.victims?.let { hit(it(game, game.activePlayer())) }
                else -> Unit
            }
        }
        walk(effect)
        return if (understood) enemy to own else null
    }

    /**
     * Nature's Call style bounce ("return up to N creatures") against a board that stores amber: every
     * captured amber on the bounced enemy creatures goes to us, and a capture engine (Ether Spider) is
     * stripped for a turn (human logs: Nature's Call was played as soon as possible onto a loaded spider).
     * The picks mirror `EffectResolver.returnUpToCreatures` (highest threat first). Zero for other cards.
     */
    fun bounceValue(cardId: String, game: GameState): Double {
        val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect ?: return 0.0
        fun findMax(e: Effect): Int? = when (e) {
            is ReturnUpToCreaturesToHand -> e.max
            is Sequence -> e.effects.mapNotNull(::findMax).maxOrNull()
            else -> null
        }
        val max = findMax(effect) ?: return 0.0
        val picks = game.opponent().creatures
            .sortedByDescending { it.power + it.capturedAmber * 2 + it.upgrades.size * 2 }.take(max)
        val released = picks.sumOf { it.capturedAmber }
        val engines = picks.count { library.scriptFor(it.cardId).capturesOpponentAmberGains() }
        return minOf(settings.wipes.bounceCapturedCap, released * settings.wipes.bounceCapturedWeight + engines * settings.wipes.bounceEngineBonus)
    }

    /**
     * Risk-weighted cost of adding [gain] amber to a bank that a "steal all but N" card in the opponent's deck
     * could take (owner notes: against Too Much to Protect style decks the bank is kept to 7-8, even when that
     * is not effective). Only the amber above N is exposed; the chance that a copy is in the opponent's hand is
     * estimated from their decklist minus the cards visible in play, discard and purged.
     */
    fun bankExposurePenalty(game: GameState, player: PlayerState, gain: Int): Double {
        if (gain <= 0) return 0.0
        val opp = game.opponent(player)
        val visible = (opp.discard + opp.purged + opp.creatures.map { it.cardId } + opp.artifacts.map { it.cardId })
            .groupingBy { it }.eachCount().toMutableMap()
        var unseen = 0
        var risk = 0.0
        var keep = Int.MAX_VALUE
        for (dc in opp.deck.cards) {
            val seen = visible[dc.cardId] ?: 0
            val left = (dc.count - seen).coerceAtLeast(0)
            if (left == 0) continue
            visible[dc.cardId] = (seen - dc.count).coerceAtLeast(0)
            unseen += left
            val text = library.cardData(dc.cardId)?.text ?: continue
            val n = Regex("steal all but (\\d+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            risk += left
            keep = minOf(keep, n)
        }
        if (unseen == 0 || risk == 0.0) return 0.0
        val pInHand = minOf(1.0, risk * opp.hand.size.coerceAtLeast(1) / unseen)
        val exposed = (player.amber + gain - keep).coerceAtLeast(0) - (player.amber - keep).coerceAtLeast(0)
        return settings.keys.bankRestraintWeight * pInHand * exposed
    }

    /**
     * Value of bouncing our own creatures to replay their "Play:" effect this turn (human Hysteria logs:
     * Shooler bounced and replayed for a second steal). Only creatures of the active house can be replayed
     * right away; others get a third of the credit.
     */
    fun replayCredit(game: GameState, creatures: List<InPlayCard>): Double {
        val house = game.activePlayer().activeHouse
        return creatures.sumOf { c ->
            val text = library.cardData(c.cardId)?.text ?: return@sumOf 0.0
            if (!text.contains("Play:")) 0.0
            else if (house == null || c.house == house) settings.wipes.replayValue else settings.wipes.replayValue / 3
        }
    }

    /**
     * Amber the player needs on hand to play a key-cheat card for its forge, or null when
     * [cardId] is not a (simple) key cheat. Key Charge / Chota Hazri lose 1A first, so they
     * need the key cost plus one; Key of Darkness forges at +6 (+2 if the opponent has no amber).
     */
    fun keyCheatNeed(cardId: String, game: GameState, player: PlayerState): Int? {
        val cost = com.aember.analyzer.domain.engine.ForgeRules.keyCost(library, game, player) + player.keyCostNextTurnBonus
        return when (cardId) {
            "key-charge", "chota-hazri" -> cost + 1
            "key-of-darkness" -> cost + if (game.opponent(player).amber == 0) 2 else 6
            // +9 cost reduced by 1 per card left in hand; its own amber icon pays 1 before the forge.
            "key-abduction" -> {
                // our Mars creatures return to hand first, so they shrink the cost as well
                val returned = if (settings.keys.abductionCountsReturned)
                    player.creatures.count { it.house == House.MARS } else 0
                (cost + 9 - (player.hand.size - 1).coerceAtLeast(0) - returned - 1).coerceAtLeast(1)
            }
            else -> null
        }
    }

    /** Condition state of a card whose effect is wasted unless the board/amber situation fits. */
    data class ConditionalCard(val useful: Boolean, val worthHolding: Boolean, val note: String, val playBonus: Double = 0.0)

    /**
     * Too Much to Protect needs `tmtpMinSteal` stealable amber (default 3: opponent 9+), Fogbank needs an enemy board that
     * would fight us. (Lash of Broken Dreams is a reusable artifact, so it is fine to play at any time.)
     * Null for cards without a situational condition.
     */
    fun conditionalCard(cardId: String, game: GameState, player: PlayerState): ConditionalCard? {
        val opp = game.opponent(player)
        return when (cardId) {
            "too-much-to-protect" -> {
                val steal = (opp.amber - 6).coerceAtLeast(0)
                val combo = settings.keys.tmtpComboDeny && steal >= 1 && steal < settings.keys.tmtpMinSteal &&
                    tmtpComboDeniesForge(game, player)
                ConditionalCard(
                    useful = !settings.keys.tmtpHold || steal >= settings.keys.tmtpMinSteal || combo,
                    worthHolding = true,
                    note = "opp amber ${opp.amber}, steals $steal" + if (combo) ", hand denies the forge" else "",
                    playBonus = if (combo) settings.keys.tmtpComboBonus else 0.0
                )
            }
            "fogbank" -> if (!settings.keys.fogbankHold) null else ConditionalCard(
                useful = opp.creatures.size >= 2 && player.creatures.isNotEmpty(),
                worthHolding = opp.creatures.isNotEmpty() || player.creatures.isNotEmpty(),
                note = "creatures own ${player.creatures.size} enemy ${opp.creatures.size}"
            )
            else -> null
        }
    }

    /**
     * Human Kadence rule: Too Much to Protect leaves the opponent at 6, which still forges at cost 6,
     * so at 7-8 it is only worth playing when the other steal / capture / lose / Doorstep cards that can
     * be played this turn (active house) take the opponent below their key cost after it.
     */
    private fun tmtpComboDeniesForge(game: GameState, player: PlayerState): Boolean {
        val opp = game.opponent(player)
        val house = player.activeHouse ?: library.cardData("too-much-to-protect")?.house
        var remaining = 6
        var skippedSelf = false
        for (id in player.hand) {
            if (id == "too-much-to-protect" && !skippedSelf) { skippedSelf = true; continue }
            if (library.cardData(id)?.house != house) continue
            val effect = (library.scriptFor(id) as? DslCardScript)?.definition?.playEffect ?: continue
            remaining = amberAfter(effect, remaining)
        }
        return remaining < com.aember.analyzer.domain.engine.ForgeRules.keyCost(library, game, opp)
    }

    /** Opponent amber left after [effect] (steals, captures from the opponent, losses, Doorstep caps). */
    private fun amberAfter(effect: Effect, amber: Int): Int = when (effect) {
        is StealAmber -> (amber - effect.amount).coerceAtLeast(0)
        is CaptureAmber -> if (effect.from == OpponentPlayer) (amber - effect.amount).coerceAtLeast(0) else amber
        is LoseAmberOpponent -> (amber - effect.amount).coerceAtLeast(0)
        is LoseAmber -> if (effect.player == OpponentPlayer) (amber - effect.amount).coerceAtLeast(0) else amber
        is ReduceAmberTo -> if (amber >= effect.threshold) minOf(amber, effect.cap) else amber
        is Sequence -> effect.effects.fold(amber) { a, e -> amberAfter(e, a) }
        else -> amber
    }

    private val burstWeights: Map<String, Int> by lazy {
        val stream = javaClass.getResourceAsStream("/ai/burst-cards.txt") ?: return@lazy emptyMap()
        stream.bufferedReader().readLines()
            .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                val w = parts.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
                if (parts.size != 2) null else parts[0] to w
            }.toMap()
    }
    private val burstCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Sum of burst-card weights x copies in the player's deck (see ai/burst-cards.txt). */
    fun burstScore(player: PlayerState): Int =
        burstCache.getOrPut(player.deck.uuid) {
            player.deck.cards.sumOf { (burstWeights[it.cardId] ?: 0) * it.count }
        }

    /** True when this deck is a burst deck and the burst-hold rule is on: key cheats are kept from turn one. */
    fun holdsKeyCheatsAlways(player: PlayerState): Boolean =
        settings.keys.burstHold && burstScore(player) >= settings.keys.burstThreshold

    /** True when another card of [house] is in hand (the wipe's house is coming back). */
    fun houseComesBack(player: PlayerState, house: House, excludeCardId: String?): Boolean {
        return player.hand.any { it != excludeCardId && library.cardData(it)?.house == house }
    }

    private fun load(): Map<String, SituationalTag> =
        load("/ai/situational-cards.txt") + if (settings.wipes.aoaWipes) load("/ai/situational-cards-aoa.txt") else emptyMap()

    private fun load(resource: String): Map<String, SituationalTag> {
        val stream = javaClass.getResourceAsStream(resource) ?: return emptyMap()
        return stream.bufferedReader().readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(Regex("\\s+"))
                if (parts.size != 2) return@mapNotNull null
                val tag = runCatching { SituationalTag.valueOf(parts[1]) }.getOrNull() ?: return@mapNotNull null
                parts[0] to tag
            }
            .toMap()
    }

    /**
     * Detects ongoing amber-control effects from card text.
     * Higher values make the AI prioritize removing lock/tax creatures
     * like Ether Spider, Drumble, and Grabber-Jammer.
     */
    fun amberControlThreat(catalog: CatalogCard?): Double {
        if (catalog == null) return 0.0
        val text = catalog.text.lowercase()

        if (text.contains("cannot forge")) return 2.0

        if (text.contains("gains amber") && text.contains("capture")) return 1.8

        if (text.contains("keys cost") || (text.contains("forge") && text.contains("additional") && text.contains("amber"))) {
            return 1.5
        }

        val hasRecurringTrigger = text.contains("reap:") || text.contains("fight:") || text.contains("action:")
        if (hasRecurringTrigger && text.contains("amber") && (text.contains("steal") || text.contains("capture"))) {
            return 1.2
        }

        if (text.contains("amber") && (text.contains("steal") || text.contains("capture") || text.contains("opponent loses"))) {
            return 0.5
        }

        return 0.0
    }
}
