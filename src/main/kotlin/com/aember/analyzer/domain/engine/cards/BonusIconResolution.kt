package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.EffectResolver
import com.aember.analyzer.domain.engine.dsl.applyDamage
import com.aember.analyzer.domain.engine.events.BonusIconResolved
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.BonusIcon

/**
 * Resolves the bonus icons of a copy for [player] (keyteki `ResolveBonusIconsAction`): one icon after the other, each
 * first open to replacement (Amphora Captura, Scrivener Favian), and each [repeats] more times (Fission Bloom, Wild
 * Bounty). Creatures destroyed by a damage icon leave play before the next icon. [source] is the card they are on.
 */
fun EffectResolver.resolveBonusIcons(
    game: GameState,
    player: PlayerState,
    icons: List<BonusIcon>,
    source: InPlayCard,
    repeats: Int = 0
) {
    if (icons.isEmpty()) return
    val library = library ?: return
    // Master of the Grey.
    if (game.opponent(player).cardsInPlay().any { library.scriptOf(it).blocksOpponentBonusIcons() }) {
        game.log("${player.name} cannot resolve bonus icons")
        return
    }
    val replacers = player.cardsInPlay().filter { card ->
        BonusIcon.entries.any { library.scriptOf(card).replacesBonusIcon(it) != null }
    }
    // The ordinary case, amber only: one gain, as before bonus icons existed.
    if (repeats == 0 && replacers.isEmpty() && icons.all { it == BonusIcon.AMBER }) {
        game.gainAmber(player, icons.size, "${player.name} gains ${icons.size} amber from bonus icons")
        return
    }
    val ctx = Ctx(this, game, player, source)
    for (icon in icons) {
        repeat(repeats + 1) { ctx.resolveIcon(ctx.replaced(icon, replacers)) }
    }
}

/** What [icon] is resolved as: the player may replace it, each source once in a chain. */
private fun Ctx.replaced(icon: BonusIcon, replacers: List<InPlayCard>): BonusIcon {
    val library = r.library ?: return icon
    var current = icon
    val used = mutableSetOf<String>()
    // Stealing is an action, not an icon: nothing replaces it.
    while (current != BonusIcon.STEAL) {
        val options = replacers.filter { it.instanceId !in used }.mapNotNull { card ->
            library.scriptOf(card).replacesBonusIcon(current)?.takeIf { it != current }?.let { card to it }
        }
        if (options.isEmpty()) break
        val names = listOf(current.word) + options.map { it.second.word }
        val picked = g.cardChooser?.invoke("bonus-icon", names)?.firstOrNull()
            ?: g.bonusIconChooser?.invoke(p, current, options.map { it.second })
                ?.let { wanted -> options.indexOfFirst { it.second == wanted } + 1 }
            ?: defaultReplacement(current, options)
        val (card, replacement) = options.getOrNull(picked - 1) ?: break
        used += card.instanceId
        log("${p.name} uses ${card.cardId} to resolve a ${current.word} bonus icon as ${replacement.word}")
        current = replacement
    }
    return current
}

/** The position (0 = keep) taken with no scripted answer: only replacements that are plainly better. */
private fun Ctx.defaultReplacement(current: BonusIcon, options: List<Pair<InPlayCard, BonusIcon>>): Int {
    val wanted = when {
        // Stealing takes the same amber from them and gives it to us.
        current == BonusIcon.CAPTURE && opp.amber > 0 -> BonusIcon.STEAL
        // With no enemy to damage, our own creature would have to take it.
        current == BonusIcon.DAMAGE && theirs.isEmpty() && mine.isNotEmpty() && opp.amber > 0 -> BonusIcon.CAPTURE
        else -> return 0
    }
    return options.indexOfFirst { it.second == wanted } + 1
}

private fun Ctx.resolveIcon(icon: BonusIcon) {
    var damaged: InPlayCard? = null
    when (icon) {
        BonusIcon.AMBER -> g.gainAmber(p, 1, "${p.name} gains 1 amber from bonus icons")
        BonusIcon.STEAL -> steal(1)
        BonusIcon.DRAW -> {
            log("${p.name} draws a card from a bonus icon")
            draw(1)
        }
        BonusIcon.CAPTURE -> {
            if (opp.amber <= 0) return
            val target = pick("bonus-capture", mine) { mine.maxByOrNull { it.power - it.damage + it.armor } } ?: return
            capture(target, 1, opp)
        }
        BonusIcon.DAMAGE -> {
            val options = all
            if (options.isEmpty()) return
            val target = g.creaturePicker?.invoke("bonus-icon", "bonus-damage", options)
                ?: g.damageTargetChooser?.invoke(p, options, 1, false)
                ?: damageTarget(1) ?: return
            val before = g.players.flatMap { it.creatures }.associate { it.instanceId to it.damage }
            g.log("${p.name} deals 1 damage to ${target.cardId} with a bonus icon")
            // dealt by the icon, not by a creature (keyteki: the framework)
            val source = g.damageSource
            g.damageSource = null
            r.applyDamage(g, target, 1)
            g.damageSource = source
            // the creature that took it, which redirection may have changed; armor or a ward can stop it
            damaged = g.players.flatMap { it.creatures }.firstOrNull { it.damage > (before[it.instanceId] ?: 0) }
        }
    }
    val library = r.library ?: return
    EventBus.emit(library, g, BonusIconResolved(p.index, icon, damaged?.instanceId))
    if (icon == BonusIcon.DAMAGE) (g.playBridge ?: r.playBridge)?.checkState(g)
}
