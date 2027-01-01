package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.events.CreatureDestroyed
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.CardType

private fun discardCards(amount: Int) = custom("Discard $amount card(s) from hand") {
    handByLeastWanted().take(amount).forEach { discardFromHand(it) }
}

/** The key imps: nobody forges the key that would be their [keys]+1th. */
private fun CardDefinition.forbidsKeyAfter(keys: Int) = hooks { forbidsForge = { _, _, payer -> payer.keys == keys } }

private fun stunReapedCreature() = custom("Stun the creature that reaped") {
    val reaped = find((g.currentEvent as CreatureReaped).instanceId) ?: return@custom
    reaped.stun = true
    log("${reaped.cardId} is stunned")
}

internal val aoaDisCards: List<Pair<String, CardDefinition>> = listOf(
    card("banish") {
        play(custom("Put an enemy creature into its owner's archives") {
            target(mandatory = false)?.let { remove(it, LeaveDestination.ARCHIVES, "is put into the archives") }
        })
        full()
    },
    card("binding-irons") {
        play(custom("Opponent gains 3 chains") {
            opp.chains += 3
            log("${opp.name} gains 3 chains (${opp.chains})")
        })
        full()
    },
    card("cull-the-weak") {
        play(custom("Destroy the least powerful enemy creature") {
            theirs.minWithOrNull(compareBy<InPlayCard> { it.power }.thenByDescending { it.worth })?.let { destroy(it) }
        })
        full()
    },
    card("exhume") {
        play(custom("Play a creature from your discard pile") {
            // keyteki offers only what can be played: not an Alpha card (Exhume came first), not a seventh copy.
            val playable = p.discard.filter { id ->
                data(id)?.type == CardType.CREATURE && data(id)?.keywords?.none { it.startsWith("alpha") } == true &&
                    (p.cardNamesPlayedOrUsedThisRound[CardKey.id(id)] ?: 0) < 6
            }
            if (playable.isEmpty()) { log("exhume has no creature to play (discard: ${p.discard.distinct().joinToString().ifEmpty { "empty" }})"); return@custom }
            val chosen = g.playFromDiscardChooser?.invoke(p, playable)?.takeIf { it in playable }
                ?: playable.maxByOrNull { (data(it)?.power ?: 0) + (if (data(it)?.tags?.contains(CardTag.MENTIONS_PLAY) == true) 4 else 0) + (data(it)?.amber ?: 0) * 2 }
                ?: return@custom
            log("exhume can play ${playable.distinct().joinToString()}: picks $chosen")
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            p.discard.remove(chosen)
            p.hand.add(chosen)
            bridge.playCardFromHand(g, p, chosen, null)
        })
        full()
    },
    card("misery-exploit") {
        play(custom("Gain 1A per damaged enemy creature") { gain(theirs.count { it.damage > 0 }) })
        full()
    },
    card("not-finished-with-you") {
        play(custom("Shuffle the creatures of your discard pile into your deck") {
            val all = p.discard.filter { data(it)?.type == CardType.CREATURE }
            if (all.isEmpty()) return@custom
            // "Any number": keeping to one house is a choice; without it everything goes back.
            val byHouse = all.groupBy { data(it)!!.house }
            val creatures = g.reshuffleHouseChooser?.invoke(p, byHouse)?.let { byHouse[it] } ?: all
            creatures.forEach { p.discard.remove(it) }
            p.library.addAll(creatures)
            p.library.shuffle(g.rng)
            log("${p.name} shuffles ${creatures.size} creature(s) from the discard pile into the deck")
        })
        full()
    },
    card("ortannu-s-binding") {
        play(custom("Deal 2D to a friendly creature") {
            val chosen = mine.filter { !kills(it, 2) }.maxByOrNull { it.power - it.damage } ?: mine.cheapestFirst().firstOrNull()
            chosen?.let { damage(it, 2) }
        })
        full()
    },
    card("pain-reaction") {
        play(custom("Deal 2D to an enemy creature; if destroyed, 2D to its neighbors") {
            val chosen = theirs.maxByOrNull { t ->
                if (!kills(t, 2)) 0 else t.worth + neighbors(t).sumOf { if (kills(it, 2)) it.worth else 0 }
            } ?: return@custom
            val beside = neighbors(chosen)
            if (damageDestroys(chosen, 2)) beside.forEach { damage(it, 2) }
        })
        full()
    },
    card("shadow-of-dis") {
        play(custom("Enemy creatures' text boxes are blank until your next turn") {
            opp.creaturesBlanked = true
            r.library?.let { EffectRegistry.recalculate(it, g) }
        })
        full()
    },
    card("unlocked-gateway") {
        play(removal("Destroy each creature", anyCreatureSides) { all.forEach { destroy(it) } })
        full()
    },
    card("orb-of-invidius") {
        reaction("Stun a creature after it reaps", stunReapedCreature()) { _, _, _, e -> e is CreatureReaped }
        full()
    },
    card("shard-of-pain") {
        action("Deal 1D per friendly Shard among enemy creatures", custom("1D per Shard, divided among enemies") {
            if (theirs.isNotEmpty()) divide(shardCount()) { it.controllerIndex != p.index }
        })
        full()
    },
    card("wretched-doll") {
        action("Destroy doomed creatures, or put a doom counter on a creature", removal("Doom counters", anyCreatureSides) {
            val doomed = all.filter { it.doomCounter }
            if (doomed.isNotEmpty()) {
                doomed.forEach { destroy(it) }
            } else {
                target()?.let {
                    it.doomCounter = true
                    log("${it.cardId} gets a doom counter")
                }
            }
        })
        full()
    },
    card("ancient-yurk") {
        play(discardCards(3))
        full()
    },
    card("angwish") {
        persistent { modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { _, self -> self.damage } }
        full()
    },
    card("bloodshard-imp") {
        on("A creature that reaps is destroyed", { _, _, _, e -> e is CreatureReaped }) {
            find((g.currentEvent as CreatureReaped).instanceId)?.let { destroy(it) }
        }
        full()
    },
    card("bronze-key-imp") {
        forbidsKeyAfter(0)
        full()
    },
    card("silver-key-imp") {
        forbidsKeyAfter(1)
        full()
    },
    card("gold-key-imp") {
        forbidsKeyAfter(2)
        full()
    },
    card("gub") {
        persistent {
            conditional(StaticEffect(StaticEffectKind.MODIFY_POWER, scope = SelfScope, amount = 5)) { g, self ->
                !EffectRegistry.isFlank(g, self)
            }
            conditional(StaticEffect(StaticEffectKind.ADD_KEYWORD, scope = SelfScope, keyword = Keyword.TAUNT, amount = 1)) { g, self ->
                !EffectRegistry.isFlank(g, self)
            }
        }
        full()
    },
    card("mber-imp") {
        reaction("Stun a creature after it reaps", stunReapedCreature()) { _, _, _, e -> e is CreatureReaped }
        full()
    },
    card("neffru") {
        on("The owner of a destroyed creature gains 1A", { _, _, _, e -> e is CreatureDestroyed }) {
            gain(1, g.player((g.currentEvent as CreatureDestroyed).ownerIndex))
        }
        full()
    },
    card("old-yurk") {
        play(discardCards(2))
        full()
    },
    card("onyx-knight") {
        play(wipe("Destroy each creature with odd power") { g, _ -> g.players.flatMap { it.creatures }.filter { it.power % 2 != 0 } })
        full()
    },
    card("ortannu-the-chained") {
        reap(custom("Return each Ortannu's Binding from discard; 2D with 2D splash for each") {
            val copies = p.discard.filter { CardKey.id(it) == "ortannu-s-binding" }
            copies.forEach { p.discard.remove(it); p.hand.add(it) }
            repeat(copies.size) {
                val chosen = theirs.maxByOrNull {
                    t -> (listOf(t) + neighbors(t))
                            .sumOf { if (kills(it, 2)) it.worth + 1 else 1 } }
                    ?: mine.cheapestFirst().firstOrNull() ?: return@repeat
                damage(chosen, 2, splash = 2)
            }
        })
        full()
    },
    card("skullion") {
        play(removal(
            "Sacrifice a friendly creature",
            { _, p -> RemovalSides(false, p.creatures.isNotEmpty()) }) {
            val chosen = mine.filter { it !== c }.cheapestFirst().firstOrNull() ?: c
            // keyteki destroys it, so its "Destroyed:" abilities resolve.
            destroy(chosen)
        })
        full()
    },
    card("spyyyder") {
        hooks { poisonWhenAttacking = { g, target -> EffectRegistry.isFlank(g, target) } }
        full()
    },
    card("streke") {
        hooks { refillPenalty = { g, self -> if (EffectRegistry.isFlank(g, self)) 0 else 1 } }
        full()
    },
    card("tezmal") {
        reap(custom("Opponent cannot choose a house next turn") {
            val house = g.houseBanChooser?.invoke(p) ?: opp.deck.houses.maxByOrNull { house ->
                opp.creatures.count { it.house == house } * 2 + opp.artifacts.count { it.house == house }
            } ?: return@custom
            opp.deniedHousesNextTurn.add(house)
            log("${opp.name} cannot choose $house next turn")
        })
        full()
    },
    card("yurk") {
        play(discardCards(1))
        full()
    },
    card("soulkeeper") {
        hooks {
            hostDestroyed = { r, g, p, upgrade, _ ->
                // Among the most powerful, one that is not already dying.
                Ctx(r, g, p, upgrade).run {
                    theirs.maxWithOrNull(compareBy<InPlayCard> { it.power }.thenBy { it.damage < it.power })?.let { destroy(it) }
                }
            }
        }
        full()
    }
)
