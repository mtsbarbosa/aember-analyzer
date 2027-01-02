package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.tactical.valuation.ControlCardValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CreatureValuation
import com.aember.analyzer.domain.ai.tactical.valuation.EpicQuestPlan
import com.aember.analyzer.domain.ai.tactical.valuation.KeyCheatValuation
import com.aember.analyzer.domain.ai.tactical.valuation.StunValuation
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.CardTags
import com.aember.analyzer.domain.model.House
import java.text.DecimalFormatSymbols
import java.util.Locale

/** What every part of the tactical AI reads: cards, settings and tags. None of it changes during a match. */
class AiContext(
    val library: CardLibrary,
    val settings: AISettings,
    val knowledge: AiKnowledge = AiKnowledge.bundled
) {
    val creatureValue = CreatureValuation(library, settings)
    val epicQuest = EpicQuestPlan(library, settings)
    val wipeValue = WipeValuation(library, settings, knowledge, creatureValue, epicQuest = epicQuest)
    val stunValue = StunValuation(settings)
    val keyCheats = KeyCheatValuation(library, settings, knowledge)
    val abduction = com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo(keyCheats, settings)
    val controlCards = ControlCardValuation(library, settings)
    val traits = CardTraits(library, settings)
    val purge = com.aember.analyzer.domain.ai.tactical.valuation.PurgeValuation(library, settings, traits)

    /** The tags of a card as this AI reads them (with the `tags` setting applied). */
    fun tags(cardId: String): CardTags = library.cardData(cardId)?.tags ?: CardTags.NONE
}

private val decimalSeparator = DecimalFormatSymbols.getInstance(Locale.getDefault(Locale.Category.FORMAT)).decimalSeparator

/**
 * The same text as `String.format("%.2f", value)`, without parsing a format string: scoring writes a rationale for
 * every candidate action, which made this a tenth of a match. Java still rounds anything close to a tie.
 *
 * The text is memoized per raw bits: the same values repeat constantly across a match's rationale lines
 * (0.00, the same bonus twice, ...) and the near-tie fallback goes through `String.format`, which profiled
 * at ~4% of the server's compute samples (batch 151's profile). The cache is per thread because several
 * matches run at once and each thread formats its own numbers; it dies with the thread. Same bits in,
 * same text out — the game results cannot move, and `ai-trace` must stay at 0 differing matches.
 */
private val formatCache = ThreadLocal.withInitial { HashMap<Long, String>(256) }
private const val FORMAT_CACHE_MAX = 1024

internal fun format(value: Double): String {
    val bits = value.toRawBits()
    val cache = formatCache.get()
    val cached = cache[bits]
    if (cached != null) return cached
    val text = formatUncached(value)
    if (cache.size < FORMAT_CACHE_MAX) cache[bits] = text
    return text
}

private fun formatUncached(value: Double): String {
    val scaled = kotlin.math.abs(value) * 100.0
    val whole = kotlin.math.floor(scaled)
    if (!(scaled < 1e12) || kotlin.math.abs(scaled - whole - 0.5) < 1e-3) return String.format("%.2f", value)
    val cents = if (scaled - whole < 0.5) whole.toLong() else whole.toLong() + 1
    val text = StringBuilder(12)
    if (value.toRawBits() < 0) text.append('-')
    val rest = (cents % 100).toInt()
    text.append(cents / 100).append(decimalSeparator).append('0' + rest / 10).append('0' + rest % 10)
    return text.toString()
}

/** Cards in hand that belong to [house] for this deck (mavericks included). */
internal fun PlayerState.handCountOfHouse(house: House): Int = hand.count { effectiveHouseOf(it) == house }

internal fun PlayerState.effectiveHouseOf(cardId: String): House? = deck.houseOf(cardId)

internal fun removalPenalty(catalog: CatalogCard, game: GameState): Double =
    ScoringFormulas.removalTargetPenalty(catalog, game.players.sumOf { it.creatures.size }, game.opponent().creatures.size)
