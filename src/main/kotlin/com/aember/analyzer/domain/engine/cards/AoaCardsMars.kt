package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.AllOtherWithTraitScope
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.CreatureUsed
import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.House

private fun Ctx.stunAll(targets: List<InPlayCard>) = targets.forEach {
    it.stun = true
    log("${it.cardId} is stunned")
}

private fun stunEnemyReaper() = custom("Stun the enemy creature that reaped") {
    find((g.currentEvent as CreatureReaped).instanceId)?.let { stunAll(listOf(it)) }
}

private fun enemyReap(playerIndex: Int, e: Any) = e is CreatureReaped && e.playerIndex != playerIndex

internal val aoaMarsCards: List<Pair<String, CardDefinition>> = listOf(
    card("carpet-phloxem") {
        play(removal("4D to each creature when you control none", { g, p ->
            RemovalSides(p.creatures.isEmpty() && g.opponent(p).creatures.isNotEmpty(), false)
        }, victims = { g, p ->
            if (p.creatures.isNotEmpty()) emptyList()
            else g.opponent(p).creatures.filter { it.power - it.damage <= (4 - it.armorLeft).coerceAtLeast(0) }
        }) { if (mine.isEmpty()) all.forEach { damage(it, 4) } })
        full()
    },
    card("destroy-them-all") {
        play(removal("Destroy an artifact, a creature and an upgrade", anyCreatureSides) {
            (opp.artifacts.maxByOrNull { it.upgrades.size } ?: p.artifacts.firstOrNull())?.let { r.destroyArtifact(g, it) }
            val upgraded = theirs.firstOrNull { it.upgrades.isNotEmpty() }
            val creature = target()
            val host = upgraded ?: mine.firstOrNull { it.upgrades.isNotEmpty() && it !== creature }
            val upgradeToDestroy = host?.upgrades?.firstOrNull()
            // All three go at once: the creature is destroyed with its upgrades still attached, so they still apply.
            creature?.let { r.destroyCreaturesNow(g, listOf(it)) }
            if (host != null && upgradeToDestroy != null && host in all && upgradeToDestroy in host.upgrades) {
                host.upgrades.remove(upgradeToDestroy)
                g.player(upgradeToDestroy.ownerIndex).discard.add(upgradeToDestroy.cardId)
                log("${upgradeToDestroy.cardId} is destroyed")
                r.library?.let {
                    EventBus.emit(
                        it,
                        g,
                        CardLeftPlay(upgradeToDestroy.instanceId, upgradeToDestroy.cardId, upgradeToDestroy.ownerIndex, upgradeToDestroy.controllerIndex)) }
            }
        })
        full()
    },
    card("destructive-analysis") {
        play(custom("Deal 2D, plus 2D per archived card purged") {
            val own = p.archives.filter { it !in p.abductedCardIds }
            val reach = 2 + 2 * own.size
            val chosen = theirs.filter { kills(it, reach) }.maxByOrNull { it.worth } ?: damageTarget(2) ?: return@custom
            var amount = 2
            if (chosen.controllerIndex != p.index && kills(chosen, reach)) {
                for (cardId in own) {
                    if (kills(chosen, amount)) break
                    p.archives.remove(cardId)
                    p.purged.add(cardId)
                    log("${p.name} purges $cardId from their archives")
                    amount += 2
                }
            }
            damage(chosen, amount)
        })
        full()
    },
    card("entropic-manipulator") {
        play(custom("Redistribute the damage on the enemy creatures") {
            var pool = theirs.sumOf { it.damage }
            if (pool == 0) return@custom
            theirs.forEach { it.damage = 0 }
            theirs.sortedByDescending { it.worth.toDouble() / it.power.coerceAtLeast(1) }.forEach {
                if (it.power <= pool) {
                    it.damage = it.power
                    pool -= it.power
                }
            }
            (theirs.filter { it.damage == 0 }.maxByOrNull { it.worth } ?: theirs.maxByOrNull { it.worth })?.let { it.damage += pool }
            log("${p.name} redistributes the damage on ${opp.name}'s creatures")
        })
        full()
    },
    card("exterminate-exterminate") {
        play(removal("Each Mars creature destroys a weaker non-Mars creature", anyCreatureSides) {
            val doomed = mutableSetOf<InPlayCard>()
            mine.filter { it.house == House.MARS }.sortedBy { it.power }.forEach { martian ->
                val eligible = { c: InPlayCard -> c !in doomed && c.house != House.MARS && c.power < martian.power }
                val victim = theirs.filter(eligible).maxByOrNull { it.worth } ?: mine.filter(eligible).cheapestFirst().firstOrNull()
                victim?.let { doomed += it }
            }
            doomed.forEach { destroy(it) }
        })
        full()
    },
    card("extinction") {
        play(removal("Destroy a creature and everything sharing a trait with it", anyCreatureSides) {
            fun victims(seed: InPlayCard) = all.filter { it === seed || it.traits.any { trait -> trait in seed.traits } }
            val chosen = all.maxByOrNull { seed -> victims(seed).sumOf { if (it.controllerIndex == p.index) -it.worth else it.worth } }
            if (chosen != null) victims(chosen).forEach { destroy(it) }
            p.chains += 1
            log("${p.name} gains 1 chain (${p.chains})")
        })
        full()
    },
    card("hypnobeam") {
        play(custom("Take control of an enemy creature") {
            val chosen = target(mandatory = false) ?: return@custom
            opp.creatures.remove(chosen)
            chosen.controllerIndex = p.index
            p.creatures.add(chosen)
            log("${p.name} takes control of ${chosen.cardId}")
        })
        full()
    },
    card("mars-first") {
        play(ReadyAndUse(FriendlyCreatureWithHouse(House.MARS)))
        full()
    },
    card("mars-needs-mber") {
        play(custom("Each damaged enemy non-Mars creature captures 1A from its own side") {
            theirs.filter { it.damage > 0 && it.house != House.MARS }.forEach { capture(it, 1, from = opp) }
        })
        full()
    },
    card("martian-generosity") {
        play(custom("Lose all A and draw 2 cards per A lost") {
            val lost = p.amber
            lose(p, lost)
            draw(2 * lost)
        })
        full()
    },
    card("phloxem-spike") {
        play(wipe("Destroy non-flank creatures when you control none") { g, p ->
            if (p.creatures.isNotEmpty()) emptyList()
            else g.players.flatMap { it.creatures }.filter { !EffectRegistry.isFlank(g, it) }
        })
        full()
    },
    card("mber-conduction-unit") {
        reaction("Stun an enemy creature that makes the first reap of the turn", stunEnemyReaper()) { g, p, _, e ->
            enemyReap(p.index, e) && g.creatureReapsThisTurn == 1
        }
        full()
    },
    card("shard-of-hate") {
        action("Stun an enemy creature per friendly Shard", custom("Stun per Shard") {
            stunAll(theirs.filter { !it.stun }.sortedByDescending { it.worth }.take(shardCount()))
        })
        full()
    },
    card("agent-hoo-man") {
        reap(custom("Stun a friendly and an enemy non-Mars creature") {
            val own = mine.filter { it.house != House.MARS }.sortedWith(compareBy<InPlayCard> { !it.stun }.thenBy { it.power }).firstOrNull()
            val enemy = theirs.filter { it.house != House.MARS && !it.stun }.maxByOrNull { it.worth }
                ?: theirs.firstOrNull { it.house != House.MARS }
            stunAll(listOfNotNull(own, enemy))
        })
        full()
    },
    card("collector-worm") {
        on("Fight: archive the creature Collector Worm fights", { _, _, card, e ->
            e is FightResolved && e.attackerInstanceId == card.instanceId && !e.attackerDestroyed && !e.defenderDestroyed
        }) {
            find((g.currentEvent as FightResolved).defenderInstanceId)?.let { r.abduct(g, p, listOf(it)) }
        }
        full()
    },
    card("glyxl-proliferator") {
        reap(custom("On a flank, archive a Mars card from your discard pile") {
            if (!isFlank(c)) return@custom
            val options = p.discard.filter { house(it) == House.MARS }
            val chosen = g.discardArchiveChooser?.invoke(p, options.distinct())?.takeIf { it in options }
                ?: options.maxByOrNull { playValue(it) } ?: return@custom
            p.discard.remove(chosen)
            p.archives.add(chosen)
            log("${p.name} archives $chosen from the discard pile")
        })
        full()
    },
    card("ixxyxli-fixfinger") {
        persistent { modifyArmor(1, AllOtherWithTraitScope("martian")) }
        full()
    },
    card("mindworm") {
        beforeFight(custom("The creature fought damages its neighbors with its power") {
            val fought = find(g.currentFightTargetId) ?: return@custom
            neighbors(fought).forEach { damage(it, fought.power) }
        })
        full()
    },
    card("nyzyk-resonator") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { g, self ->
                val line = g.player(self.controllerIndex).creatures
                val at = line.indexOfFirst { it.instanceId == self.instanceId }
                2 * listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).size
            }
        }
        full()
    },
    card("skybooster-squadron") {
        reap(custom("Return Skybooster Squadron to hand") { bounce(c) })
        full()
    },
    card("storm-crawler") {
        hooks { fightDamage = { _, base, _, _ -> minOf(base, 1) } }
        reaction("Stun an enemy creature after it reaps", stunEnemyReaper()) { _, p, _, e -> enemyReap(p.index, e) }
        full()
    },
    card("tyxl-beambuckler") {
        play(custom("Deal 2D to a creature and move it to a flank") {
            val chosen = damageTarget(2) ?: return@custom
            damage(chosen, 2)
            val line = g.player(chosen.controllerIndex).creatures
            if (line.remove(chosen)) line.add(chosen)
        })
        full()
    },
    card("xanthyx-harvester") {
        restrictions {
            selfCannotUseWhile { _, p, card ->
                val at = p.creatures.indexOfFirst { it.instanceId == card.instanceId }
                at >= 0 && listOfNotNull(p.creatures.getOrNull(at - 1), p.creatures.getOrNull(at + 1)).any { it.house != House.MARS }
            }
        }
        reap(GainAmber(1))
        full()
    },
    card("yxlyx-stimrager") {
        fight(custom("Deal 2D to a creature and move it to a flank") {
            val chosen = damageTarget(2) ?: return@custom
            damage(chosen, 2)
            val line = g.player(chosen.controllerIndex).creatures
            if (line.remove(chosen)) line.add(chosen)
        })
        full()
    },
    card("yzphyz-knowdrone") {
        play(custom("Archive a card; may purge an archived card to stun a creature") {
            handByLeastWanted().firstOrNull()?.let { archiveFromHand(it) }
            val victim = theirs.filter { !it.stun }.maxByOrNull { it.worth } ?: return@custom
            val (owner, cardId) = opp.archives.firstOrNull()?.let { opp to it }
                ?: p.archives.filter { it !in p.abductedCardIds }.minByOrNull { playValue(it) }
                    ?.takeIf { victim.power >= 4 }?.let { p to it }
                ?: return@custom
            owner.archives.remove(cardId)
            owner.purged.add(cardId)
            log("$cardId is purged from ${owner.name}'s archives")
            stunAll(listOf(victim))
        })
        full()
    },
    card("zysysyx-shockworm") {
        reaction("Stun an enemy creature after it reaps", stunEnemyReaper()) { _, p, _, e -> enemyReap(p.index, e) }
        full()
    },
    card("containment-field") {
        hooks { targetsEnemyCreatures = true }
        on("Destroy the creature after it is used", { _, _, card, e -> e is CreatureUsed && e.instanceId == card.hostId }) {
            host?.let { destroy(it) }
        }
        full()
    },
    card("killzord-mk-9001") {
        persistent {
            modifyPower(2, HostCreatureScope)
            modifyArmor(2, HostCreatureScope)
            addKeyword(Keyword.SKIRMISH, 1, HostCreatureScope)
        }
        hooks {
            hostFight = { _, g, p, _, _ ->
                p.chains += 1
                g.log("${p.name} gains 1 chain (${p.chains})")
            }
        }
        full()
    }
)
