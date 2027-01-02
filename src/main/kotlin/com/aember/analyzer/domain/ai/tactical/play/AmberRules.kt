package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.valuation.FlowersValuation
import com.aember.analyzer.domain.ai.tactical.valuation.TAKES_AMBER_TAGS
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.dsl.CaptureEach
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.engine.dsl.EachEnemyUndamagedCreature
import com.aember.analyzer.domain.engine.dsl.EachFriendlyUndamagedCreature
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.CardTag

/** Grump Buggy counts creatures from this power. */
private const val BUGGY_BIG_POWER = 5

/** How many more of them the Banner deck needs than ours before Buggy is left in hand. */
private const val BUGGY_BIG_MARGIN = 3

/** What a play does to the two amber pools and the next forge. */
internal object AmberRules {

    /** Slightly prefer cards that help forge when close. */
    fun forgeBonusOf(play: PlayContext): Double =
        ScoringFormulas.forgeBonus(play.player.amber, play.catalog.amber, play.settings.core)

    val forgeBonus = PlayRule { play -> Adjustment(forgeBonusOf(play)) }

    /** Steal / capture / "opponent loses" effects are wasted when the opponent has no amber. */
    val wastedOnEmptyPool = PlayRule { play ->
        val penalty = ScoringFormulas.opponentAmberPenalty(play.catalog, play.opponent.amber, play.settings.keys)
        Adjustment(-penalty, if (penalty > 0) "oppAmberPenalty=${format(penalty)}" else null, wastesCard = penalty > 0)
    }

    /** Amber left in our pool is exposed to the opponent's steals. */
    val bankRisk = PlayRule { play ->
        if (!play.settings.keys.bankRestraint || play.catalog.amber <= 0) return@PlayRule null
        val risk = play.context.controlCards.bankExposurePenalty(play.game, play.player, play.catalog.amber)
        Adjustment(-risk, if (risk > 0.0) "bankRisk=${format(risk)}" else null)
    }

    /** Effervescent Principle halves BOTH banks and gives us a chain: it is a swing card. */
    val halving = PlayRule { play ->
        if (play.cardId == "effervescent-principle" && play.settings.cards.halvingDenyForge > 0.0) {
            val bonus = halvingDenial(play.context, play.game, play.player, play.opponent)
            if (bonus > 0.0) return@PlayRule Adjustment(bonus, "deniesForge +${format(bonus)}")
        }
        if (!play.settings.keys.halvingGate || play.cardId != "effervescent-principle") null
        else Adjustment(-ScoringFormulas.halvingAdjust(play.opponent.amber, play.player.amber, play.settings.keys))
    }

    /** What halving both pools is worth for taking the opponent's next forge, 0 when it does not. */
    fun halvingDenial(context: AiContext, game: GameState, player: PlayerState, opponent: PlayerState): Double {
        val cards = context.settings.cards
        val theirCost = ForgeRules.keyCost(context.library, game, opponent)
        if (!ScoringFormulas.halvingStopsForge(opponent.amber, theirCost)) return 0.0
        val ownCost = ForgeRules.keyCost(context.library, game, player)
        val costsOurs = ScoringFormulas.halvingStopsForge(player.amber, ownCost)
        if (cards.halvingDenyKeepsOwnKey && costsOurs && opponent.keys < 2) return 0.0
        return cards.halvingDenyForge
    }

    /** Doorstep to Heaven cuts both banks to 5: while that favors us it goes ahead of the reaps that would spoil it. */
    val capBoth = PlayRule { play ->
        val keys = play.settings.keys
        if (!keys.doorstepEager || CardTag.REDUCES_AMBER !in play.catalog.tags) return@PlayRule null
        val swing = (play.opponent.amber - 5).coerceAtLeast(0) - (play.player.amber - 5).coerceAtLeast(0)
        if (swing <= 0) return@PlayRule null
        val bonus = keys.doorstepBonusPerPoint * minOf(swing, keys.doorstepSwingCap)
        Adjustment(bonus, "doorstep +${format(bonus)}(swing $swing)")
    }

    /** "Each undamaged creature captures 1A from its opponent" (Pandemonium) can cost us more than it takes. */
    val mutualCapture = PlayRule { play ->
        val limit = play.settings.cards.mutualCaptureLimit
        val effect = (play.context.library.scriptFor(play.cardId) as? DslCardScript)?.definition?.playEffect
        if (limit <= 0 || effect !is Sequence) return@PlayRule null
        val both = effect.effects.filterIsInstance<CaptureEach>().map { it.target }
        if (EachFriendlyUndamagedCreature !in both || EachEnemyUndamagedCreature !in both) return@PlayRule null
        val gain = minOf(play.player.creatures.count { it.damage == 0 }, play.opponent.amber)
        val loss = minOf(play.opponent.creatures.count { it.damage == 0 }, play.player.amber)
        if (loss - gain < limit) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "mutualCapture(lose $loss take $gain) -${format(penalty)}", wastesCard = true)
    }

    /** "Each time a creature is destroyed, its owner gains 1A": the deck with more creatures is paid more. */
    val soulSnatcher = PlayRule { play ->
        if (!play.settings.cards.soulSnatcherGate || play.cardId != "soul-snatcher") return@PlayRule null
        fun creatures(player: PlayerState) = player.deck.cards
            .filter { play.context.library.cardData(it.cardId, player.deck)?.type == CardType.CREATURE }
            .sumOf { it.count }
        val ours = creatures(play.player)
        val theirs = creatures(play.opponent)
        if (theirs <= ours) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "soulSnatcher(creatures $ours against $theirs) -${format(penalty)}", wastesCard = true)
    }

    /**
     * Grump Buggy taxes each side for the other's creatures of power 5+, and Banner of Battle lifts its owner's into
     * that range. Against a Banner deck with [BUGGY_BIG_MARGIN] more such creatures than ours the tax falls mostly on
     * us (owner). A deck with no other card that takes or cuts amber keeps Buggy anyway: it buys the turns it needs.
     */
    val grumpBuggy = PlayRule { play ->
        if (!play.settings.cards.grumpBuggyGate || play.cardId != "grump-buggy") return@PlayRule null
        if (play.opponent.deck.cards.none { it.cardId == "banner-of-battle" }) return@PlayRule null
        fun count(player: PlayerState, wanted: (CatalogCard) -> Boolean) = player.deck.cards
            .filter { card -> !card.isNonDeck && play.context.library.cardData(card.cardId, player.deck)?.let(wanted) == true }
            .sumOf { it.count }
        fun big(card: CatalogCard) = card.type == CardType.CREATURE && (card.power ?: 0) >= BUGGY_BIG_POWER
        val ours = count(play.player, ::big)
        val theirs = count(play.opponent, ::big)
        if (theirs - ours < BUGGY_BIG_MARGIN) return@PlayRule null
        if (count(play.player) { card -> card.tags.any(*TAKES_AMBER_TAGS) } == 0) return@PlayRule null
        val penalty = play.settings.cards.ownRemovalPenalty
        Adjustment(-penalty, "grumpBuggy(big creatures $ours against $theirs) -${format(penalty)}", wastesCard = true)
    }

    /** Jammer Pack: +2 key cost. Worth most when the opponent could forge now and not after it. */
    val jammer = PlayRule { play ->
        if (!play.settings.keys.jammerTiming || play.cardId != "jammer-pack") return@PlayRule null
        val keyCost = ForgeRules.keyCost(play.context.library, play.game, play.opponent)
        Adjustment(ScoringFormulas.jammerAdjust(play.opponent.amber, keyCost, play.settings.keys))
    }

    /** Magda the Rat style: a steal that is handed back when the card leaves play. */
    val leaveSteal = PlayRule { play ->
        if (!play.settings.cards.leaveStealGate) return@PlayRule null
        val tax = play.context.traits.leaveStealTax(play.cardId)
        val cost = ScoringFormulas.leaveStealPenalty(tax, play.opponent.amber, play.player.amber, play.settings.cards)
        val lead = play.opponent.amber - play.player.amber
        Adjustment(-cost, if (cost > 0) "leaveStealTax(opponent lead $lead < $tax) -${format(cost)}" else null)
    }

    /** Psychic Network / Yxili Marauder count ready creatures: ahead of the reaps when that pays. */
    val readyCount = PlayRule { play ->
        val timing = play.context.knowledge.playTiming
        if (!play.settings.cards.useCountTiming || !timing.has(play.cardId, PlayTiming.BEFORE_USE)) return@PlayRule null
        val ready = play.player.creatures.count { !it.exhausted && it.house == play.catalog.house }
        val adjust = ScoringFormulas.readyCountAdjust(ready, play.opponent.amber, play.catalog.type, play.settings.cards)
        Adjustment(adjust, if (adjust != 0.0) "readyCount ${format(adjust)}" else null)
    }

    /**
     * Dimension Door turns the reaps still to come into steals, so it is worth playing only once the opponent's
     * bank covers every creature left to reap (before that, reap normally first: a reap past their bank pays
     * nothing). It then jumps ahead of reaping; with nothing to gain it is left as discard fodder.
     */
    val reapSteal = PlayRule { play ->
        val effect = play.playEffect
        if (!play.settings.combat.reapStealTiming || effect == null || !play.context.traits.opensReapSteal(effect)) {
            return@PlayRule null
        }
        val player = play.player
        val reapers = player.creatures.count { !it.exhausted && !it.stun && it.house == player.activeHouse }
        val opponent = play.game.opponent(player)
        val worthIt = !player.reapAmberStolenFromOpponent && reapers > 0 &&
            opponent.amber >= reapers && !opponent.amberCannotBeStolen
        val adjust = ScoringFormulas.reapStealAdjust(worthIt, reapers, play.settings.combat)
        Adjustment(adjust, "reapSteal ${format(adjust)}")
    }

    /**
     * Soldiers to Flowers pays one amber per Untamed creature purged from our discard pile, less the opponent's own
     * payout: it is worth more the longer it waits.
     */
    val flowersByGain = PlayRule { play ->
        val weight = play.settings.keys.flowersGainWeight
        if (play.cardId != "soldiers-to-flowers" || weight <= 0.0) return@PlayRule null
        val gain = FlowersValuation.gain(play.context.library, play.player, play.opponent)
        Adjustment(weight * (gain - 1), "flowersGain=$gain")
    }
}
