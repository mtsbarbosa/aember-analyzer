package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.CardDefinition
import com.aember.analyzer.domain.engine.model.InPlayCard

/*
 * Shared helpers for the handwritten Mass Mutation cards (see docs/fidelity/mm-mechanics.md). The mutant families
 * repeat across the houses: Xeno (look at the top 3), Dino (may exalt), Techno (discard, then draw).
 */

/** Card ids that are half of a gigantic creature: they cannot enter play alone. */
internal val GIGANTIC_HALVES = setOf(
    "deusillus", "deusillus2", "niffle-kong", "niffle-kong2", "ultra-gravitron", "ultra-gravitron2"
)

/** The position picked from [options] (card ids): the match's scripted choice, else [default]. */
internal fun Ctx.chooseIndex(options: List<String>, default: () -> Int): Int =
    choose(options) { listOf(default()) }.firstOrNull()?.takeIf { it in options.indices } ?: default()

/** "Look at the top 3 cards of your deck. Put 1 into your hand and 1 on the bottom of your deck." */
internal fun Ctx.lookTopThree() {
    val top = p.library.take(3)
    if (top.isEmpty()) return
    val kept = chooseIndex(top) { top.indices.maxBy { playValue(top[it]) } }
    p.hand.add(p.library.removeAt(kept))
    val rest = p.library.take(top.size - 1)
    if (rest.isNotEmpty()) {
        val bottom = chooseIndex(rest) { rest.indices.minBy { playValue(rest[it]) } }
        p.library.add(p.library.removeAt(bottom))
    }
    log("${p.name} looks at the top ${top.size} cards of their deck and takes one")
}

/** "Discard a card from your hand. If you do, draw a card." */
internal fun Ctx.discardThenDraw() {
    if (p.hand.isEmpty()) return
    val hand = p.hand.toList()
    val chosen = chooseIndex(hand) { hand.indexOf(handByLeastWanted().first()) }
    discardFromHand(hand[chosen])
    draw(1)
}

/** "You may exalt <this creature>. If you do, ..."; with no scripted answer, only when [worthIt]. */
internal fun Ctx.mayExalt(worthIt: Boolean, then: Ctx.() -> Unit) {
    if (c.gone || !confirm("exalt", worthIt)) return
    exalt(c)
    then()
}

/** "You may fight with" one of [candidates] (ready creatures); by default only a fight that is worth something. */
internal fun Ctx.mayFightWith(candidates: List<InPlayCard>): Boolean {
    val bridge = g.playBridge ?: r.playBridge ?: return false
    val scored = candidates.filter { !it.exhausted }
        .mapNotNull { creature -> bridge.effectUseValue(g, p, creature.instanceId, true)?.let { creature to it } }
    val chosen = pick("fight-with", scored.map { it.first }) {
        scored.filter { it.second > 0.0 }.maxByOrNull { it.second }?.first
    } ?: return false
    return bridge.useByEffect(g, p, chosen.instanceId, true)
}

/** Every handwritten Mass Mutation card, registered after the Worlds Collide set by `buildCoreCardLibrary`. */
internal val mmCards: List<Pair<String, CardDefinition>> =
    mmSanctumCards + mmDisCards + mmLogosCards + mmShadowsCards +
        mmSaurianCards + mmUntamedCards + mmStarAllianceCards
