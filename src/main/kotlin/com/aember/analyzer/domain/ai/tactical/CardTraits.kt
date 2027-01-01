package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.AllCreaturesMayFightThisTurn
import com.aember.analyzer.domain.engine.dsl.ChosenHouseMayFightThisTurn
import com.aember.analyzer.domain.engine.dsl.DslCardScript
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.LoseAmber
import com.aember.analyzer.domain.engine.dsl.PurgeFriendlyHouseCreaturesAndSteal
import com.aember.analyzer.domain.engine.dsl.ReapStealsInstead
import com.aember.analyzer.domain.engine.dsl.ReturnChosenHouseCreaturesFromDiscard
import com.aember.analyzer.domain.engine.dsl.SelfPlayer
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.dsl.ShuffleCreaturesIntoDeck
import com.aember.analyzer.domain.model.CardTags
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/** Which creatures a card lets fight that could not before: none, one house's, or every one. */
data class FightAllowance(val anyHouse: Boolean, val oneHouse: Boolean) {
    val opens get() = anyHouse || oneHouse
}

/** What a card is, read from its tags, keywords and script. Nothing here looks at the game. */
class CardTraits(private val library: CardLibrary, private val settings: AISettings = AISettings()) {

    fun playEffect(cardId: String): Effect? = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect

    fun actionEffect(cardId: String, abilityId: String): Effect? =
        (library.scriptFor(cardId) as? DslCardScript)?.definition?.actionAbilities?.find { it.first == abilityId }?.second

    /** Omni abilities are stored apart from Action abilities, so [actionEffect] does not see them. */
    fun omniEffect(cardId: String): Effect? =
        (library.scriptFor(cardId) as? DslCardScript)?.definition?.omniEffect

    fun hasKeyword(cardId: String, keyword: String): Boolean =
        library.cardData(cardId)?.keywords?.any { it.startsWith(keyword) } == true

    fun isCreatureOf(cardId: String, house: House?, owner: Deck): Boolean =
        library.cardData(cardId, owner)?.let { it.type == CardType.CREATURE && it.house == house } == true

    fun hasPlayEffect(cardId: String): Boolean {
        val card = library.cardData(cardId) ?: return false
        val plays = CardTag.PLAY in card.tags || (settings.cards.playCombinedSeen && CardTag.PLAY_COMBINED in card.tags)
        return plays && (card.tags.any(
            CardTag.CAPTURES, CardTag.STEALS, CardTag.GAIN, CardTag.DRAW, CardTag.DESTROY, CardTag.DAMAGE_WORD,
            CardTag.STUN, CardTag.READY, CardTag.RETURN
        ) || (settings.cards.playDamageSeen && CardTag.DEALS_DAMAGE in card.tags))
    }

    /** Amber the opponent steals back when this creature leaves play, for cards that also steal when played; else null. */
    fun leaveStealTax(cardId: String): Int? {
        val tags = library.cardData(cardId)?.tags ?: return null
        if (CardTag.PLAY_STEAL !in tags) return null
        return tags.amount(CardTag.LEAVE_PLAY_OPPONENT_STEALS)
    }

    fun isHighValueCreature(catalog: CatalogCard): Boolean {
        if ((catalog.power ?: 0) >= 4) return true
        val tags = catalog.tags
        val recurringAmber = tags.any(CardTag.REAP, CardTag.FIGHT) &&
            (CardTag.AMBER_WORD in tags || (settings.combat.highValueAmberSymbol && CardTag.AMBER_SYMBOL in tags)) &&
            tags.any(CardTag.GAIN, CardTag.STEALS, CardTag.CAPTURES)
        if (recurringAmber) return true
        val keywords = catalog.keywords.map { it.lowercase() }
        return keywords.contains("skirmish") || keywords.contains("assault") || keywords.contains("hazardous")
    }

    fun isProtector(cardId: String, catalog: CatalogCard?): Boolean =
        library.scriptFor(cardId).protectsNeighbors() ||
            catalog?.keywords?.any { it.equals("taunt", ignoreCase = true) } == true

    fun isShuffleCard(cardId: String): Boolean = playEffect(cardId) is ShuffleCreaturesIntoDeck

    fun isAriseCard(cardId: String): Boolean = playEffect(cardId) is ReturnChosenHouseCreaturesFromDiscard

    /** Amber the card's own play effect makes us lose unconditionally (top-level LoseAmber on ourselves). */
    fun selfAmberCost(cardId: String): Int {
        val effect = playEffect(cardId) ?: return 0
        return steps(effect).filterIsInstance<LoseAmber>().filter { it.player == SelfPlayer }.sumOf { it.amount }
    }

    fun purgeOwnEffect(effect: Effect): PurgeFriendlyHouseCreaturesAndSteal? = when (effect) {
        is PurgeFriendlyHouseCreaturesAndSteal -> effect
        is Sequence -> effect.effects.firstNotNullOfOrNull(::purgeOwnEffect)
        else -> null
    }

    fun opensReapSteal(effect: Effect): Boolean =
        effect == ReapStealsInstead || (effect is Sequence && effect.effects.any(::opensReapSteal))

    fun fightAllowance(cardId: String): FightAllowance {
        val effects = playEffect(cardId)?.let(::steps).orEmpty()
        return FightAllowance(AllCreaturesMayFightThisTurn in effects, effects.any { it is ChosenHouseMayFightThisTurn })
    }

    /** Creatures of [hand] other than [selfId]: the ones a "cannot play creatures" ban would strand. */
    fun otherCreaturesIn(hand: List<String>, selfId: String): Int =
        hand.count { CardKey.id(it) != CardKey.id(selfId) && library.cardData(it)?.type == CardType.CREATURE }

    private fun steps(effect: Effect): List<Effect> = (effect as? Sequence)?.effects ?: listOf(effect)

    companion object {
        /**
         * Steal / capture / "opponent loses" written with the <A> symbol (Core text never says "amber").
         * "Steal all but N" is excluded: it is credited by its actual steal size.
         */
        fun symbolAmberDenial(tags: CardTags): Boolean =
            CardTag.AMBER_SYMBOL in tags && CardTag.STEAL_ALL_BUT !in tags &&
                tags.any(CardTag.STEALS, CardTag.CAPTURES, CardTag.DRAINS_OPPONENT)
    }
}
