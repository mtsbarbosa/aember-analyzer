package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.takeCard
import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.House

/** Damage the creature being fought is not part of: "each neighbor of the creature X fights". */
private fun splashNeighborsOfFightTarget(amount: Int) = custom("Deal ${amount}D to each neighbor of the creature fought") {
    val target = find(g.currentFightTargetId) ?: return@custom
    neighbors(target).forEach { damage(it, amount) }
}

internal val aoaBrobnarCards: List<Pair<String, CardDefinition>> = listOf(
    card("1-2-punch") {
        play(custom("Stun an enemy creature; destroy it if it was already stunned") {
            val stunned = theirs.filter { it.stun }.maxByOrNull { it.worth }
            val fresh = theirs.filter { !it.stun }.maxByOrNull { it.worth }
            if (stunned != null && (fresh == null || stunned.worth * 2 >= fresh.worth)) {
                destroy(stunned)
            } else if (fresh != null) {
                fresh.stun = true
                log("${fresh.cardId} is stunned")
            }
        })
        full()
    },
    card("first-blood") {
        play(custom("Deal 2D per friendly Brobnar creature, divided") {
            divide(2 * mine.count { it.house == House.BROBNAR })
        })
        full()
    },
    card("into-the-fray") {
        play(custom("A friendly Brobnar creature gains \"Fight: Ready this creature\"") {
            val chosen = mine.filter { it.house == House.BROBNAR }
                .maxWithOrNull(compareBy<InPlayCard> { !it.exhausted && !it.stun }.thenBy { it.power }) ?: return@custom
            chosen.readiesAfterFightThisTurn = true
            log("${chosen.cardId} will ready after fighting this turn")
        })
        full()
    },
    card("might-makes-right") {
        play(custom("Sacrifice creatures with total power 25+ to forge a key at no cost") {
            if (mine.sumOf { it.power } < 25) return@custom
            // The sacrifice is optional ("may"): decline it when a card forbids forging.
            if (r.library?.let { EffectRegistry.forgeForbidden(it, g, p) } == true) return@custom
            val chosen = mutableListOf<InPlayCard>()
            for (creature in mine.sortedByDescending { it.power }) {
                if (chosen.sumOf { it.power } >= 25) break
                chosen += creature
            }
            val power = chosen.associateWith { it.power }
            r.destroyCreaturesNow(g, chosen)
            if (power.filterKeys { it !in p.creatures }.values.sum() >= 25) r.resolveInternal(g, p, c, ForgeKey(free = true))
        })
        full()
    },
    card("pound") {
        play(custom("Deal 2D to a creature with 1D splash") {
            damageTarget(2)?.let { damage(it, 2, splash = 1) }
        })
        full()
    },
    card("the-flex") {
        play(custom("Exhaust a ready friendly Brobnar creature and gain half its power") {
            val chosen = mine.filter { it.house == House.BROBNAR && !it.exhausted }.maxByOrNull { it.power } ?: return@custom
            chosen.exhausted = true
            log("${chosen.cardId} is exhausted")
            gain(chosen.power / 2)
        })
        full()
    },
    card("flamethrower") {
        action("Deal 1D to a creature with 1D splash", removal("1D with 1D splash", anyCreatureSides) {
            damageTarget(1)?.let { damage(it, 1, splash = 1) }
        })
        full()
    },
    card("grump-buggy") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { g, self ->
                g.player(self.controllerIndex).creatures.count { it.power >= 5 }
            }
            modifyKeyCostDynamic(PayerScope.CONTROLLER) { g, self ->
                g.player(1 - self.controllerIndex).creatures.count { it.power >= 5 }
            }
        }
        full()
    },
    card("shard-of-strength") {
        action("+1 power counter per friendly Shard", custom("Give a friendly creature a +1 power counter per Shard") {
            val chosen = mine.maxByOrNull { it.worth } ?: return@custom
            addPower(chosen, shardCount())
        })
        full()
    },
    card("signal-fire") {
        omni(custom("Sacrifice: friendly Brobnar creatures may fight this turn") {
            remove(c, LeaveDestination.DISCARD, "is sacrificed")
            p.fightOnlyHouseThisTurn = House.BROBNAR
        })
        full()
    },
    card("bellowing-patrizate") {
        on("1D to a creature that enters play while ready", { _, _, card, e -> e is CreatureEnteredPlay && !card.exhausted }) {
            val entered = find((g.currentEvent as CreatureEnteredPlay).instanceId) ?: return@on
            damage(entered, 1)
        }
        full()
    },
    card("bingle-bangbang") {
        beforeFight(splashNeighborsOfFightTarget(5))
        full()
    },
    card("cowfyne") {
        beforeFight(splashNeighborsOfFightTarget(2))
        full()
    },
    card("brammo") {
        play(custom("Deal 2D to each enemy flank creature") {
            theirs.filter { isFlank(it) }.forEach { damage(it, 2) }
        })
        full()
    },
    card("culf-the-quiet") { full("Keyword only (elusive)") },
    card("drummernaut") {
        playFightReap(custom("Return another friendly Giant to hand") {
            val giants = mine.filter { it !== c && it.has("giant") }
            val chosen = g.returnCreatureChooser?.invoke(p, giants)?.takeIf { it in giants }
                ?: giants.maxByOrNull { (if (data(it.cardId)?.tags?.contains(CardTag.MENTIONS_PLAY) == true) 10 else 0) + it.damage }
                ?: return@custom
            bounce(chosen)
        })
        full()
    },
    card("flamewake-shaman") {
        play(custom("Deal 2D to a creature") { damageTarget(2)?.let { damage(it, 2) } })
        full()
    },
    card("foozle") {
        reap(custom("Gain 1A if an enemy creature was destroyed this turn") {
            if (opp.creaturesDestroyedThisTurn > 0) gain(1)
        })
        full()
    },
    card("forgemaster-og") {
        on("A player who forges loses all remaining amber", { _, _, _, e -> e is KeyForged }) {
            val forger = g.player((g.currentEvent as KeyForged).playerIndex)
            lose(forger, forger.amber)
        }
        full()
    },
    card("gargantes-scrapper") {
        play(custom("With 3A or more, deal 3D to an enemy creature") {
            if (p.amber >= 3) target(mandatory = false)?.let { damage(it, 3) }
        })
        full()
    },
    card("groggins") {
        restrictions { selfOnlyFightFlank() }
        full()
    },
    card("groke") {
        fight(custom("Opponent loses 1A") { lose(opp, 1) })
        full()
    },
    card("grumpus-tamer") {
        reap(custom("Search deck and discard for a War Grumpus") {
            val zone = listOf(p.library, p.discard).firstOrNull { it.holdsCard("war-grumpus") } ?: return@custom
            p.hand.add(zone.takeCard("war-grumpus") ?: return@custom)
            p.library.shuffle(g.rng)
            log("${p.name} searches out a War Grumpus")
        })
        full()
    },
    card("little-rapscal") {
        restrictions { creaturesMustFight() }
        full()
    },
    card("lollop-the-titanic") {
        hooks { fightDamage = { isAttacker, base, _, _ -> if (isAttacker) base else 0 } }
        full()
    },
    card("ogopogo") {
        on("After destroying a creature while attacking, may deal 2D", { _, _, card, e ->
            e is FightResolved && e.attackerInstanceId == card.instanceId && e.defenderDestroyed
        }) {
            target(mandatory = false)?.let { damage(it, 2) }
        }
        full()
    },
    card("war-grumpus") {
        fightReap(custom("Ready and fight with a neighboring Giant") {
            val chosen = neighbors(c).filter { it.has("giant") }.maxByOrNull { it.power } ?: return@custom
            chosen.exhausted = false
            log("${c.cardId} readies ${chosen.cardId}")
            g.playBridge?.useByEffect(g, p, chosen.instanceId, fightOnly = true)
        })
        full()
    },
    card("cybergiant-rig") {
        play(custom("Fully heal this creature and give it a +1 power counter per damage healed") {
            val creature = host ?: return@custom
            val healed = creature.damage
            creature.damage = 0
            if (healed > 0) addPower(creature, healed)
        })
        on("End of turn: lose a +1 power counter", { _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            val creature = host ?: return@on
            if (creature.powerCounters > 0) addPower(creature, -1)
        }
        full()
    }
)
