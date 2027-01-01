package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House


/**
 * Heuristic valuation of wipes and bounces (Phase 6a, no lookahead). First increment: waste avoidance — a wipe
 * played while our own board is worth more than the enemy's throws the card away.
 *
 * A richer hold/forced/decay design was tried and A/B-measured worse (tier Spearman 0.537 -> 0.46-0.49): in this
 * AI-vs-AI key race, eager board resets are strong, so wipes are still played eagerly on even boards.
 */
class WipeValuation(
    private val library: CardLibrary,
    private val settings: AISettings,
    private val knowledge: AiKnowledge = AiKnowledge.bundled,
    private val creatures: CreatureValuation = CreatureValuation(library, settings),
    private val stuns: StunValuation = StunValuation(settings),
    private val epicQuest: EpicQuestPlan = EpicQuestPlan(library, settings)
) {

    val tags: Map<String, SituationalTag> by lazy { knowledge.situationalTags(settings.wipes.aoaWipes, settings.wipes.wcWipes, settings.wipes.mmWipes)
        .filterKeys { settings.wipes.quintrinoJudged || it != "quintrino-flux" }
        .filterKeys { settings.cards.sacrificeJudged || it != "life-for-a-life" } }

    fun tagFor(cardId: String): SituationalTag? = tags[CardKey.id(cardId)]

    fun tagFor(catalog: CatalogCard?): SituationalTag? = catalog?.let { tags[it.id] }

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
        val enemy = impact?.first ?: opponent.creatures.sumOf { creatures.creatureWorth(it) }
        val own = impact?.second ?: player.creatures.sumOf { creatures.creatureWorth(it) }
        val factor = if (tag == SituationalTag.WIPE_FULL) 1.0 else settings.wipes.wipeSoftFactor
        return (enemy - own) * factor
    }

    /** Cost of the chains a wipe gains (Gateway to Dis and Coward's End: 3, Save the Pack: 1), in the same worth units. */
    fun wipeChainCost(cardId: String): Double {
        if (!settings.wipes.wipeChainAware) return 0.0
        val n = library.cardData(cardId)?.tags?.amount(CardTag.CHAINS) ?: return 0.0
        return n * settings.wipes.wipeChainUnit
    }

    /**
     * (enemy worth lost, own worth lost) for the card's play effect, or null when the
     * effect is not a recognized board effect.
     */
    fun wipeImpact(cardId: String, game: GameState): Pair<Double, Double>? {
        val effect = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect ?: return null
        return impactOf(effect, game)
    }

    private fun impactOf(effect: Effect, game: GameState): Pair<Double, Double>? {
        val tally = Tally(game)
        walk(effect, tally)
        return if (tally.understood) tally.enemy to tally.own else null
    }

    /** True for a one-shot artifact ability that sacrifices itself to destroy each creature, on a board not worth it. */
    fun holdsOmniWipe(effect: Effect?, game: GameState): Boolean {
        val wipes = settings.wipes
        if (!wipes.omniWipeGuard || effect !is Sequence || SacrificeSelf !in effect.effects) return false
        if (effect.effects.none { it is Destroy && (it.target as? AnyCreature)?.scope == Scope.ALL }) return false
        val (enemy, own) = impactOf(effect, game) ?: return false
        return enemy - own < wipes.omniWipeMinWorth
    }

    /** Worth of the victims on each side, filled while walking the effect. */
    private inner class Tally(val game: GameState) {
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
                val worth = (creatures.creatureWorth(it) + capturedSwing + settings.wipes.wipeBodyValue) * weight
                if (it.controllerIndex == me) own += worth else enemy += worth
            }
        }
    }

    private fun walk(e: Effect, tally: Tally) {
        val game = tally.game
        val all = tally.all
        when (e) {
            is Sequence -> e.effects.forEach { walk(it, tally) }
            is DestroyEach -> tally.hit(all.filter { matches(e.filter, it) })
            is DestroyAllButStrongestEachSide -> tally.hit(game.players.flatMap { s ->
                val keep = s.creatures.maxByOrNull { it.power }
                s.creatures.filter { it !== keep }
            })
            is Destroy -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) tally.hit(all)
            is DestroyWeakCreatures -> tally.hit(all.filter { it.power <= e.powerThreshold })
            // Three Fates: the N most powerful creatures of BOTH sides (same order as the resolver).
            is DestroyMostPowerful -> if (settings.wipes.mostPowerfulWipe) tally.hit(all.sortedByDescending { it.power + it.damage }.take(e.amount))
            is DealDamage -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) {
                tally.hit(all.filter { it.power - it.damage <= (e.amount - it.armorLeft).coerceAtLeast(0) })
            }
            is ReturnToHand -> if ((e.target as? AnyCreature)?.scope == Scope.ALL) {
                tally.hit(all, 0.5)
                if (settings.wipes.replayBounce) tally.own -= replayCredit(game, all.filter { it.controllerIndex == tally.me })
            }
            // Epic Quest: our own creatures leave the board; they come back through the archives, so only part of them is lost.
            is Archive -> if (settings.wipes.archiveOwnGuard) {
                val target = e.target
                if (target is FriendlyCreatureWithTrait && target.scope == Scope.ALL) {
                    val mine = game.activePlayer().creatures.filter { target.trait.lowercase() in it.traits }
                    if (settings.keys.epicQuestEarly && epicQuest.startable(game.activePlayer())) {
                        // The plan archives the Knights on purpose: they return with the archive and count as Sanctum plays.
                        tally.hit(mine, settings.keys.epicQuestKnightWeight)
                    } else {
                        tally.hit(mine, 0.5)
                        tally.own -= replayCredit(game, mine)
                    }
                    tally.understood = true
                }
            }
            // Blinding Light: not a wipe; what it costs is the stun of the best house to name.
            is Stun -> if (settings.wipes.stunHouseSmart && e.target is AllCreaturesOfChosenHouse) {
                val pick = stuns.best(game, game.activePlayer())
                tally.understood = true
                tally.enemy += pick.enemy
                tally.own += pick.own
            }
            is CustomEffect -> if (settings.wipes.aoaWipes) e.victims?.let { tally.hit(it(game, game.activePlayer())) }
            else -> Unit
        }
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
     * Value of bouncing our own creatures to replay their "Play:" effect this turn (human Hysteria logs:
     * Shooler bounced and replayed for a second steal). Only creatures of the active house can be replayed
     * right away; others get a third of the credit.
     */
    fun replayCredit(game: GameState, creatures: List<InPlayCard>): Double {
        val house = game.activePlayer().activeHouse
        return creatures.sumOf { c ->
            val tags = library.cardData(c.cardId)?.tags ?: return@sumOf 0.0
            if (CardTag.PLAY !in tags) 0.0
            else if (house == null || c.house == house) settings.wipes.replayValue else settings.wipes.replayValue / 3
        }
    }

    /** True when another card of [house] is in hand (the wipe's house is coming back). */
    fun houseComesBack(player: PlayerState, house: House, excludeCardId: String?): Boolean {
        return player.hand.any { CardKey.id(it) != excludeCardId?.let(CardKey::id) && library.cardData(it, player.deck)?.house == house }
    }
}
