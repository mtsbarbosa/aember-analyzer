package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.AllOtherWithTraitScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureDestroyed
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.FightUsed
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Untamed. */

private fun techno(): Effect = custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() }

/** "After an enemy creature is destroyed fighting <this creature>": the fight is remembered until it is over. */
private fun CardDefinition.afterItKillsInAFight(notes: String, run: Ctx.() -> Unit) {
    on("$notes (fight declared)", { _, _, card, e ->
        e is FightDeclared && (e.attackerInstanceId == card.instanceId || e.defenderInstanceId == card.instanceId)
    }) {
        val fight = g.currentEvent as? FightDeclared ?: return@on
        val foe = if (fight.attackerInstanceId == c.instanceId) fight.defenderInstanceId else fight.attackerInstanceId
        c.counters["foe"] = foe.hashCode()
    }
    on(notes, { _, _, card, e ->
        e is CreatureDestroyed && e.destroyedFighting && e.controllerIndex != card.controllerIndex &&
            card.counters["foe"] == e.instanceId.hashCode()
    }, run)
    on("$notes (fight over)", { _, _, card, e -> e is FightUsed && "foe" in card.counters }) {
        c.counters.remove("foe")
    }
}

/** The creatures Savage Clash spares: one of the most powerful enemy ones and one of the least powerful friendly ones. */
private fun clashSpared(g: GameState, p: PlayerState, pick: (String, List<InPlayCard>) -> InPlayCard?): Set<InPlayCard> {
    val enemies = g.opponent(p).creatures
    val friends = p.creatures
    val strongest = enemies.filter { it.power == enemies.maxOf { e -> e.power } }
    val weakest = friends.filter { it.power == friends.minOf { f -> f.power } }
    return setOfNotNull(
        if (strongest.isEmpty()) null else pick("savage-clash-enemy", strongest),
        if (weakest.isEmpty()) null else pick("savage-clash-friendly", weakest)
    )
}

internal val mmUntamedCards: List<Pair<String, CardDefinition>> = listOf(
    card("chonkers") {
        play(custom("Give Chonkers a +1 power counter") { addPower(c, 1) })
        afterItKillsInAFight("After an enemy creature is destroyed fighting Chonkers, double its +1 power counters") {
            if (c.powerCounters > 0) addPower(c, c.powerCounters)
        }
        full()
    },
    card("commune") {
        play(custom("Lose all of your A. Gain 4A") {
            lose(p, p.amber)
            gain(4)
        })
        full()
    },
    card("dark-faerie") {
        fight(custom("Gain 2A") { gain(2) })
        full()
    },
    card("dark-harbinger") {
        on("After you play an Untamed action card, ready Dark Harbinger", { _, p, _, e ->
            e is CardPlayed && e.playerIndex == p.index && e.type == CardType.ACTION && e.house == House.UNTAMED
        }) {
            c.exhausted = false
            log("${c.cardId} is readied")
        }
        full()
    },
    card("dark-queen-gloriana") {
        play(custom("Return a friendly non-Untamed creature to your hand") {
            val others = mine.filter { it.house != House.UNTAMED }
            pick("dark-queen-gloriana", others) {
                // one whose play effect we want again, else the one that loses the least
                others.filter { it.capturedAmber == 0 }.maxByOrNull { it.damage * 2 + playValue(it.cardId) }
                    ?: others.minByOrNull { it.capturedAmber }
            }?.let { bounce(it) }
        })
        full()
    },
    card("dino-beast") {
        play(custom("You may exalt Dino-Beast. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-beast", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        full()
    },
    card("dmo-beast") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("eunoia") {
        afterItKillsInAFight("After an enemy creature is destroyed fighting Eunoia, gain 1A and heal 2 damage") {
            gain(1)
            heal(c, 2)
        }
        full()
    },
    card("floomf") {
        fight(custom("Give a Beast creature two +1 power counters") {
            val beasts = all.filter { it.has("beast") }
            pick("floomf", beasts) {
                beasts.filter { it.controllerIndex == p.index }.maxByOrNull { it.worth }
                    ?: beasts.minByOrNull { it.worth }
            }?.let { addPower(it, 2) }
        })
        full()
    },
    card("gloriana-s-attendant") { full("Keywords only (Enhance)") },
    card("growth-surge") {
        play(custom("A flank creature gets three +1 power counters, its neighbor two, the neighbor's other neighbor one") {
            val flanks = all.filter { isFlank(it) }
            val first = pick("growth-surge", flanks) {
                flanks.filter { it.controllerIndex == p.index }.maxByOrNull { it.worth }
                    ?: flanks.minByOrNull { it.worth }
            } ?: return@custom
            val second = pick("growth-surge-neighbor", neighbors(first)) { neighbors(first).firstOrNull() }
            val third = second?.let { beside -> neighbors(beside).firstOrNull { it !== first } }
            addPower(first, 3)
            second?.let { addPower(it, 2) }
            third?.let { addPower(it, 1) }
        })
        full()
    },
    card("keyfrog") {
        destroyed(custom("Forge a key at current cost") { r.forgeKey(g, p, ForgeKey()) })
        full()
    },
    card("look-what-i-found") {
        play(custom("Return 1 card of each type from your discard pile to your hand") {
            listOf(CardType.ACTION, CardType.ARTIFACT, CardType.CREATURE, CardType.UPGRADE).forEach { type ->
                val ofType = p.discard.filter { data(it)?.type == type }
                if (ofType.isEmpty()) return@forEach
                val chosen = ofType[chooseIndex(ofType) { ofType.indices.maxBy { playValue(ofType[it]) } }]
                p.discard.remove(chosen)
                p.hand.add(chosen)
                log("${p.name} returns $chosen to their hand")
            }
        })
        full()
    },
    card("lumilu") {
        reap(custom("Gain 1A for each other friendly Beast creature") {
            gain(p.creatures.count { it !== c && it.has("beast") })
        })
        full()
    },
    card("mberlution") {
        play(removal("Destroy each creature. Each player puts each creature from their hand into play ready",
            anyCreatureSides, { g, _ -> g.players.flatMap { it.creatures } }) {
            val bridge = g.playBridge ?: r.playBridge ?: return@removal
            bridge.destroyNow(g, p.creatures + opp.creatures)
            listOf(p, opp).forEach { owner ->
                Gigantic.assemble(owner.hand.filter { data(it)?.type == CardType.CREATURE }).forEach { cardId ->
                    CardKey.parts(cardId).forEach { owner.hand.remove(it) }
                    val entered = bridge.putCreatureIntoPlay(g, owner, cardId, owner.creatures.size, owner.index)
                    if (entered != null) entered.exhausted = false
                }
            }
        })
        full()
    },
    card("mercy-malkin-queen") {
        on("After a friendly Cat creature enters play, ward it", { g, p, _, e ->
            e is CreatureEnteredPlay && e.played && e.playerIndex == p.index &&
                p.creatures.any { it.instanceId == e.instanceId && it.has("cat") }
        }) {
            (g.currentEvent as? CreatureEnteredPlay)?.let { find(it.instanceId) }?.let { ward(it) }
        }
        fight(custom("Ready a friendly Beast creature") {
            val beasts = p.creatures.filter { it.has("beast") && it.exhausted }
            pick("mercy-malkin-queen", beasts) { beasts.maxByOrNull { it.worth } }?.let {
                it.exhausted = false
                log("${it.cardId} is readied")
            }
        })
        full()
    },
    card("mushroom-with-a-view") {
        omni(custom("Heal 1 damage from each friendly creature") { p.creatures.forEach { heal(it, 1) } })
        full()
    },
    card("pismire") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { g, self ->
                val owner = g.player(self.controllerIndex)
                val ours = owner.creatures.count { it.has("mutant") }
                val theirs = g.opponent(owner).creatures.count { it.has("mutant") }
                if (ours > theirs) 2 else 0
            }
        }
        full()
    },
    card("rapid-evolution") {
        play(custom("Give a creature a +1 power counter for each A you have") {
            // keyteki: any creature and not optional, so with none of ours an enemy gets the counters
            pick("rapid-evolution", all) { mine.maxByOrNull { it.worth } ?: theirs.minByOrNull { it.worth } }
                ?.let { addPower(it, p.amber) }
        })
        full()
    },
    card("resurgence") {
        play(custom("Return a creature from your discard pile to your hand; if it is a Mutant, return another") {
            fun creatures() = p.discard.filter { data(it)?.type == CardType.CREATURE }
            fun mutant(cardId: String) = data(cardId)?.traits?.any { it.equals("mutant", true) } == true
            fun take(): String? {
                val pool = creatures()
                if (pool.isEmpty()) return null
                val chosen = pool[chooseIndex(pool) {
                    pool.indices.maxBy { playValue(pool[it]) + if (mutant(pool[it]) && pool.size > 1) 4 else 0 }
                }]
                p.discard.remove(chosen)
                p.hand.add(chosen)
                log("${p.name} returns $chosen to their hand")
                return chosen
            }
            val first = take() ?: return@custom
            if (mutant(first)) take()
        })
        full()
    },
    card("sacro-beast") { full("Keywords only (skirmish)") },
    card("savage-clash") {
        play(removal("Destroy each creature except the most powerful enemy and the least powerful friendly one",
            anyCreatureSides,
            { g, p ->
                val spared = clashSpared(g, p) { _, options -> options.first() }
                g.players.flatMap { it.creatures }.filter { it !in spared }
            }) {
            val spared = clashSpared(g, p) { purpose, options ->
                pick(purpose, options) {
                    options.maxByOrNull { if (it.controllerIndex == p.index) it.worth else -it.worth }
                }
            }
            (p.creatures + opp.creatures).filter { it !in spared }.forEach { destroy(it) }
        })
        full()
    },
    card("techno-beast") {
        reap(techno())
        full()
    },
    card("trimble") {
        persistent {
            addKeyword(Keyword.SKIRMISH, 1, AllOtherWithTraitScope("mutant"))
            addKeyword(Keyword.SKIRMISH, 1, SelfScope)
        }
        full()
    },
    card("umbra-beast") { full("Keywords only (elusive, skirmish)") },
    card("vault-s-blessing") {
        play(custom("Each player gains 1A for each Mutant creature they control") {
            val ours = p.creatures.count { it.has("mutant") }
            val theirs = opp.creatures.count { it.has("mutant") }
            gain(ours)
            gain(theirs, opp)
        })
        full()
    },
    card("xeno-beast") {
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        full()
    }
)
