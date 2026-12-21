package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.CardDefinition
import com.aember.analyzer.domain.engine.model.InPlayCard

/*
 * Shared helpers for the hand-written Worlds Collide cards (see docs/fidelity/wc-mechanics.md). Ward, enrage and
 * exalt are tokens in keyteki; here ward and enraged are flags on the creature and exalt is captured amber from
 * nowhere.
 */

/** Wards [target] (keyteki `WardAction`: a warded creature stays warded, tokens do not stack). */
internal fun Ctx.ward(target: InPlayCard) {
    if (target.ward) return
    target.ward = true
    log("${target.cardId} is warded")
}

/** Enrages [target]: it must fight if it can until it does. */
internal fun Ctx.enrage(target: InPlayCard) {
    if (target.enraged) return
    target.enraged = true
    log("${target.cardId} is enraged")
}

/** Our creature most worth protecting that has no ward yet. */
internal fun Ctx.wardCandidate(pool: List<InPlayCard> = mine): InPlayCard? =
    pool.filter { !it.ward }.maxByOrNull { it.worth + it.damage }

/** An enemy creature that is likely to die when forced to fight; an own one only when the effect is mandatory. */
internal fun Ctx.enrageCandidate(mandatory: Boolean = true): InPlayCard? =
    theirs.filter { !it.enraged && !it.stun }.minByOrNull { it.power - it.damage }
        ?: theirs.filter { !it.enraged }.minByOrNull { it.power - it.damage }
        ?: if (mandatory) mine.filter { !it.enraged }.maxByOrNull { it.power - it.damage } else null

/** "Heal N damage from a creature": the damaged creature of ours that needs it most. */
internal fun Ctx.healTarget(): InPlayCard? = mine.filter { it.damage > 0 }.maxByOrNull { it.damage }

/** Heals [amount] damage from [target]. */
internal fun Ctx.heal(target: InPlayCard, amount: Int) {
    if (target.damage <= 0) return
    val healed = minOf(amount, target.damage)
    target.damage -= healed
    log("${target.cardId} is healed for $healed")
}

internal fun CardDefinition.wcFull(notes: String = "All effect sentences implemented") = full(notes)

/** Every hand-written Worlds Collide card, registered after the AoA set by `buildCoreCardLibrary`. */
internal val wcCards: List<Pair<String, CardDefinition>> = wcWardEnrageCards + wcSaurianCards + wcStarAllianceCards + wcBlasterCards + wcBrobnarCards + wcDisCards + wcLogosCards + wcShadowsCards + wcUntamedCards + wcMoreCards + wcAnomalyCards + wcAbilityCards

/** Exalt: puts 1 amber on [target] from nowhere (keyteki `ExaltAction`); it is the same token as captured amber. */
internal fun Ctx.exalt(target: InPlayCard, times: Int = 1) {
    if (times <= 0) return
    target.capturedAmber += times
    log("${target.cardId} is exalted${if (times > 1) " $times times" else ""} (${target.capturedAmber} amber on it)")
}

/**
 * Readies one of [candidates] and uses it ("ready and use a friendly creature"): the one whose best use is worth the
 * most, an exhausted one first.
 */
internal fun Ctx.readyAndUse(candidates: List<InPlayCard>, fightOnly: Boolean = false): Boolean {
    val bridge = g.playBridge ?: r.playBridge ?: return false
    val scored = candidates.mapNotNull { creature ->
        val wasExhausted = creature.exhausted
        creature.exhausted = false
        val value = bridge.effectUseValue(g, p, creature.instanceId, fightOnly)
        creature.exhausted = wasExhausted
        value?.let { creature to (it + if (wasExhausted) 0.5 else 0.0) }
    }
    val chosen = pick("ready-use", scored.map { it.first }) { scored.maxByOrNull { it.second }?.first } ?: return false
    chosen.exhausted = false
    log("${chosen.cardId} is readied")
    return bridge.useByEffect(g, p, chosen.instanceId, fightOnly)
}

/** True when [c] sits in the middle of its controller's battleline (keyteki `isInCenter`). */
internal fun Ctx.inCenter(): Boolean {
    val line = g.player(c.controllerIndex).creatures
    return line.size % 2 == 1 && line.indexOf(c) == line.size / 2
}

/** Houses among [cards] (keyteki `getHousesInPlay`). */
internal fun Ctx.housesAmong(cards: List<InPlayCard>) = cards.map { it.house }.toSet()

/** Uses one ready creature of [candidates] without readying it ("use a friendly creature"). */
internal fun Ctx.useReady(candidates: List<InPlayCard>): Boolean {
    val bridge = g.playBridge ?: r.playBridge ?: return false
    val usable = candidates.filter { !it.exhausted }
        .mapNotNull { creature -> bridge.effectUseValue(g, p, creature.instanceId, false)?.let { creature to it } }
    val chosen = pick("use-creature", usable.map { it.first }) { usable.maxByOrNull { it.second }?.first } ?: return false
    return bridge.useByEffect(g, p, chosen.instanceId, false)
}

/**
 * Moves [t] anywhere in its controller's battleline (keyteki `moveOnBattleline`): beside a chosen creature, on its left
 * or right. Unset choices, [defaultPos] is the index among the other creatures where [t] is inserted.
 */
internal fun Ctx.moveInLine(t: InPlayCard, defaultPos: Int) {
    val line = g.player(t.controllerIndex).creatures
    val rest = line.filter { it !== t }
    if (rest.isEmpty()) return
    val defaultAnchor = rest.getOrNull(defaultPos) ?: rest.last()
    val defaultLeft = defaultPos < rest.size
    val anchor = pick("move-next-to", rest) { defaultAnchor } ?: defaultAnchor
    val left = confirm("move-left", if (anchor === defaultAnchor) defaultLeft else true)
    line.remove(t)
    val at = line.indexOf(anchor)
    line.add(if (left) at else at + 1, t)
    log("${t.cardId} is moved on ${g.player(t.controllerIndex).name}'s battleline")
}

/**
 * "Look at the top N cards and put them back in any order": the cards we would play soonest go on top. keyteki
 * prompts "first card to return (last one is top)" until one is left, so a scripted choice lists the positions in
 * that order (the first pick goes deepest) and the card left over ends up on top.
 */
internal fun Ctx.arrangeTop(n: Int) {
    val top = p.library.take(n)
    if (top.size < 2) return
    val ordered = run {
        val byValue = top.sortedByDescending { playValue(it) }
        val clicks = choose(top) { byValue.reversed().map { top.indexOf(it) } }
            .filter { it in top.indices }.distinct().toMutableList()
        top.indices.filter { it !in clicks }.forEach { clicks += it }
        clicks.reversed().map { top[it] }
    }
    repeat(top.size) { p.library.removeAt(0) }
    p.library.addAll(0, ordered)
    log("${p.name} looks at the top ${top.size} cards of their deck and puts them back in order")
}

/** Archives [count] cards of the hand: the match's scripted choice (positions in the hand), else the least wanted ones. */
internal fun Ctx.archiveChosen(count: Int) {
    val hand = p.hand.toList()
    val picked = choose(hand) { handByLeastWanted().take(count).map { id -> hand.indexOf(id) } }
        .filter { it in hand.indices }.distinct().take(count).map { hand[it] }
    picked.forEach { archiveFromHand(it) }
}
