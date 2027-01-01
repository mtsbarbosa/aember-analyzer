package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Dis. */

private val Ctx.sins: Int get() = p.creatures.count { it.has("sin") }

private fun Ctx.destroyNow(victims: List<InPlayCard>) {
    (g.playBridge ?: r.playBridge)?.destroyNow(g, victims) ?: victims.forEach { destroy(it) }
}

private val ownCreatureSides: (com.aember.analyzer.domain.engine.model.GameState,
        com.aember.analyzer.domain.engine.model.PlayerState) -> RemovalSides =
    { _, p -> RemovalSides(false, p.creatures.isNotEmpty()) }

internal val mmDisCards: List<Pair<String, CardDefinition>> = listOf(
    card("bonesaw") {
        hooks { entersReadyIf = { _, player -> player.creaturesDestroyedThisTurn > 0 } }
        full()
    },
    card("brabble") {
        destroyed(custom("Your opponent loses 1A, or 3A if it is not your turn") {
            lose(opp, if (g.activePlayerIndex == p.index) 1 else 3)
        })
        full()
    },
    card("break-key") {
        play(custom("If your opponent has more forged keys, unforge one of their keys; they gain 6A") {
            if (opp.keys <= p.keys) return@custom
            opp.keys--
            opp.forgedColors.removeLastOrNull()
            log("${opp.name}'s most recent key is unforged (keys: ${opp.keys})")
            gain(6, opp)
        })
        full()
    },
    card("dark-minion") {
        destroyed(custom("Deal 1D to each enemy creature") {
            opp.creatures.toList().forEach { damage(it, 1) }
        })
        full()
    },
    card("desire") {
        persistent { modifyKeyCost(4, PayerScope.ANY) }
        reap(custom("Forge a key at current cost, reduced by 1A for each friendly Sin creature") {
            r.forgeKey(g, p, ForgeKey(extraCost = -sins))
        })
        full()
    },
    card("dino-fiend") {
        play(custom("You may exalt Dino-Fiend. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-fiend", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("double-doom") {
        play(removal("Return an enemy creature to its owner's hand; your opponent discards a random card",
            { g, p -> RemovalSides(g.opponent(p).creatures.isNotEmpty(), false) }) {
            pick("double-doom", theirs) { theirs.maxByOrNull { it.worth } }?.let { bounce(it) }
            if (opp.hand.isNotEmpty()) discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp)
        })
        full()
    },
    card("envy") {
        reap(custom("If there are 2 or more friendly Sin creatures, capture all of your opponent's A") {
            if (sins >= 2) capture(c, opp.amber)
        })
        full()
    },
    card("essence-scale") {
        action("Action", custom("Destroy a friendly creature; ready and use a friendly creature of its house") {
            val victim = pick("essence-scale", mine) {
                mine.filter { v -> mine.any { it !== v && it.house == v.house } }.minByOrNull { it.worth }
                    ?: mine.minByOrNull { it.worth }
            } ?: return@custom
            val house = victim.house
            destroyNow(listOf(victim))
            if (victim in p.creatures) return@custom
            readyAndUse(mine.filter { it.house == house })
        })
        full()
    },
    card("gluttony") {
        play(custom("Exalt Gluttony once for each friendly Sin creature") { exalt(c, sins) })
        reap(custom("Move each A from friendly creatures to your pool") {
            val held = p.creatures.sumOf { it.capturedAmber }
            p.creatures.forEach { it.capturedAmber = 0 }
            gain(held)
        })
        full()
    },
    card("greed") {
        hooks { refillBonusIf = { g, card -> g.player(card.controllerIndex).creatures.count { it.has("sin") } } }
        full()
    },
    card("grim-reminder") {
        play(custom("Choose a house; archive each creature of that house from your discard pile. Gain 1 chain") {
            val creatures = p.discard.filter { data(it)?.type == CardType.CREATURE }
            val houses = p.deck.houses.distinct()
            val best = houses.indices.maxByOrNull { i ->
                creatures.filter { house(it) == houses[i] }.sumOf { playValue(it) }
            } ?: return@custom
            val named = houses[chooseIndex(houses.map { it.name }) { best }]
            creatures.filter { house(it) == named }.forEach {
                p.discard.remove(it)
                p.archives.add(it)
                log("${p.name} archives $it")
            }
            p.chains += 1
            log("${p.name} gains 1 chain")
        })
        full()
    },
    card("hystricog") {
        action("Action", removal("Destroy a damaged creature",
            { g, p ->
                RemovalSides(g.opponent(p).creatures.any { it.damage > 0 }, p.creatures.any { it.damage > 0 })
            }) {
            pick("hystricog", all.filter { it.damage > 0 }) { target { it.damage > 0 } }?.let { destroy(it) }
        })
        full()
    },
    card("imp-losion") {
        play(removal("Destroy a friendly creature and an enemy creature", anyCreatureSides) {
            val friend = pick("imp-losion-friendly", mine) { mine.minByOrNull { it.worth } }
            val foe = pick("imp-losion-enemy", theirs) { theirs.maxByOrNull { it.worth } }
            destroyNow(listOfNotNull(friend, foe))
        })
        full()
    },
    card("lyco-fiend") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("mark-of-dis") {
        play(custom("Deal 2D to a creature; if it survives, its controller must choose its house next turn") {
            val marked = pick("mark-of-dis", all) { damageTarget(2) } ?: return@custom
            damage(marked, 2)
            val controller = g.player(marked.controllerIndex)
            if (marked !in controller.creatures || marked.damage >= marked.power) return@custom
            controller.forcedHouseNextTurn = marked.house
            log("${controller.name} must choose ${marked.house} next turn")
        })
        full()
    },
    card("painmail") {
        hooks { targetsAnyCreature = true }
        on("After any player chooses Dis, put Painmail into its owner's archives and destroy this creature",
            { _, _, card, e -> e is HouseChosen && e.house == House.DIS && card.hostId != null }) {
            val wearer = host ?: return@on
            if (!wearer.upgrades.remove(c)) return@on
            g.player(c.ownerIndex).archives.add(c.key)
            log("${c.cardId} is archived")
            r.announceLeftPlay(g, c)
            // nothing runs a state check before the main phase
            destroyNow(listOf(wearer))
        }
        full()
    },
    card("picaroon") {
        persistent {
            modifyPowerPerTarget(SelfScope) { g, source, _ ->
                val line = g.player(source.controllerIndex).creatures
                val at = line.indexOf(source)
                listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1))
                    .filter { at >= 0 && !it.has("changeling") }
                    .sumOf { it.power }
            }
        }
        full()
    },
    card("pride") {
        reap(custom("Ward each friendly Sin creature") { p.creatures.filter { it.has("sin") }.forEach { ward(it) } })
        full()
    },
    card("ritual-of-tognath") {
        play(removal("Destroy 2 friendly creatures", ownCreatureSides) {
            val first = pick("ritual-of-tognath", mine) { mine.minByOrNull { it.worth } } ?: return@removal
            val rest = mine.filter { it !== first }
            val second = pick("ritual-of-tognath", rest) { rest.minByOrNull { it.worth } }
            destroyNow(listOfNotNull(first, second))
        })
        full()
    },
    card("sacro-fiend") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("sinder") {
        reap(removal("Destroy a friendly creature", ownCreatureSides) {
            pick("sinder", mine) { mine.minByOrNull { it.worth } }?.let { destroy(it) }
        })
        full()
    },
    card("skixuno") {
        play(removal("Destroy each other creature; a +1 power counter for each destroyed", anyCreatureSides,
            { g, p -> g.players.flatMap { it.creatures } }) {
            val others = (p.creatures + opp.creatures).filter { it !== c }
            destroyNow(others)
            val destroyed = others.count { it !in p.creatures && it !in opp.creatures }
            if (destroyed > 0 && c in p.creatures) addPower(c, destroyed)
        })
        full()
    },
    card("snarette") {
        on("At the end of your turn, capture 1A", { g, p, _, e ->
            e is TurnEnded && g.activePlayerIndex == p.index
        }) { capture(c, 1) }
        action("Action", custom("Move each A from Snarette to the common supply") {
            log("${c.capturedAmber} amber moves from ${c.cardId} to the common supply")
            c.capturedAmber = 0
        })
        full()
    },
    card("stirring-grave") {
        play(custom("Archive a creature from your discard pile") {
            val creatures = p.discard.filter { data(it)?.type == CardType.CREATURE }
            if (creatures.isEmpty()) return@custom
            val chosen = creatures[chooseIndex(creatures) { creatures.indices.maxBy { playValue(creatures[it]) } }]
            p.discard.remove(chosen)
            p.archives.add(chosen)
            log("${p.name} archives $chosen")
        })
        full()
    },
    card("techno-fiend") {
        reap(custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() })
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("turnkey") {
        play(custom("Unforge an opponent's key; when Turnkey leaves play, they forge a key at no cost") {
            if (opp.keys <= 0) return@custom
            opp.keys--
            opp.forgedColors.removeLastOrNull()
            log("${opp.name}'s most recent key is unforged (keys: ${opp.keys})")
            c.counters["turnkey"] = 1
        })
        on("When Turnkey leaves play, your opponent forges a key at no cost", { _, _, card, e ->
            e is CardLeftPlay && e.instanceId == card.instanceId && card.counters["turnkey"] == 1
        }) {
            c.counters.remove("turnkey")
            r.forgeKey(g, opp, ForgeKey(free = true))
        }
        full()
    },
    card("umbra-fiend") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("wrath") {
        fight(custom("For each friendly Sin creature, enrage an enemy creature") {
            val left = theirs.toMutableList()
            repeat(sins) {
                val angered = pick("wrath", left) {
                    left.filter { !it.enraged }.minByOrNull { it.power - it.damage } ?: left.firstOrNull()
                } ?: return@custom
                left.remove(angered)
                enrage(angered)
            }
        })
        full()
    },
    card("xeno-fiend") {
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    }
)
