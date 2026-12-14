package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.engine.CardPattern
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
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/** Which creatures a card lets fight that could not before: none, one house's, or every one. */
data class FightAllowance(val anyHouse: Boolean, val oneHouse: Boolean) {
    val opens get() = anyHouse || oneHouse
}

/** What a card is, read from its text, keywords and script. Nothing here looks at the game. */
class CardTraits(private val library: CardLibrary, private val settings: AISettings = AISettings()) {

    fun playEffect(cardId: String): Effect? = (library.scriptFor(cardId) as? DslCardScript)?.definition?.playEffect

    fun actionEffect(cardId: String, abilityId: String): Effect? =
        (library.scriptFor(cardId) as? DslCardScript)?.definition?.actionAbilities?.find { it.first == abilityId }?.second

    fun hasKeyword(cardId: String, keyword: String): Boolean =
        library.cardData(cardId)?.keywords?.any { it.startsWith(keyword) } == true

    fun isCreatureOf(cardId: String, house: House?, owner: Deck): Boolean =
        library.cardData(cardId, owner)?.let { it.type == CardType.CREATURE && it.house == house } == true

    fun hasPlayEffect(cardId: String): Boolean {
        val card = library.cardData(cardId) ?: return false
        return card.text.contains("Play:") && (PLAY_EFFECT.containsMatchIn(card.text) ||
            (settings.cards.playDamageSeen && PLAY_DAMAGE.containsMatchIn(card.text)))
    }

    /** Amber the opponent steals back when this creature leaves play, for cards that also steal when played; else null. */
    fun leaveStealTax(cardId: String): Int? {
        val text = library.cardData(cardId)?.text ?: return null
        if (!PLAY_STEAL.containsMatchIn(text)) return null
        return LEAVE_STEAL.groups(text)?.get(1)?.toInt()
    }

    fun isHighValueCreature(catalog: CatalogCard): Boolean {
        if ((catalog.power ?: 0) >= 4) return true
        val text = catalog.text.lowercaseCardText()
        val recurringAmber = (text.contains("reap:") || text.contains("fight:")) &&
            (text.contains("amber") || (settings.combat.highValueAmberSymbol && text.contains("<a>"))) &&
            (text.contains("gain") || text.contains("steal") || text.contains("capture"))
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
        hand.count { it != selfId && library.cardData(it)?.type == CardType.CREATURE }

    private fun steps(effect: Effect): List<Effect> = (effect as? Sequence)?.effects ?: listOf(effect)

    companion object {
        private val PLAY_EFFECT = CardPattern("capture|steal|gain|draw|destroy|damage|stun|ready|return", RegexOption.IGNORE_CASE)
        /** Damage is written "Deal 4<D>", never with the word. */
        private val PLAY_DAMAGE = CardPattern("""\bdeal \d+""", RegexOption.IGNORE_CASE)
        private val LEAVE_STEAL = CardPattern("leaves play: your opponent steals (\\d+)", RegexOption.IGNORE_CASE)
        private val PLAY_STEAL = CardPattern("play: steal (\\d+)", RegexOption.IGNORE_CASE)

        /**
         * Steal / capture / "opponent loses" written with the <A> symbol (Core text never says "amber").
         * "Steal all but N" is excluded: it is credited by its actual steal size. [text] is lower case.
         */
        fun symbolAmberDenial(text: String): Boolean =
            text.contains("<a>") && !text.contains("steal all but") &&
                (text.contains("steal") || text.contains("capture") || text.contains("opponent loses"))
    }
}
