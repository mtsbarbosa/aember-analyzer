package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

private fun Ctx.archiveTopCard() {
    r.ensureLibraryNotEmpty(g, p)
    val top = p.library.removeFirstOrNull() ?: return
    p.archives.add(top)
    log("${p.name} archives the top card of their deck")
}

internal val aoaLogosCards: List<Pair<String, CardDefinition>> = listOf(
    card("binate-rupture") {
        play(custom("Each player gains A equal to the A in their pool") {
            val theirAmber = opp.amber
            val myAmber = p.amber
            gain(theirAmber, opp)
            gain(myAmber)
        })
        full()
    },
    card("cutthroat-research") {
        play(Conditional(OpponentAmberAtLeast(8), StealAmber(2)))
        full()
    },
    card("entropic-swirl") {
        play(custom("For each trait of a creature, deal it 2D and gain 1A") {
            val chosen = theirs.maxByOrNull { (if (kills(it, 2 * it.traits.size)) it.worth else 0) + 2 * it.traits.size }
                ?: mine.maxByOrNull { (if (kills(it, 2 * it.traits.size)) -it.worth else 0) + 2 * it.traits.size }
                ?: return@custom
            gain(chosen.traits.size)
            damage(chosen, 2 * chosen.traits.size)
        })
        full()
    },
    card("eureka") {
        play(custom("Gain 2A and archive 2 random cards from hand") {
            gain(2)
            repeat(2) {
                if (p.hand.isNotEmpty()) archiveFromHand(p.hand[g.rng.nextInt(p.hand.size)])
            }
        })
        full()
    },
    card("master-the-theory") {
        play(custom("With no friendly creatures, archive a card per enemy creature") {
            if (mine.isEmpty()) handByLeastWanted().take(theirs.size).forEach { archiveFromHand(it) }
        })
        full()
    },
    card("poke") {
        play(custom("Deal 1D to an enemy creature; if destroyed, draw a card") {
            val chosen = target(mandatory = false) { kills(it, 1) } ?: target(mandatory = false) ?: return@custom
            if (damageDestroys(chosen, 1)) draw(1)
        })
        full()
    },
    card("standardized-testing") {
        play(wipe("Destroy the lowest and highest power creatures") { g, _ ->
            val all = g.players.flatMap { it.creatures }
            val low = all.minOfOrNull { it.power }
            val high = all.maxOfOrNull { it.power }
            all.filter { it.power == low || it.power == high }
        })
        full()
    },
    card("fetchdrones") {
        action("Discard 2 from deck; capture 2A per Logos card", custom("Capture 2A per Logos card discarded from the deck") {
            var logos = 0
            repeat(2) {
                val top = p.library.removeFirstOrNull() ?: return@repeat
                p.discard.add(top)
                log("${p.name} discards $top from their deck")
                if (house(top) == House.LOGOS) logos++
            }
            repeat(logos) {
                mine.maxByOrNull { it.power }?.let { capture(it, 2) }
            }
        })
        full()
    },
    card("memory-chip") {
        on("After choosing Logos, archive a card", { _, p, _, e -> e is HouseChosen && e.playerIndex == p.index && e.house == House.LOGOS }) {
            handByLeastWanted().firstOrNull()?.let { archiveFromHand(it) }
        }
        full()
    },
    card("quantum-fingertrap") {
        action("Swap two creatures in a battleline", custom("Swap two creatures, preferably pushing an enemy taunt creature to a flank") {
            val creatures = all
            val picked = choose(creatures.map { it.cardId }) {
                val line = opp.creatures
                val taunt = line.indices.filter { it in 1 until line.lastIndex && (line[it].keywords["taunt"] ?: 0) > 0 }
                    .maxByOrNull { line[it].worth }
                // Swapping is mandatory: with no taunt creature to move, two neighbors are swapped.
                val pair = when {
                    taunt != null -> listOf(line[taunt], line.first())
                    line.size >= 2 -> line.take(2)
                    else -> p.creatures.take(2)
                }
                pair.map { creatures.indexOf(it) }
            }.mapNotNull { creatures.getOrNull(it) }
            val (first, second) = picked.takeIf { it.size == 2 && it[0].controllerIndex == it[1].controllerIndex } ?: return@custom
            val line = g.player(first.controllerIndex).creatures
            java.util.Collections.swap(line, line.indexOf(first), line.indexOf(second))
            log("${p.name} swaps ${first.cardId} and ${second.cardId}")
        })
        full()
    },
    card("redacted") {
        on("After choosing Logos, gain a token amber; at 4 forge a key at no cost",
            { _, p, _, e -> e is HouseChosen && e.playerIndex == p.index && e.house == House.LOGOS }) {
            c.capturedAmber += 1
            log("1 amber is placed on redacted (${c.capturedAmber})")
            if (c.capturedAmber >= 4) {
                c.capturedAmber = 0
                remove(c, LeaveDestination.DISCARD, "is sacrificed")
                r.resolveInternal(g, p, c, ForgeKey(free = true))
            }
        }
        full()
    },
    card("scientifical-hack") {
        omni(custom("Sacrifice: friendly artifacts are usable this turn") {
            remove(c, LeaveDestination.DISCARD, "is sacrificed")
            p.artifactsUsableThisTurn = true
        })
        full()
    },
    card("seismo-entangler") {
        action("Creatures of a house cannot reap next turn", custom("Ban reaping for the opponent's main house") {
            val house = opp.creatures.groupingBy { it.house }.eachCount().maxByOrNull { it.value }?.key ?: return@custom
            opp.cannotReapHouseNextTurn = house
            log("$house creatures cannot reap during ${opp.name}'s next turn")
        })
        full()
    },
    card("shard-of-knowledge") {
        action("Draw a card per friendly Shard", custom("Draw per Shard") { draw(shardCount()) })
        full()
    },
    card("archimedes") {
        hooks {
            neighborDestroyed = { r, g, p, _, neighbor ->
                if (!neighbor.relocated) {
                    neighbor.relocated = true
                    g.player(neighbor.ownerIndex).archives.add(neighbor.cardId)
                    g.log("${neighbor.cardId} is archived (archimedes)")
                }
            }
        }
        full()
    },
    card("director-of-zyx") {
        on("At the start of your turn, archive the top card of your deck",
            { _, p, _, e -> e is TurnStarted && e.playerIndex == p.index }) { archiveTopCard() }
        full()
    },
    card("eyegor") {
        play(custom("Take 1 of the top 3 cards, discard the others") {
            r.ensureLibraryNotEmpty(g, p)
            val top = (1..3).mapNotNull { p.library.removeFirstOrNull() }
            val best = g.topCardChooser?.invoke(p, top)?.takeIf { it in top }
                ?: top.maxByOrNull { (if (house(it) == p.activeHouse) 100 else 0) + playValue(it) } ?: return@custom
            p.hand.add(best)
            (top - best).forEach { p.discard.add(it) }
            top.toMutableList().also { it.remove(best) }.let { rest -> log("${p.name} takes a card and discards ${rest.size}") }
        })
        full()
    },
    card("fila-the-researcher") {
        on("After a creature is played next to Fila, draw a card", { g, p, card, e ->
            e is CreatureEnteredPlay && e.played && e.playerIndex == p.index && e.instanceId != card.instanceId && p.creatures.let { line ->
                val at = line.indexOfFirst { it.instanceId == card.instanceId }
                at >= 0 && listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).any { it.instanceId == e.instanceId }
            }
        }) { draw(1) }
        full()
    },
    card("helper-bot") {
        play(MayPlayNonHouseThisTurn(House.LOGOS))
        full()
    },
    card("hexpion") {
        destroyed(custom("Archive Hexpion and the top card of your deck") {
            if (!c.relocated) {
                c.relocated = true
                g.player(c.ownerIndex).archives.add(c.cardId)
                log("${c.cardId} is archived")
            }
            archiveTopCard()
        })
        full()
    },
    card("jargogle") {
        play(custom("Put a card from hand under Jargogle") {
            val chosen = handByLeastWanted().firstOrNull() ?: return@custom
            p.hand.remove(chosen)
            c.beneathCardIds.add(chosen)
            log("${p.name} puts a card under Jargogle")
        })
        destroyed(custom("Play the card under Jargogle on your turn, otherwise archive it") {
            val under = c.beneathCardIds.toList()
            if (under.isEmpty()) return@custom
            // Only one card is played or archived; any others are discarded as Jargogle leaves play.
            val mine = g.activePlayerIndex == p.index
            val cardId = if (mine) under.maxBy { playValue(it) } else under[g.rng.nextInt(under.size)]
            c.beneathCardIds.remove(cardId)
            if (mine && playNow(cardId)) return@custom
            p.archives.add(cardId)
            log("${p.name} archives the card under Jargogle")
        })
        on("Cards under Jargogle are discarded when it leaves play",
            { _, _, card, e -> e is CardLeftPlay && e.instanceId == card.instanceId && card.beneathCardIds.isNotEmpty() }) {
            p.discard.addAll(c.beneathCardIds)
            c.beneathCardIds.clear()
        }
        full()
    },
    card("pip-pip") {
        on("After an enemy creature reaps, stun it", { _, p, _, e -> e is CreatureReaped && e.playerIndex != p.index }) {
            find((g.currentEvent as CreatureReaped).instanceId)?.let {
                it.stun = true
                log("${it.cardId} is stunned")
            }
        }
        full()
    },
    card("professor-sutterkin") {
        reap(custom("Draw a card per friendly Logos creature") { draw(mine.count { it.house == House.LOGOS }) })
        full()
    },
    card("project-zyx") {
        fightReap(custom("Play one of your archived cards") {
            // An Alpha card cannot be played this way, so it stays in the archives.
            val chosen = p.archives.filter { it !in p.abductedCardIds && data(it)?.keywords?.none { k -> k.startsWith("alpha", true) } == true }
                .maxByOrNull { playValue(it) } ?: return@custom
            p.archives.remove(chosen)
            if (!playNow(chosen)) p.archives.add(chosen)
        })
        full()
    },
    card("the-curator") {
        hooks {
            grantsEntersReady = { self, controller, type -> type == CardType.ARTIFACT && self.controllerIndex == controller.index }
        }
        full()
    },
    card("titan-librarian") {
        on("At the end of your turn, if not on a flank, archive a card",
            { _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            if (!isFlank(c)) handByLeastWanted().firstOrNull()?.let { archiveFromHand(it) }
        }
        full()
    },
    card("zyx-researcher") {
        play(custom("Archive the top card of your deck or discard pile") {
            val top = p.discard.lastOrNull()
            if (top != null && playValue(top) >= 6) {
                p.discard.removeAt(p.discard.lastIndex)
                p.archives.add(top)
                log("${p.name} archives $top from the discard pile")
            } else {
                archiveTopCard()
            }
        })
        full()
    },
    card("backup-copy") {
        hooks {
            hostDestroyed = { _, g, _, _, host ->
                if (!host.relocated) {
                    host.relocated = true
                    g.player(host.ownerIndex).library.add(0, host.cardId)
                    g.log("${host.cardId} goes on top of the deck (backup copy)")
                }
            }
        }
        full()
    }
)
