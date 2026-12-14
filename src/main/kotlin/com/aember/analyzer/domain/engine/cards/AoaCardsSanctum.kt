package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.FriendlyFlankCreaturesScope
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.NeighborsOfSelfScope
import com.aember.analyzer.domain.engine.effects.OtherFriendlyCreaturesScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CardDiscarded
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

private fun Ctx.shardCount() = p.cardsInPlay().count { it.has("shard") }

/** "Fight/Reap: You may play or use a <house> card this turn." */
private fun ambassador(cardId: String, house: House) = card(cardId) {
    fightReap(custom("Play or use one $house card this turn") {
        p.offHouseAllowance.merge(house, 1, Int::plus)
        log("${p.name} may play or use a $house card this turn")
    })
    full()
}

private fun destroyByParity(even: Boolean) = wipe("Destroy each creature with ${if (even) "even" else "odd"} power") { g, _ ->
    g.players.flatMap { it.creatures }.filter { (it.power % 2 == 0) == even }
}

internal val aoaSanctumCards: List<Pair<String, CardDefinition>> = listOf(
    card("equalize") {
        play(custom("Redistribute the A on each side's creatures") {
            listOf(mine to true, theirs to false).forEach { (line, own) ->
                val total = line.sumOf { it.capturedAmber }
                if (total == 0) return@forEach
                // Keep ours on the hardest creature to kill; put theirs on the easiest.
                val sink = if (own) line.maxByOrNull { it.power - it.damage + it.armor } else line.minByOrNull { it.power - it.damage + it.armor }
                line.forEach { it.capturedAmber = 0 }
                sink?.let {
                    it.capturedAmber = total
                    log("$total amber is moved onto ${it.cardId}")
                }
            }
        })
        full()
    },
    card("free-markets") {
        play(custom("Gain 1A per non-Sanctum house in play (max 6)") {
            val inPlay = g.players.flatMap { player -> player.cardsInPlay() + player.creatures.flatMap { it.upgrades } }
            gain(inPlay.map { it.house }.filter { it != House.SANCTUM }.distinct().size.coerceAtMost(6))
        })
        full()
    },
    card("golden-aura") {
        play(custom("Fully heal a creature; it is Sanctum and cannot be dealt damage this turn") {
            val chosen = mine.maxByOrNull { (if (!it.exhausted && it.house != House.SANCTUM) 100 else 0) + it.power }
                ?: theirs.minByOrNull { it.worth } ?: return@custom
            chosen.damage = 0
            chosen.house = House.SANCTUM
            chosen.immuneToDamageThisTurn = true
            log("${chosen.cardId} is healed, belongs to Sanctum and cannot be dealt damage this turn")
        })
        full()
    },
    card("healing-blast") {
        play(custom("Fully heal a creature; 4+ healed gains 2A") {
            val chosen = mine.maxByOrNull { it.damage } ?: theirs.minByOrNull { it.damage } ?: return@custom
            val healed = chosen.damage
            chosen.damage = 0
            log("${chosen.cardId} is fully healed ($healed damage)")
            if (healed >= 4) gain(2)
        })
        full()
    },
    card("martyr-s-end") {
        play(removal("Destroy friendly creatures for 1A each", { _, p -> RemovalSides(false, p.creatures.isNotEmpty()) }) {
            // Only worth it when it brings the next key within reach.
            val cost = r.library?.let { ForgeRules.keyCost(it, g, p) } ?: ForgeRules.BASE_KEY_COST
            val need = cost - p.amber
            val spare = mine.filter { it.capturedAmber == 0 }.cheapestFirst()
            if (need in 1..spare.size) {
                spare.take(need).forEach { destroy(it) }
                gain(need)
            }
        })
        full()
    },
    card("smite") {
        play(custom("Ready and fight with a friendly creature; 2D to the neighbors of the creature attacked") {
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            val chosen = mine.maxByOrNull { it.power } ?: return@custom
            chosen.exhausted = false
            val had = chosen.stun
            g.lastFightDefenderNeighbors = emptyList()
            if (theirs.isEmpty() || had) {
                bridge.useByEffect(g, p, chosen.instanceId, fightOnly = true)
                return@custom
            }
            if (bridge.useByEffect(g, p, chosen.instanceId, fightOnly = true)) {
                g.lastFightDefenderNeighbors.mapNotNull { find(it) }.forEach { damage(it, 2) }
            }
        })
        full()
    },
    card("eye-of-judgment") {
        action("Purge a creature from a discard pile", custom("Purge a creature from a discard pile") {
            val theirBest = opp.discard.filter { data(it)?.type == CardType.CREATURE }.maxByOrNull { playValue(it) }
            val ownWorst = p.discard.filter { data(it)?.type == CardType.CREATURE }.minByOrNull { playValue(it) }
            val (owner, cardId) = theirBest?.let { opp to it } ?: ownWorst?.let { p to it } ?: return@custom
            owner.discard.remove(cardId)
            owner.purged.add(cardId)
            log("$cardId is purged from ${owner.name}'s discard pile")
        })
        full()
    },
    card("haedroth-s-wall") {
        persistent { modifyPower(2, FriendlyFlankCreaturesScope) }
        full()
    },
    card("hallowed-shield") {
        action("A creature cannot be dealt damage this turn", custom("Shield a creature") {
            val chosen = mine.filter { !it.exhausted }.maxByOrNull { it.power } ?: return@custom
            chosen.immuneToDamageThisTurn = true
            log("${chosen.cardId} cannot be dealt damage this turn")
        })
        full()
    },
    card("proclamation-346e") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { g, self ->
                if (g.player(1 - self.controllerIndex).creatures.map { it.house }.distinct().size < 3) 2 else 0
            }
        }
        full()
    },
    card("shard-of-hope") {
        action("Capture 1A per friendly Shard", custom("A friendly creature captures per Shard") {
            mine.maxByOrNull { it.power - it.damage + it.armor }?.let { capture(it, shardCount()) }
        })
        full()
    },
    card("abond-the-armorsmith") {
        persistent { modifyArmor(1, OtherFriendlyCreaturesScope()) }
        action("Other friendly creatures get +1 armor this turn", custom("Grant +1 armor") {
            mine.filter { it !== c }.forEach { it.armorBonusThisTurn += 1 }
        })
        full()
    },
    card("anahita-the-trader") {
        reap(custom("Give a friendly artifact to the opponent; they give you 2A") {
            val artifact = p.artifacts.minByOrNull { if (it.exhausted) 0 else 1 } ?: return@custom
            p.artifacts.remove(artifact)
            artifact.controllerIndex = opp.index
            opp.artifacts.add(artifact)
            val given = minOf(2, opp.amber)
            opp.amber -= given
            p.amber += given
            log("${p.name} trades ${artifact.cardId} to ${opp.name} for $given amber")
        })
        full()
    },
    card("aubade-the-grim") {
        play(custom("Capture 3A") { capture(c, 3) })
        reap(custom("Discard 1A from Aubade") {
            if (c.capturedAmber > 0) {
                c.capturedAmber -= 1
                log("1 amber is discarded from ${c.cardId}")
            }
        })
        full()
    },
    card("baron-mengevin") {
        on("After you discard a Sanctum card, capture 1A", { g, p, _, e ->
            e is CardDiscarded && e.playerIndex == p.index && g.activePlayerIndex == p.index && e.house == House.SANCTUM
        }) { capture(c, 1) }
        full()
    },
    card("barrister-joya") {
        restrictions { opponentCannotReap() }
        full()
    },
    card("bordan-the-redeemed") {
        action("Capture 2A", custom("Capture 2A") { capture(c, 2) })
        full()
    },
    ambassador("brobnar-ambassador", House.BROBNAR),
    ambassador("dis-ambassador", House.DIS),
    ambassador("logos-ambassador", House.LOGOS),
    ambassador("mars-ambassador", House.MARS),
    card("challe-the-safeguard") { full("Keywords only (deploy, taunt)") },
    card("lion-bautrem") {
        persistent { modifyPower(2, NeighborsOfSelfScope) }
        full()
    },
    card("maruck-the-marked") {
        hooks {
            armorPrevented = { r, g, card, amount -> Ctx(r, g, g.player(card.controllerIndex), card).capture(card, amount) }
        }
        full()
    },
    card("mother-northelle") {
        reap(custom("Move 1A from a friendly creature to your pool") {
            val holder = mine.filter { it.capturedAmber > 0 }.maxByOrNull { it.capturedAmber } ?: return@custom
            holder.capturedAmber -= 1
            gain(1)
        })
        full()
    },
    card("opal-knight") {
        play(destroyByParity(even = true))
        full()
    },
    card("prince-derric-unifier") {
        play(custom("Gain 3A with creatures from 3 houses") {
            if (mine.map { it.house }.distinct().size >= 3) gain(3)
        })
        full()
    },
    card("rothais-the-fierce") { full("Keywords only (taunt, hazardous)") },
    ambassador("shadows-ambassador", House.SHADOWS),
    card("sir-marrows") {
        on("Capture the amber the opponent gains by reaping", { _, p, _, e -> e is CreatureReaped && e.playerIndex != p.index }) {
            capture(c, 1)
        }
        full()
    },
    card("the-grey-rider") {
        playFightReap(custom("Ready and fight with a neighboring creature") {
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            // Ready, then fight if it can; with no legal fight the neighbor is still readied.
            val chosen = neighbors(c).maxWithOrNull(compareBy<InPlayCard> { it.exhausted || it.stun }.thenBy { it.power })
                ?: return@custom
            val was = chosen.exhausted
            chosen.exhausted = false
            val value = bridge.effectUseValue(g, p, chosen.instanceId, fightOnly = true)
            if (value != null && value < 0) {
                chosen.exhausted = was
                return@custom
            }
            log("${c.cardId} readies ${chosen.cardId}")
            if (value != null) bridge.useByEffect(g, p, chosen.instanceId, fightOnly = true)
        })
        full()
    },
    ambassador("untamed-ambassador", House.UNTAMED),
    card("seraphic-armor") {
        persistent { modifyArmor(1, HostCreatureScope) }
        play(custom("Fully heal this creature") { host?.let { it.damage = 0 } })
        full()
    }
)
