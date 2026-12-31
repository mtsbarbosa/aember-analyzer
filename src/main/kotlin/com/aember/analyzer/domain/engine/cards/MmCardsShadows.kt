package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.AllCreaturesScope
import com.aember.analyzer.domain.engine.effects.AllOtherWithTraitScope
import com.aember.analyzer.domain.engine.effects.FriendlyCreaturesScope
import com.aember.analyzer.domain.engine.effects.FriendlyWithTraitScope
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.events.CardLeftPlay
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Shadows. */

private fun Ctx.checkState() {
    (g.playBridge ?: r.playBridge)?.checkState(g)
}

private fun survives(creature: InPlayCard, damage: Int) =
    creature.ward || creature.damage + (damage - creature.armorLeft).coerceAtLeast(0) < creature.power

private fun techno(): Effect = custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() }

internal val mmShadowsCards: List<Pair<String, CardDefinition>> = listOf(
    card("bo-nithing") {
        play(custom("Steal 1A for each forged key your opponent has") { if (opp.keys > 0) steal(opp.keys) })
        full()
    },
    card("borrow") {
        play(custom("Take control of an enemy artifact. While under your control, it belongs to house Shadows") {
            val taken = pick("borrow", opp.artifacts.toList()) {
                opp.artifacts.maxByOrNull { it.capturedAmber * 10 + playValue(it.cardId) }
            } ?: return@custom
            opp.artifacts.remove(taken)
            taken.controllerIndex = p.index
            if (taken.house != House.SHADOWS) {
                taken.baseHouse = taken.house
                taken.house = House.SHADOWS
            }
            p.artifacts.add(taken)
            log("${p.name} takes control of ${taken.cardId}")
        })
        full()
    },
    card("boss-zarek") {
        persistent {
            effects += StaticEffect(
                StaticEffectKind.ADD_KEYWORD,
                scope = FriendlyCreaturesScope,
                keyword = Keyword.ELUSIVE,
                perTarget = { _, _, target -> if (target.capturedAmber > 0) 1 else 0 }
            )
        }
        full()
    },
    card("dark-mber-vault") {
        persistent { modifyPower(2, FriendlyWithTraitScope("mutant")) }
        on("After you play a Mutant creature, draw a card", { g, p, _, e ->
            e is CreatureEnteredPlay && e.played && e.playerIndex == p.index &&
                g.players.any { who -> who.creatures.any { it.instanceId == e.instanceId && it.has("mutant") } }
        }) { draw(1) }
        full()
    },
    card("dark-wave") {
        play(removal("Deal 2D to each non-Mutant creature", anyCreatureSides,
            { g, _ -> g.players.flatMap { it.creatures }.filter { !it.has("mutant") && !survives(it, 2) } }) {
            (p.creatures + opp.creatures).filter { !it.has("mutant") }.forEach { damage(it, 2) }
        })
        full()
    },
    card("dino-thief") {
        play(custom("You may exalt Dino-Thief. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-thief", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        full()
    },
    card("dmo-thief") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("doom-sigil") {
        persistent { addKeyword(Keyword.POISON, 1, AllCreaturesScope) }
        play(custom("If there are no creatures in play, destroy Doom Sigil") {
            if (p.creatures.isEmpty() && opp.creatures.isEmpty()) r.destroyArtifact(g, c)
        })
        on("If there are no creatures in play, destroy Doom Sigil", { g, _, _, e ->
            e is CardLeftPlay && g.players.all { it.creatures.isEmpty() }
        }) {
            if (c in g.player(c.controllerIndex).artifacts) r.destroyArtifact(g, c)
        }
        full()
    },
    card("francis-the-economist") {
        fight(custom("Each player gains 1A") {
            gain(1, opp)
            gain(1)
        })
        full()
    },
    card("liam-say") {
        on("At the start of your turn, you may deal 1D to a creature", { _, p, _, e ->
            e is TurnStarted && e.playerIndex == p.index
        }) {
            if (all.isEmpty() || !confirm("liam-say", theirs.isNotEmpty())) return@on
            val target = pick("liam-say", all) { damageTarget(1) } ?: return@on
            damage(target, 1)
            // nothing runs a state check before the house is chosen
            checkState()
        }
        full()
    },
    card("look-over-there") {
        play(custom("Deal 2D to a creature. If it is not destroyed, steal 1A") {
            val target = pick("look-over-there", all) {
                theirs.filter { !survives(it, 2) }.maxByOrNull { it.worth }
                    ?: theirs.maxByOrNull { it.worth }
                    ?: mine.filter { survives(it, 2) }.cheapestFirst().firstOrNull()
                    ?: mine.cheapestFirst().firstOrNull()
            } ?: return@custom
            if (!damageDestroys(target, 2)) steal(1)
        })
        full()
    },
    card("lyco-thief") { full("Keywords only (elusive, skirmish)") },
    card("mastermindy") {
        on("At the end of your turn, put a scheme counter on Mastermindy", { g, p, _, e ->
            e is TurnEnded && g.activePlayerIndex == p.index
        }) { c.counters["scheme"] = (c.counters["scheme"] ?: 0) + 1 }
        action("Action", custom("Remove each scheme counter from Mastermindy. Steal 1A for each removed") {
            val removed = c.counters.remove("scheme") ?: 0
            if (removed > 0) steal(removed)
        })
        full()
    },
    card("miasma-bomb") {
        action("Action", custom("Destroy Miasma Bomb. Your opponent skips the forge a key step next turn") {
            r.destroyArtifact(g, c)
            opp.skipsForgeNextTurn = true
        })
        full()
    },
    card("mutant-cutpurse") { full("Keywords only (Enhance)") },
    card("opportunist") {
        persistent { addKeyword(Keyword.ELUSIVE, 1, HostCreatureScope) }
        play(custom("The host captures 1A from its opponent") { host?.let { capture(it, 1) } })
        full()
    },
    card("pincerator") {
        on("At the end of each turn, deal 1D to each flank creature", { _, _, _, e -> e is TurnEnded }) {
            val flanks = g.players.flatMap { it.creatures }.filter { isFlank(it) }
            flanks.forEach { damage(it, 1) }
            checkState()
        }
        full()
    },
    card("rad-penny") {
        play(custom("Steal 1A") { steal(1) })
        destroyed(custom("Shuffle Rad Penny into your deck") {
            remove(c, LeaveDestination.SHUFFLE_INTO_DECK, "is shuffled into the deck")
        })
        full()
    },
    card("ransack") {
        play(custom("Steal 1A. Discard the top card of your deck. If it is a Shadows card, repeat") {
            do {
                steal(1)
                val top = p.library.removeFirstOrNull() ?: break
                p.discard.add(top)
                log("${p.name} discards $top from their deck")
            } while (house(top) == House.SHADOWS)
        })
        full()
    },
    card("reckless-rizzo") {
        action("Action", custom("Steal 2A. Until the start of your next turn, Reckless Rizzo loses elusive") {
            steal(2)
            if (c.hasKeyword(Keyword.ELUSIVE)) {
                c.baseKeywords = c.baseKeywords - "elusive"
                c.keywords = c.keywords - "elusive"
                c.counters["lost-elusive"] = 1
            }
        })
        on("Reckless Rizzo regains elusive at the start of your turn", { _, p, card, e ->
            e is TurnStarted && e.playerIndex == p.index && card.counters.containsKey("lost-elusive")
        }) {
            c.counters.remove("lost-elusive")
            c.baseKeywords = c.baseKeywords + ("elusive" to 1)
            c.keywords = c.keywords + ("elusive" to 1)
        }
        full()
    },
    card("sacro-thief") { full("Keywords only (elusive)") },
    card("safe-house") {
        action("Action", custom("Archive a friendly creature from play") {
            // amber on it goes to the opponent, so by default one without amber that gains most from a replay
            val saved = pick("safe-house", mine) {
                mine.filter { it.capturedAmber == 0 }.maxByOrNull { it.damage * 2 + playValue(it.cardId) }
                    ?: mine.minByOrNull { it.capturedAmber }
            } ?: return@custom
            remove(saved, LeaveDestination.ARCHIVES, "is archived")
        })
        full()
    },
    card("shadowsaurus") {
        action("Action", custom("Move each A from an enemy creature to your opponent's pool. If it had any, " +
                "take control of it; it belongs to house Shadows") {
            val target = pick("shadowsaurus", theirs) {
                theirs.filter { it.capturedAmber > 0 }.maxByOrNull { it.worth - it.capturedAmber }
            } ?: return@custom
            val held = target.capturedAmber
            if (held <= 0) return@custom
            target.capturedAmber = 0
            gain(held, opp)
            opp.creatures.remove(target)
            target.controllerIndex = p.index
            target.houseWhileControlled = House.SHADOWS
            target.houseControllerIndex = p.index
            p.creatures.add(target)
            log("${p.name} takes control of ${target.cardId}")
        })
        full()
    },
    card("splinter") { full("Keywords only (Enhance)") },
    card("subtle-otto") {
        play(custom("Your opponent discards a random card from their hand") {
            if (opp.hand.isNotEmpty()) discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp)
        })
        full()
    },
    card("techno-thief") {
        reap(techno())
        full()
    },
    card("tempting-offer") {
        play(removal("Return an enemy creature to its owner's hand. If you do, your opponent gains 1A",
            { g, p -> RemovalSides(g.opponent(p).creatures.isNotEmpty(), false) }) {
            val target = pick("tempting-offer", theirs) { theirs.maxByOrNull { it.worth } } ?: return@removal
            bounce(target)
            if (target !in opp.creatures) gain(1, opp)
        })
        full()
    },
    card("the-shadowsmith") {
        persistent {
            addKeyword(Keyword.ELUSIVE, 1, AllOtherWithTraitScope("mutant"))
            addKeyword(Keyword.ELUSIVE, 1, SelfScope)
        }
        full()
    },
    card("vandalize") {
        play(custom("Look at the top 3 cards of your opponent's deck. Discard 1, put the others back in any order") {
            val top = opp.library.take(3)
            if (top.isEmpty()) return@custom
            val gone = chooseIndex(top) { top.indices.maxBy { playValue(top[it]) } }
            opp.discard.add(opp.library.removeAt(gone))
            log("${p.name} discards ${top[gone]} from the top of ${opp.name}'s deck")
            val rest = opp.library.take(top.size - 1)
            if (rest.size == 2) {
                // by default the card that helps them least goes on top
                val first = chooseIndex(rest) { rest.indices.minBy { playValue(rest[it]) } }
                opp.library[0] = rest[first]
                opp.library[1] = rest[1 - first]
            }
        })
        full()
    },
    card("xeno-thief") {
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        full()
    }
)
