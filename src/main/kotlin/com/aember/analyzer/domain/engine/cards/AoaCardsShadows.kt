package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.dsl.cheapestFirst
import com.aember.analyzer.domain.engine.effects.NeighborsOfSelfScope
import com.aember.analyzer.domain.engine.events.CreatureUsed
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

private fun Ctx.discardTop(who: com.aember.analyzer.domain.engine.model.PlayerState, amount: Int): Int {
    var shadows = 0
    repeat(amount) {
        val top = who.library.removeFirstOrNull() ?: return@repeat
        who.discard.add(top)
        log("${who.name} discards $top from their deck")
        if (house(top, who) == House.SHADOWS) shadows++
    }
    return shadows
}

internal val aoaShadowsCards: List<Pair<String, CardDefinition>> = listOf(
    card("dusk-chronicles") {
        play(custom("Draw when behind in A, archive when ahead") {
            if (p.amber < opp.amber) {
                draw(1)
            } else if (p.amber > opp.amber) {
                handByLeastWanted().firstOrNull()?.let { archiveFromHand(it) }
            }
        })
        full()
    },
    card("furtive-investors") {
        play(custom("When behind in A, gain 1A per opponent key") { if (p.amber < opp.amber) gain(opp.keys) })
        full()
    },
    card("heist-night") {
        play(custom("Steal 1A per friendly Thief creature") { steal(mine.count { it.has("thief") }) })
        full()
    },
    card("lethal-distraction") {
        play(custom("A creature takes 2 extra damage whenever it is damaged this turn") {
            val chosen = target() ?: return@custom
            chosen.bonusDamageThisTurn += 2
            log("${chosen.cardId} will take 2 extra damage this turn")
        })
        full()
    },
    card("life-for-a-life") {
        play(removal("Sacrifice a creature to deal 6D", ::lifeForALifeSides, ::lifeForALifeVictims) {
            val victim = mine.cheapestFirst().firstOrNull() ?: return@removal
            destroy(victim)
            damageTarget(6)?.let { damage(it, 6) }
        })
        full()
    },
    card("nightforge") {
        play(custom("Forge a key at +4A if you have not forged this turn") {
            if (!p.forgedKeyThisTurn) r.resolveInternal(g, p, c, ForgeKey(extraCost = 4))
        })
        full()
    },
    card("perplexing-sophistry") {
        play(custom("When ahead in A, draw and discard a random opponent card") {
            if (p.amber <= opp.amber) return@custom
            draw(1)
            if (opp.hand.isNotEmpty()) discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp)
        })
        full()
    },
    card("rigged-lottery") {
        play(custom("Each player discards 5 cards; 1A per Shadows card to its owner") {
            val ours = discardTop(p, 5)
            val others = discardTop(opp, 5)
            gain(ours)
            gain(others, opp)
        })
        full()
    },
    card("sack-of-coins") {
        play(custom("Deal 1D per A in your pool, divided") { divide(p.amber) })
        full()
    },
    card("sucker-punch") {
        play(custom("Deal 2D to an enemy creature; archive this if it dies") {
            val chosen = target(mandatory = false) { kills(it, 2) } ?: target(mandatory = false) ?: return@custom
            if (damageDestroys(chosen, 2)) {
                c.relocated = true
                p.archives.add(c.cardId)
                log("${c.cardId} is archived")
            }
        })
        full()
    },
    card("swindle") {
        play(StealAmber(3))
        full()
    },
    card("throwing-stars") {
        play(custom("Deal 1D to up to 3 creatures; 1A per creature destroyed") {
            val chosen = theirs.sortedWith(compareByDescending<com.aember.analyzer.domain.engine.model.InPlayCard> { kills(it, 1) }.thenByDescending { it.worth }).take(3)
            gain(chosen.count { damageDestroys(it, 1) })
        })
        full()
    },
    card("whistling-darts") {
        play(custom("Deal 1D to each enemy creature") { theirs.forEach { damage(it, 1) } })
        full()
    },
    card("guard-disguise") {
        action("Sacrifice: steal 3A if the opponent has 3A or fewer", custom("Guard Disguise") {
            if (opp.amber <= 3) steal(3)
            remove(c, LeaveDestination.DISCARD, "is sacrificed")
        })
        full()
    },
    card("hideaway-hole") {
        omni(custom("Sacrifice: your creatures are elusive until your next turn") {
            remove(c, LeaveDestination.DISCARD, "is sacrificed")
            p.creaturesElusiveUntilNextTurn = true
        })
        full()
    },
    card("shard-of-greed") {
        action("Gain 1A per friendly Shard", custom("Gain per Shard") { gain(shardCount()) })
        full()
    },
    card("brend-the-fanatic") {
        play(custom("Opponent gains 1A") { gain(1, opp) })
        destroyed(custom("Steal 3A") { steal(3) })
        full()
    },
    card("gamgee") {
        reap(custom("Steal 1A when behind") { if (p.amber < opp.amber) steal(1) })
        full()
    },
    card("knuckles-bolton") { full("Keywords only (elusive, skirmish)") },
    card("lamindra") {
        persistent { addKeyword(Keyword.ELUSIVE, 1, NeighborsOfSelfScope) }
        full()
    },
    card("little-niff") {
        on("Steal 1A when a neighbor fights", { _, p, card, e ->
            e is FightDeclared && e.attackerController == p.index && p.creatures.let { line ->
                val at = line.indexOfFirst { it.instanceId == card.instanceId }
                at >= 0 && listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).any { it.instanceId == e.attackerInstanceId }
            }
        }) { steal(1) }
        full()
    },
    card("murkens") {
        play(custom("Play a card from the opponent's archives or deck") {
            val zone = if (opp.archives.isNotEmpty()) opp.archives else opp.library
            if (zone.isEmpty()) return@custom
            val index = if (zone === opp.archives) g.rng.nextInt(zone.size) else 0
            val cardId = zone.removeAt(index)
            log("${p.name} takes $cardId from ${opp.name}")
            // A creature the opponent abducted is our own: it goes back to hand instead of being played.
            if (zone === opp.archives && opp.abductedCardIds.remove(cardId)) p.hand.add(cardId)
            else if (!playNow(cardId, owner = opp)) opp.discard.add(cardId)
        })
        full()
    },
    card("plague-rat") {
        play(custom("Each non-Rat creature takes 1D per Rat in play") {
            val rats = all.count { it.has("rat") }
            all.filter { !it.has("rat") }.forEach { damage(it, rats) }
        })
        full()
    },
    card("redlock") {
        on("At the end of your turn, gain 1A if you played no creature",
            { _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            if (p.creaturesPlayedThisTurn == 0) gain(1)
        }
        full()
    },
    card("ronnie-wristclocks") {
        play(custom("Steal 1A, or 2A from 7A") { steal(if (opp.amber >= 7) 2 else 1) })
        full()
    },
    card("scowly-caper") {
        play(custom("Scowly Caper enters play under the opponent's control") {
            if (!p.creatures.remove(c)) return@custom
            c.controllerIndex = opp.index
            // Next to their most valuable flank creature, which it then threatens.
            val atLeft = (opp.creatures.firstOrNull()?.worth ?: 0) > (opp.creatures.lastOrNull()?.worth ?: 0)
            opp.creatures.add(if (atLeft) 0 else opp.creatures.size, c)
            log("${c.cardId} enters play under ${opp.name}'s control")
        })
        restrictions { selfUsableAsActiveHouse() }
        on("Destroy a neighbor at the end of the turn", { _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            neighbors(c).minByOrNull { it.worth }?.let { destroy(it) }
        }
        full()
    },
    card("yantzee-gang") {
        action("Steal 1A", StealAmber(1))
        full()
    },
    card("bonerot-venom") {
        hooks { targetsEnemyCreatures = true }
        on("2D to the creature after it is used", { _, _, card, e -> e is CreatureUsed && e.instanceId == card.hostId }) {
            host?.let { damage(it, 2) }
        }
        full()
    }
)

private fun lifeForALifeSides(g: GameState, p: PlayerState): RemovalSides {
    val has = p.creatures.isNotEmpty()
    return RemovalSides(enemy = has && g.opponent(p).creatures.isNotEmpty(), own = has, ownCost = has)
}

/** What playing it now would cost and kill: the sacrificed creature and the best enemy creature 6D destroys. */
private fun lifeForALifeVictims(g: GameState, p: PlayerState): List<InPlayCard> {
    val cost = p.creatures.cheapestFirst().firstOrNull() ?: return emptyList()
    val target = g.opponent(p).creatures.filter { it.power - it.damage + it.armorLeft <= 6 }.maxByOrNull { it.worth }
    return listOfNotNull(cost, target)
}
