package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard

/** Rough worth, in amber, of playing a card now: what Mimicry and Nepenthe Seed choose between. */
class CardPlayValuation(private val context: AiContext, private val arise: AriseValuation) {
    private val library = context.library
    private val picks = context.settings.picks

    /** [asCopy]: Mimicry copying it, so no bonus icons and no house restriction. */
    fun value(id: String, game: GameState, me: PlayerState, asCopy: Boolean): Double {
        val card = library.cardData(id, me.deck) ?: return 0.0
        val houseFactor = if (asCopy || card.house == me.activeHouse) 1.0 else picks.pickOffHouseFactor
        if (card.type == CardType.CREATURE) return arise.replayValue(id) * houseFactor
        if (card.type == CardType.ARTIFACT) return 0.6 * houseFactor + card.amber
        if (card.type == CardType.UPGRADE) return 0.4 * houseFactor + card.amber
        val pip = if (asCopy) 0.0 else card.amber.toDouble()
        val need = context.keyCheats.keyCheatNeed(id, game, me)
        if (need != null) return keyCheatValue(me.amber, need, pip) * houseFactor + pip
        return actionValue(card, game, me) * houseFactor + pip
    }

    /** Mimicry waits while the opponent's discard has nothing worth copying; a great copy is played first. */
    fun mimicryAdjust(game: GameState, me: PlayerState): Pair<Double, String> {
        val best = game.opponent(me).discard.filter { library.cardData(it)?.type == CardType.ACTION }
            .maxOfOrNull { value(it, game, me, true) }
        val adj = when {
            best == null -> -1.5
            best < picks.mimicryMinValue -> -(picks.mimicryMinValue - best) * 1.5 - 0.3
            else -> minOf(1.0, (best - picks.mimicryMinValue) * picks.pickValueWeight)
        }
        return adj to "mimicry[best copy=${best?.let(::format) ?: "none"}]"
    }

    /** Nepenthe Seed: best card it would return, and whether a better card in hand should be played first. */
    fun seedAdjust(game: GameState, me: PlayerState): Pair<Double, String> {
        val best = me.discard.distinct().maxOfOrNull { value(it, game, me, false) } ?: 0.0
        val incoming = me.hand.filter { id ->
            library.cardData(id, me.deck)?.let { it.type == CardType.ACTION && it.house == me.activeHouse } == true
        }.maxOfOrNull { value(it, game, me, false) } ?: 0.0
        val adj = when {
            best < picks.seedMinValue -> -1.2
            incoming >= best + picks.seedWaitMargin && incoming >= 1.5 -> -0.8
            else -> minOf(1.0, (best - picks.seedMinValue) * picks.pickValueWeight)
        }
        return adj to ", seed[best return=${format(best)}, best in hand=${format(incoming)}]"
    }

    private fun keyCheatValue(amber: Int, need: Int, pip: Double): Double = when {
        amber + pip >= need -> 6.0
        amber >= need - context.settings.keys.keyCheatHoldWindow -> 1.0
        else -> 0.2
    }

    /** Terms are added in this order: the floating-point total depends on it. */
    private fun actionValue(card: CatalogCard, game: GameState, me: PlayerState): Double {
        val opp = game.opponent(me)
        val text = card.text.lowercaseCardText()
        var v = amberTaken(text, opp.amber)
        if (text.contains("opponent skips the") && text.contains("forge")) {
            v += if (opp.amber >= ForgeRules.keyCost(library, game, opp) - 1) 2.5 else 0.3
        }
        OWN_GAIN.groups(text)?.let { v += 0.8 * it[1].toInt() }
        v += boardValue(card, text, game, opp)
        v += creatureTriggerValue(card.id, me)
        if (text.contains("draw")) v += 0.5
        return if (v == 0.0) 0.3 else v
    }

    /** Steals, captures and losses count only what the opponent has to lose. */
    private fun amberTaken(text: String, opponentAmber: Int): Double {
        // A steal that only follows a condition ("if this damage destroys that creature, steal 1") is worth a fraction.
        val stealShare = if (CONDITIONAL_STEAL.containsMatchIn(text)) picks.pickConditionalStealShare else 1.0
        var v = 0.0
        STEAL_ALL_BUT.groups(text)?.let { v += maxOf(0, opponentAmber - it[1].toInt()) }
            ?: STEAL.groups(text)?.let { v += minOf(it[1].toInt(), opponentAmber) * stealShare }
        CAPTURE.groups(text)?.let { v += 0.8 * minOf(it[1].toInt(), opponentAmber) }
        LOSES.groups(text)?.let { v += minOf(it[1].toInt(), opponentAmber) }
        return v
    }

    private fun boardValue(card: CatalogCard, text: String, game: GameState, opp: PlayerState): Double {
        val tag = context.wipeValue.tagFor(card)
        if (tag != null) {
            return (context.wipeValue.wipeDelta(game, tag, card.id) - context.wipeValue.wipeChainCost(card.id)).coerceIn(0.0, 3.0)
        }
        if (!BOARD_EFFECT.containsMatchIn(text)) return 0.0
        return if (opp.creatures.size >= 2) 1.0 else if (opp.creatures.size == 1) 0.7 else 0.0
    }

    private fun creatureTriggerValue(id: String, me: PlayerState): Double {
        if (!context.knowledge.playTiming.has(id, PlayTiming.BEFORE_CREATURES)) return 0.0
        return minOf(1.5, 0.4 * me.hand.count { context.traits.isCreatureOf(it, me.activeHouse, me.deck) })
    }

    private companion object {
        val CONDITIONAL_STEAL = CardPattern("""if [^.]*,\s*steal""")
        val STEAL_ALL_BUT = CardPattern("""steal all but (\d+)""")
        val STEAL = CardPattern("""steal (\d+)""")
        val CAPTURE = CardPattern("""capture (\d+)""")
        val LOSES = CardPattern("""opponent loses (\d+)""")
        val OWN_GAIN = CardPattern("""play:[^.]*gain (\d+)<a>""")
        val BOARD_EFFECT = CardPattern("damage|destroy|stun|exhaust|return|archive")
    }
}
