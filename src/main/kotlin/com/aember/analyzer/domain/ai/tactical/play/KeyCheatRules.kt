package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.model.House

/** Cards that forge outside the forge phase, and what is arranged around them. */
internal object KeyCheatRules {

    /** A key cheat that forges right now is worth far more than a generic action. */
    val forgesNow = PlayRule { play ->
        val need = play.cheatNeed
        val alreadyForged = play.cardId == "nightforge" && play.player.forgedKeyThisTurn
        val forges = (need != null && play.player.amber >= need && !alreadyForged) ||
            play.context.keyCheats.forgesBySacrifice(play.cardId, play.player)
        val bonus = if (forges) play.settings.keys.keyCheatPlayBonus else 0.0
        Adjustment(bonus, if (bonus > 0) "keyCheatBonus=${format(bonus)}" else null)
    }

    /** Chota Hazri without the amber to forge is a key cheat, not a body: hold it like Key Charge. */
    val holdChota = PlayRule { play ->
        val need = play.cheatNeed
        val holds = play.settings.keys.chotaHoldAsKeyCheat && play.cardId == "chota-hazri" &&
            need != null && play.player.amber < need
        if (!holds) null
        else Adjustment(-10.0, "chotaHeldAsKeyCheat(amber ${play.player.amber} < need $need)")
    }

    /** Hand-size draws (Battle Fleet) go before a Key Abduction that cannot forge yet. */
    val drawBeforeCheat = PlayRule { play ->
        val player = play.player
        val waiting = player.hand.any { id ->
            CardKey.id(id) == "key-abduction" &&
                play.context.keyCheats.keyCheatNeed(id, play.game, player)?.let { player.amber < it } == true
        }
        val applies = play.settings.keys.drawBeforeCheat && waiting &&
            play.context.knowledge.playTiming.has(play.cardId, PlayTiming.BEFORE_KEY_CHEAT)
        if (!applies) null else Adjustment(play.settings.keys.drawBeforeCheatBonus)
    }

    /** The Abduction waits for the draws that are still in hand. */
    val abductionWaitsForDraw = PlayRule { play ->
        val need = play.cheatNeed
        val player = play.player
        val waits = play.settings.keys.drawBeforeCheat && play.cardId == "key-abduction" &&
            need != null && player.amber < need && player.hand.any {
                CardKey.id(it) != play.cardId && play.context.knowledge.playTiming.has(it, PlayTiming.BEFORE_KEY_CHEAT) &&
                    play.context.library.cardData(it, player.deck)?.house == player.activeHouse
            }
        if (!waits) null else Adjustment(-play.settings.keys.drawBeforeCheatBonus)
    }

    /**
     * Key Abduction bounces every Mars creature (ours included). Without a forge it is only worth its amber
     * icon, so it is played only while the bounce does not cost us more than it costs them.
     */
    val abductionWithoutForge = PlayRule { play ->
        val need = play.cheatNeed
        if (play.cardId != "key-abduction" || need == null || play.player.amber >= need) null
        else {
            val own = play.player.creatures.count { it.house == House.MARS }
            val enemy = play.opponent.creatures.count { it.house == House.MARS }
            Adjustment(-(0.5 * (own - enemy)).coerceIn(0.0, play.base + 0.3))
        }
    }

    /**
     * Cards that cost our own amber to play (Truebaru: "you must lose 3A"): the amber is valued like reversed
     * pips, and spoiling a forge that was affordable costs extra. Key cheats pay it back with their forge.
     */
    val ownAmberCost = PlayRule { play ->
        val keys = play.settings.keys
        if (!keys.selfAmberCost || play.cheatNeed != null) return@PlayRule null
        val cost = play.context.traits.selfAmberCost(play.cardId)
        if (cost <= 0) return@PlayRule null
        val keyCost = ForgeRules.keyCost(play.context.library, play.game, play.player)
        val spoilsForge = play.player.amber >= keyCost && play.player.amber - cost < keyCost
        val penalty = cost * keys.selfAmberCostPerAmber + (if (spoilsForge) keys.selfAmberCostForgePenalty else 0.0)
        Adjustment(-penalty, if (penalty > 0) "selfAmberCost=${format(penalty)}" else null)
    }

    /**
     * A Key Imp stops every player forging one particular key. While only we are at that key it locks
     * ourselves, so it waits until the opponent is there too, or we are past it. Gold Key Imp is left out: the
     * same rule did not help its decks.
     */
    val keyImpSelfLock = PlayRule { play ->
        val locked = KEY_IMPS[play.cardId]
        if (!play.settings.keys.keyImpSelfLock || locked == null ||
            play.player.keys != locked || play.opponent.keys == locked) null
        else Adjustment(-10.0, "keyImpLocksOnlyUs")
    }

    private val KEY_IMPS = mapOf("bronze-key-imp" to 0, "silver-key-imp" to 1)
}
