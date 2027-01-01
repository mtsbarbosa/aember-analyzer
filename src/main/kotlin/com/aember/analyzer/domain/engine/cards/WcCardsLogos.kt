package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.takeCard
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostBelongsToHouse
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.TypedNonHousePlay
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Worlds Collide Logos cards, batch B6. */

private fun sharesHouse(a: InPlayCard, b: InPlayCard) = a.house == b.house

private fun neighborsOf(line: List<InPlayCard>, card: InPlayCard): List<InPlayCard> {
    val i = line.indexOf(card)
    if (i < 0) return emptyList()
    return listOfNotNull(line.getOrNull(i - 1), line.getOrNull(i + 1))
}

private fun lineOf(g: GameState, card: InPlayCard) = g.player(card.controllerIndex).creatures

private fun centered(g: GameState, card: InPlayCard): Boolean {
    val line = lineOf(g, card)
    return line.size % 2 == 1 && line.indexOf(card) == line.size / 2
}

/** "Instead of destroying X, fully heal it, exhaust it and move it to a flank" (needs another creature in play). */
private fun CardDefinition.rebuilds(bonusCounters: Boolean) {
    hooks {
        selfWouldBeDestroyed = { r, g, player, card ->
            if (player.creatures.size > 1) {
                val ready = !card.exhausted
                // A destroy effect only marks the creature: what counts is the damage it really had.
                val damaged = (if (card.damage == Int.MAX_VALUE) card.damageWhenMarked else card.damage) > 0
                card.damage = 0
                card.exhausted = true
                player.creatures.remove(card)
                if (Ctx(r, g, player, card).confirm("flank-right", true))
                    player.creatures.add(card) else player.creatures.add(0, card)
                g.log("${card.cardId} is healed, exhausted and moved to a flank instead of being destroyed")
                if (bonusCounters && ready && damaged) {
                    card.basePower += 2
                    card.power += 2
                    g.log("${card.cardId} gets two +1 power counters")
                }
                true
            } else false
        }
    }
}

private val groupthinkVictims: (GameState, InPlayCard) -> Boolean = { g, card ->
    neighborsOf(lineOf(g, card), card).any { sharesHouse(card, it) }
}

internal val wcLogosCards: List<Pair<String, CardDefinition>> = listOf(
    card("edai-edie-4x4") {
        play(custom("Archive a card") {
            // keyteki: the player picks the card to archive from their hand.
            val hand = p.hand.toList()
            if (hand.isEmpty()) return@custom
            val wanted = handByLeastWanted().first()
            val picked =
                choose(hand) { listOf(hand.indexOf(wanted)) }
                    .firstOrNull()
                    ?.takeIf { it in hand.indices }
            archiveFromHand(picked?.let { hand[it] } ?: wanted)
        })
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) {
                g, self -> g.player(self.controllerIndex).archives.size }
        }
        full()
    },
    card("tautau-vapors") {
        play(custom("Draw 2 cards. Archive a card") {
            draw(2)
            handByLeastWanted().firstOrNull()?.let { archiveFromHand(it) }
        })
        full()
    },
    card("information-exchange") {
        play(custom(
            "Steal 1A. If your opponent stole A from you on their previous turn, steal 2A instead") {
            steal(if (opp.stoleAmberThisTurn) 2 else 1)
        })
        full()
    },
    card("babbling-bibliophile") {
        reap(custom("Draw 2 cards") { draw(2) }); full() },
    card("wormhole-technician") {
        reap(custom(
            "Reveal the top card of your deck. If it is a Logos card, play it. Otherwise, archive it") {
            val id = p.library.firstOrNull() ?: return@custom
            p.library.removeAt(0)
            if (house(id) == House.LOGOS) {
                log("${p.name} reveals $id, a Logos card, and plays it")
                // An Alpha card cannot be played by an effect, so it stays on the deck (keyteki).
                val alpha =
                    data(id)
                        ?.keywords
                        ?.any { it.startsWith("alpha", true) } == true
                if (alpha || !playNow(id)) {
                    log("$id cannot be played and stays on top of the deck")
                    p.library.add(0, id)
                }
            } else {
                log("${p.name} reveals $id and archives it")
                p.archives.add(id)
            }
        })
        full()
    },
    card("quant") {
        reap(custom("You may play one non-Logos action card this turn") {
            p.typedNonHousePlays += TypedNonHousePlay(House.LOGOS, setOf(CardType.ACTION))
            log("${p.name} may play one non-Logos action card this turn")
        })
        full()
    },
    card("titan-guardian") {
        destroyed(custom("If Titan Guardian is not on a flank, draw 2 cards") {
            if (!isFlank(c))
                draw(2) })
        full()
    },
    card("code-monkey") {
        play(custom("Archive each neighboring creature. If those creatures share a house, gain 2A") {
            val near = neighbors(c)
            val shared = near.size == 2 && sharesHouse(near[0], near[1])
            near.forEach {
                remove(it, LeaveDestination.ARCHIVES, "is archived") }
            if (shared) gain(2)
        })
        full()
    },
    card("daughter") { drawRefillBonus(1); full() },
    card("sanitation-engineer") {
        reap(custom("Discard a card from your hand") {
            handByLeastWanted()
                .firstOrNull()
                ?.let { discardFromHand(it) } })
        full()
    },
    card("thorium-plasmate") {
        play(removal(
            "Move an enemy creature anywhere in its battleline. " +
                    "Deal 2D to it for each neighbor that shares its house", anyCreatureSides) {
            // Best slot for a victim: the position among the others that costs it most, and its score.
            fun slot(t: InPlayCard): Pair<Int, Int> {
                val rest = opp.creatures.filter { it !== t }
                var best = opp.creatures.indexOf(t).coerceAtMost(rest.size) to 0
                for (pos in 0..rest.size) {
                    val n = listOfNotNull(
                        rest.getOrNull(pos - 1),
                        rest.getOrNull(pos)).count { sharesHouse(t, it) }
                    val score =
                        if (kills(t, 2 * n)) 100 + t.worth
                        else 2 * n * 10 + t.worth.coerceAtMost(9)
                    if (n > 0 && (best.second == 0 || score > best.second)) best = pos to score
                }
                return best
            }
            val t = pick("thorium-plasmate", theirs) {
                theirs
                    .filter { slot(it).second > 0 }
                    .maxByOrNull { slot(it).second }
                    ?: theirs.maxByOrNull { it.worth }
            } ?: return@removal
            moveInLine(t, slot(t).first)
            // keyteki: terminal conditions (Weasand on a flank) resolve between the move and the damage.
            g.playBridge?.checkState(g)
            val n = neighborsOf(opp.creatures, t).count { sharesHouse(t, it) }
            if (n > 0) damage(t, 2 * n)
        })
        full()
    },
    card("cndle-unit") {
        on("After an enemy creature reaps, draw a card", {
            _, p, _, e -> e is CreatureReaped && e.playerIndex != p.index }) { draw(1) }
        action("Capture 1A", custom("Capture 1A") { capture(c, 1) })
        full()
    },
    card("data-forge") {
        play(custom(
            "You may forge a key at +10A current cost, reduced by 1A for each card in your hand") {
            val cost = ForgeRules.keyCost(r.library!!, g, p) + 10 - p.hand.size
            if (p.amber >= cost && confirm("data-forge", true))
                r.resolveInternal(g, p, c,
                    ForgeKey(extraCost = 10, discountPerCardInHand = true))
        })
        full()
    },
    card("groupthink-tank") {
        action("Deal 4D to each creature that shares a house with at least 1 of its neighbors",
            custom("Deal 4D to each creature that shares a house with a neighbor") {
            val victims = (p.creatures + opp.creatures).filter { groupthinkVictims(g, it) }
            victims.forEach { damage(it, 4) }
        })
        full()
    },
    card("reassembling-automaton") { rebuilds(false); full() },
    card("self-bolstering-automata") { rebuilds(true); full() },
    card("dr-milli") {
        play(custom(
            "For each creature your opponent controls in excess of you, " +
                    "not counting Dr. Milli, archive a card") {
            val n = minOf(p.hand.size, opp.creatures.size - (p.creatures.size - 1))
            if (n <= 0) return@custom
            // keyteki: exactly n cards of the player's choice.
            val hand = p.hand.toList()
            val wanted = handByLeastWanted().take(n)
            val picked = choose(hand) { wanted.map { hand.indexOf(it) } }
                            .distinct()
                            .filter { it in hand.indices }
            val cards = if (picked.size == n) picked.map { hand[it] } else wanted
            cards.forEach { archiveFromHand(it) }
        })
        full()
    },
    card("hyde") {
        reap(custom("Draw a card. If you control Velum, draw 2 cards instead") {
            draw(if (mine.any { it.cardId == "velum" }) 2 else 1)
        })
        destroyed(custom("Archive Velum from your discard pile. If you do, archive Hyde") {
            p.discard.takeCard("velum")?.let {
                p.archives.add(it)
                log("velum is archived from ${p.name}'s discard pile")
                remove(c, LeaveDestination.ARCHIVES, "is archived")
            }
        })
        full()
    },
    card("velum") {
        reap(custom("Archive a card. If you control Hyde, archive 2 cards instead") {
            archiveChosen(if (mine.any { it.cardId == "hyde" }) 2 else 1)
        })
        destroyed(custom("Archive Hyde from your discard pile. If you do, archive Velum") {
            p.discard.takeCard("hyde")?.let {
                p.archives.add(it)
                log("hyde is archived from ${p.name}'s discard pile")
                remove(c, LeaveDestination.ARCHIVES, "is archived")
            }
        })
        full()
    },
    card("mini-groupthink-tank") {
        playFightReap(removal(
            "Deal 8D to a creature that shares a house with 2 of its neighbors", anyCreatureSides) {
            val pool =
                (theirs + mine)
                    .filter { t -> neighborsOf(lineOf(g, t), t)
                        .count { sharesHouse(t, it) } >= 2 }
            val pick = pick("mini-groupthink-tank", pool) {
                pool
                    .filter { it.controllerIndex != p.index }
                    .maxByOrNull { it.worth } ?: pool.minByOrNull { it.worth }
            }
            pick?.let { damage(it, 8) }
        })
        full()
    },
    card("universal-keylock") {
        persistent {
            modifyKeyCost(3, PayerScope.ANY)
        }
        on("After a player forges a key, destroy Universal Keylock", {
            _, _, _, e -> e is KeyForged }) { r.destroyArtifact(g, c) }
        full()
    },
    card("universal-recycle-bin") {
        action("Archive a purged card you own", custom("Archive a purged card you own") {
            val cards = p.purged.toList()
            if (cards.isEmpty()) return@custom
            val best = cards.indices.maxBy { playValue(cards[it]) }
            val id = cards[choose(cards) { listOf(best) }
                        .firstOrNull()
                        ?.takeIf { it in cards.indices } ?: best]
            p.purged.remove(id)
            p.archives.add(id)
            log("${p.name} archives $id from their purged cards")
        })
        full()
    },
    card("academy-training") {
        hooks { staticBehaviors = listOf(HostBelongsToHouse(House.LOGOS)) }
        grantsReap = true
        on("This creature gains Reap: Draw a card", {
            _, _, card, e -> e is CreatureReaped && card.hostId == e.instanceId }) { draw(1) }
        full()
    },
    card("discombobulator") {
        restrictions { noSteal() }
        full()
    },
    card("zenzizenzizenzic") {
        hooks { refillBonusIf = { g, card -> if (centered(g, card)) 2 else 0 } }
        full()
    }
)
