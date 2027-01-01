package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.Gigantic

/*
 * Mass Mutation: the gigantic creatures and the card that fetches them. A composed creature in play is its bottom
 * half; the top half runs the same definition so that every catalog card has one.
 */

private fun Ctx.deusillusPlay() {
    val taken = opp.amber
    if (taken > 0) capture(c, taken)
    pick("deusillus", theirs) { damageTarget(5) { it.controllerIndex != c.controllerIndex } }?.let { damage(it, 5) }
}

private fun Ctx.deusillusStrike() {
    if (c.capturedAmber > 0) {
        c.capturedAmber--
        log("1 amber moves from ${c.cardId} to the common supply")
    }
    theirs.forEach { damage(it, 2) }
}

private fun Ctx.gravitronStrike() {
    if (p.archives.isEmpty()) return
    val cards = p.archives.toList()
    val chosen = cards[chooseIndex(cards) { cards.indices.minBy { playValue(cards[it]) } }]
    p.archives.remove(chosen)
    if (p.abductedCardIds.remove(chosen)) opp.discard.add(chosen) else p.discard.add(chosen)
    log("${p.name} discards $chosen from their archives")
    val target = pick("ultra-gravitron", all) {
        theirs.maxByOrNull { it.worth } ?: mine.filter { it !== c }.cheapestFirst().firstOrNull() ?: c
    } ?: return
    val icons = r.library?.bonusIcons(target.copiedKey ?: target.key).orEmpty()
    remove(target, LeaveDestination.PURGED, "is purged")
    r.resolveBonusIcons(g, p, icons, c)
}

private fun Ctx.niffleSearch() {
    fun isNiffle(key: String) = data(key)?.let { it.type == CardType.CREATURE && "niffle" in it.traits.map(String::lowercase) } == true &&
        !Gigantic.isTop(CardKey.id(key))
    val found = (p.library + p.discard).filter(::isNiffle)
    if (found.isEmpty()) return
    // any number of them: by default all
    val chosen = choose(found) { found.indices.toList() }.mapNotNull { found.getOrNull(it) }
    chosen.forEach { key ->
        if (p.library.remove(key) || p.discard.remove(key)) p.hand.add(key)
    }
    p.library.shuffle(g.rng)
    log("${p.name} returns ${chosen.size} Niffle creature(s) to hand")
}

private fun Ctx.niffleStrike() {
    val niffles = mine.filter { it.has("niffle") }
    val worthIt = opp.amber > 0 || theirs.isNotEmpty() || opp.artifacts.isNotEmpty()
    val sacrifice = pick("niffle-kong", niffles) {
        niffles.filter { it !== c }.cheapestFirst().firstOrNull().takeIf { worthIt }
    } ?: return
    if (!g.markDestroyed(sacrifice)) return
    log("${p.name} destroys ${sacrifice.cardId}")
    val standing = all.filter { it !== sacrifice }
    pick("niffle-damage", standing) { damageTarget(3) { it !== sacrifice } }?.let { damage(it, 3) }
    val artifacts = opp.artifacts.toList()
    pick("niffle-artifact", artifacts) { artifacts.firstOrNull() }?.let { r.destroyArtifact(g, it) }
    steal(1)
}

private fun Ctx.fetchHalf() {
    val found = (p.library + p.discard).filter { Gigantic.isHalf(CardKey.id(it)) }
    if (found.isNotEmpty()) {
        val chosen = found[chooseIndex(found) {
            // by default the half that completes a pair
            found.indices.maxBy { i ->
                val id = CardKey.id(found[i])
                if (p.hand.any { CardKey.id(it) == Gigantic.otherHalf(id) }) 1 else 0
            }
        }]
        if (p.library.remove(chosen) || p.discard.remove(chosen)) p.hand.add(chosen)
        log("${p.name} returns ${CardKey.id(chosen)} to hand")
    }
    p.library.shuffle(g.rng)
}

private fun bothHalves(bottom: String, block: CardDefinition.() -> Unit) = listOf(card(bottom, block), card("${bottom}2", block))

internal val mmGiganticCards: List<Pair<String, CardDefinition>> =
    bothHalves("deusillus") {
        play(custom("Capture all of the opponent's A. Deal 5D to an enemy creature") { deusillusPlay() })
        reap(custom("Move 1A to the supply. Deal 2D to each enemy creature") { deusillusStrike() })
        fight(custom("Move 1A to the supply. Deal 2D to each enemy creature") { deusillusStrike() })
        full()
    } + bothHalves("ultra-gravitron") {
        play(custom("Archive the top 5 cards of your deck") { repeat(5) { p.library.removeFirstOrNull()?.let { p.archives.add(it) } } })
        reap(custom("Discard an archived card to purge a creature and resolve its bonus icons") { gravitronStrike() })
        fight(custom("Discard an archived card to purge a creature and resolve its bonus icons") { gravitronStrike() })
        full()
    } + bothHalves("niffle-kong") {
        play(custom("Return any number of Niffle creatures from deck and discard to hand") { niffleSearch() })
        reap(custom("May destroy a friendly Niffle: 3D, steal 1A, destroy an enemy artifact") { niffleStrike() })
        fight(custom("May destroy a friendly Niffle: 3D, steal 1A, destroy an enemy artifact") { niffleStrike() })
        full()
    } + card("it-s-coming") {
        play(custom("Search for half of a gigantic creature") { fetchHalf() })
        full()
    }
