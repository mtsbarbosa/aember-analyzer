package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.handCountOfHouse
import com.aember.analyzer.domain.ai.tactical.use.FightScorer
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Cards whose worth depends on what else we hold or have on the board, and on the order of play. */
internal class SynergyRules(
    private val fights: FightScorer,
    private val cardValue: CardPlayValuation,
    private val shuffle: ShuffleValuation
) {

    /** Cards that get stronger with more cards of the same house in hand. */
    val chain = PlayRule { play ->
        val sameHouse = play.player.handCountOfHouse(play.catalog.house)
        val bonus = ScoringFormulas.chainSynergyBonus(play.catalog, sameHouse)
        Adjustment(bonus, if (bonus > 0) "chainBonus=${format(bonus)}" else null)
    }

    /** Full Moon / Hunting Witch pay per creature played afterward: play them first. */
    val beforeCreatures = PlayRule { play ->
        val cards = play.settings.cards
        val timed = play.context.knowledge.playTiming.has(play.cardId, PlayTiming.BEFORE_CREATURES)
        if (!cards.creatureTriggerSequencing || !timed) return@PlayRule null
        val others = play.player.hand.count {
            CardKey.id(it) != play.cardId && play.context.traits.isCreatureOf(it, play.player.activeHouse, play.player.deck)
        }
        val bonus = minOf(cards.creatureTriggerBonusCap, others * cards.creatureTriggerBonus)
        Adjustment(bonus, if (bonus > 0) "sequencingBonus=${format(bonus)}" else null)
    }

    val shuffleAway = PlayRule { play ->
        val applies = play.settings.picks.shuffleSmart && play.catalog.type == CardType.ACTION &&
            play.context.traits.isShuffleCard(play.cardId)
        if (!applies) return@PlayRule null
        val (adjust, note) = shuffleValue(play)
        Adjustment(adjust, "$note adj=${format(adjust)}")
    }

    val mimicry = PlayRule { play ->
        if (!play.settings.picks.mimicryHold || play.cardId != "mimicry") return@PlayRule null
        val (adjust, note) = mimicryValue(play)
        Adjustment(adjust, "$note adj=${format(adjust)}")
    }

    /**
     * A card that lets creatures fight is worth the ready creatures it newly enables; one that pays for fights,
     * the ready creatures that can already fight. Either way only fights worth taking count, and with none the
     * card is left as discard fodder.
     */
    val fightTiming = PlayRule { play ->
        val timed = play.context.knowledge.playTiming.has(play.cardId, PlayTiming.BEFORE_FIGHT)
        if (!play.settings.combat.fightTiming || !timed) return@PlayRule null
        val adjust = fightTimingValue(play)
        Adjustment(adjust, if (adjust != 0.0) "fightTiming ${format(adjust)}" else null)
    }

    /**
     * Grommid forbids our own creature plays: every other creature in hand becomes dead weight (the AI used to
     * discard whole hands of Mars creatures after playing it).
     */
    val selfBan = PlayRule { play ->
        if (play.cardId != "grommid") return@PlayRule null
        val cards = play.settings.cards
        val player = play.player
        val stuck = play.context.traits.otherCreaturesIn(player.hand, play.cardId)
        // Squawker readies it this turn for an early fight, so the ban is expected to be short.
        val readied = cards.grommidExit && player.hand.holdsCard("squawker") && player.activeHouse == House.MARS
        val exit = if (readied) cards.grommidSquawkerShare else 1.0
        val ban = (0.2 * stuck * exit).coerceAtMost(play.base + 0.2)
        Adjustment(-(ban + banTiming(play)))
    }

    /**
     * Lost in the Woods, timing and value (owner): the mandatory friendly picks make it a card to play after cheap
     * creatures (they become the fodder), or first when the board is empty.
     */
    private fun shuffleValue(play: PlayContext): Pair<Double, String> {
        fun lowest(keeps: List<Double>) = keeps.sorted().take(2).sum()
        val picks = play.settings.picks
        val player = play.player
        val board = player.creatures.map(shuffle::keepOwn)
        val inHand = player.hand.filter { play.context.traits.isCreatureOf(it, player.activeHouse, player.deck) }
            .map(shuffle::keepOwnInHand)
        val now = lowest(board)
        val after = lowest(board + inHand)
        val gain = play.opponent.creatures.map(shuffle::enemyScore).sortedDescending().take(2).sum()
        val raw = picks.shuffleWeight * (gain - now + (after - now))
        val adjust = raw.coerceIn(-picks.shuffleCap, picks.shuffleCap)
        return adjust to "shuffle[gain=${format(gain)} lossNow=${format(now)} lossAfterPlays=${format(after)}]"
    }

    /** Mimicry waits while the opponent's discard has nothing worth copying; a great copy is played first. */
    private fun mimicryValue(play: PlayContext): Pair<Double, String> {
        val picks = play.settings.picks
        val best = play.game.opponent(play.player).discard
            .filter { play.context.library.cardData(it)?.type == CardType.ACTION }
            .maxOfOrNull { cardValue.value(it, play.game, play.player, true) }
        val adjust = when {
            best == null -> -1.5
            best < picks.mimicryMinValue -> -(picks.mimicryMinValue - best) * 1.5 - 0.3
            else -> minOf(1.0, (best - picks.mimicryMinValue) * picks.pickValueWeight)
        }
        return adjust to "mimicry[best copy=${best?.let(::format) ?: "none"}]"
    }

    private fun fightTimingValue(play: PlayContext): Double {
        val player = play.player
        val allowance = play.context.traits.fightAllowance(play.cardId)
        val opens = allowance.opens
        val fighters = player.creatures.filter { creature ->
            val canAlready = creature.house == player.activeHouse || player.allMayFightThisTurn ||
                creature.house == player.mayFightHouseThisTurn
            !creature.exhausted && !creature.stun && canAlready != opens &&
                fights.hasWorthwhileFight(play.game, creature, if (opens) 0 else 1)
        }
        val count = if (!allowance.oneHouse) fighters.size else
            fighters.groupingBy { it.house }.eachCount().values.maxOrNull() ?: 0
        return when {
            count > 0 -> play.settings.combat.fightTimingBonus + 0.5 * (count - 1)
            play.catalog.type == CardType.ACTION -> -play.settings.combat.fightTimingWastePenalty
            else -> 0.0
        }
    }

    /**
     * Owner's Grommid rule: it is played last (our creatures first, because it blocks them), and discarded when
     * the board is behind, or when it cannot be readied (no Squawker) and there is no strong Mars board on the
     * table or in hand to carry it.
     */
    private fun banTiming(play: PlayContext): Double {
        val cards = play.settings.cards
        if (!cards.grommidTiming) return 0.0
        val player = play.player
        val house = player.activeHouse
        val sameHouseInHand = player.hand.count { CardKey.id(it) != play.cardId && play.context.traits.isCreatureOf(it, house, player.deck) }
        val marsStrength = player.creatures.count { it.house == House.MARS && it.cardId != play.cardId } + sameHouseInHand
        val behind = play.game.opponent().creatures.sumOf { play.context.creatureValue.creatureWorth(it) } -
            player.creatures.sumOf { play.context.creatureValue.creatureWorth(it) } > cards.grommidBehindMargin
        val canReady = player.hand.holdsCard("squawker") && house == House.MARS
        val weak = behind || (!canReady && marsStrength < cards.grommidMinMars)
        return sameHouseInHand * cards.grommidPlayLastPenalty + if (weak) cards.grommidDiscardPenalty else 0.0
    }
}
