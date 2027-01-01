package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.events.CardDiscarded
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Logos. */

private val Ctx.logosCards: List<String>
    get() = (p.hand + p.archives).filter { house(it) == House.LOGOS }

/** Discards [cardId] from the hand, else from the archives (only a discard from hand is one "from your hand"). */
private fun Ctx.discardFromHandOrArchives(cardId: String) {
    if (cardId in p.hand) {
        discardFromHand(cardId)
    } else if (p.archives.remove(cardId)) {
        p.discard.add(cardId)
        log("${p.name} discards $cardId from their archives")
    }
}

private fun Ctx.topCardToArchives() {
    val top = p.library.removeFirstOrNull() ?: return
    p.archives.add(top)
    log("${p.name} archives the top card of their deck")
}

/** "Discard a card from your hand. If you do, draw a card." */
private fun techno(): Effect = custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() }

internal val mmLogosCards: List<Pair<String, CardDefinition>> = listOf(
    card("auto-encoder") {
        on("After a card is discarded from your hand, archive the top card of your deck", { _, p, _, e ->
            e is CardDiscarded && e.playerIndex == p.index
        }) { topCardToArchives() }
        full()
    },
    card("auto-vac-5150") {
        action("Action", custom("Discard a card from your archives to make keys cost +3A on your opponent's next " +
                "turn, or else archive a card") {
            if (p.archives.isNotEmpty() && confirm("auto-vac-discard", opp.amber >= 4)) {
                val archived = p.archives.toList()
                val gone = archived[chooseIndex(archived) { archived.indices.minBy { playValue(archived[it]) } }]
                p.archives.remove(gone)
                p.discard.add(gone)
                opp.keyCostNextTurnBonus += 3
                log("${p.name} discards $gone from their archives; keys cost +3 for ${opp.name} next turn")
            } else if (p.hand.isNotEmpty()) {
                val hand = p.hand.toList()
                archiveFromHand(hand[chooseIndex(hand) { hand.indexOf(handByLeastWanted().first()) }])
            }
        })
        full()
    },
    card("bot-bookton") {
        reap(PlayTopCard(SelfPlayer))
        full()
    },
    card("causal-loop") {
        play(custom("Archive a card. Archive Causal Loop") {
            if (p.hand.isNotEmpty()) {
                val hand = p.hand.toList()
                archiveFromHand(hand[chooseIndex(hand) { hand.indexOf(handByLeastWanted().first()) }])
            }
            // an action is not in play: the card itself is moved, so it does not reach the discard pile
            val played = g.copyingCard?.takeIf { it.instanceId == c.instanceId } ?: c
            if (!played.relocated) {
                played.relocated = true
                g.player(played.ownerIndex).archives.add(played.key)
                log("${played.cardId} is archived")
            }
        })
        full()
    },
    card("cyber-clone") {
        play(removal("Purge another creature; take its power, armor, keywords and traits", anyCreatureSides) {
            val others = all.filter { it !== c }
            val source = pick("cyber-clone", others) {
                theirs.maxByOrNull { it.worth } ?: others.maxByOrNull { it.power }
            } ?: return@removal
            // the card itself, not what it may be a copy of (keyteki: a copied Mimic Gel has no power)
            val printed = data(source.cardId) ?: return@removal
            // the values are taken even when a ward stops the purge (keyteki)
            remove(source, LeaveDestination.PURGED, "is purged")
            c.basePower = (printed.power ?: 0) + c.powerCounters
            c.power = c.basePower
            c.baseArmor = printed.armor ?: 0
            c.armor = c.baseArmor
            c.traits = (c.traits + printed.traits.map { it.lowercase() }).distinct()
            val keywords = c.baseKeywords.toMutableMap()
            printed.keywords.forEach { keyword ->
                val parts = keyword.lowercase().split(":")
                // words about how the card was played are not abilities of a creature already in play
                if (parts[0] in setOf("alpha", "omega", "deploy")) return@forEach
                keywords.merge(parts[0], parts.getOrNull(1)?.toIntOrNull() ?: 1, ::maxOf)
            }
            c.baseKeywords = keywords
            c.keywords = keywords
            log("${c.cardId} copies ${printed.name}")
            if (c.power <= 0) destroy(c)
        })
        full()
    },
    card("diametric-charge") {
        play(removal("Deal 1D to a creature, with 2D splash", anyCreatureSides) {
            fun value(target: com.aember.analyzer.domain.engine.model.InPlayCard): Int {
                val hit = listOf(target to 1) + neighbors(target).map { it to 2 }
                return hit.sumOf { (creature, amount) ->
                    val side = if (creature.controllerIndex == p.index) -1 else 1
                    side * (if (kills(creature, amount)) 2 * creature.worth + 2 else amount)
                }
            }
            pick("diametric-charge", all) { all.maxByOrNull { value(it) } }?.let { damage(it, 1, splash = 2) }
        })
        full()
    },
    card("dino-bot") {
        play(custom("You may exalt Dino-Bot. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-bot", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        reap(techno())
        full()
    },
    card("dmo-bot") {
        reap(techno())
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("eclectic-inquiry") {
        play(custom("Archive the top 2 cards of your deck") { repeat(2) { topCardToArchives() } })
        full()
    },
    card("even-ivan") {
        action("Action", stealing("If your opponent has an even amount of A, steal 1A",
            { g, p -> if (g.opponent(p).amber % 2 == 0) 1 else 0 }) {
            if (opp.amber % 2 == 0) steal(1)
        })
        full()
    },
    card("forge-compiler") {
        on("After your opponent forges a key, destroy Forge Compiler and ward each friendly creature",
            { _, p, _, e -> e is KeyForged && e.playerIndex != p.index }) {
            r.destroyArtifact(g, c)
            p.creatures.forEach { ward(it) }
        }
        full()
    },
    card("infomorph") { full("Keywords only (Enhance)") },
    card("krrrzzzaaap") {
        play(removal("Destroy each non-Mutant creature. Gain 1 chain", anyCreatureSides,
            { g, _ -> g.players.flatMap { it.creatures }.filter { !it.has("mutant") } }) {
            p.chains += 1
            log("${p.name} gains 1 chain")
            (p.creatures + opp.creatures).filter { !it.has("mutant") }.forEach { destroy(it) }
        })
        full()
    },
    card("lethologica") {
        play(custom("Discard cards from the top of your deck until you discard a Logos card; put it into your hand") {
            while (p.library.isNotEmpty()) {
                val top = p.library.removeAt(0)
                if (house(top) == House.LOGOS) {
                    p.hand.add(top)
                    log("${p.name} takes $top into their hand")
                    return@custom
                }
                p.discard.add(top)
                log("${p.name} discards $top from their deck")
            }
        })
        full()
    },
    card("library-card") {
        action("Action", custom("Purge Library Card. For the remainder of the turn, after you play a card, draw") {
            remove(c, LeaveDestination.PURGED, "is purged")
            if (c in p.artifacts) return@custom
            val player = p.index
            g.turnScopedReactions += TurnScopedReaction(
                player, g.turn, { e -> e is CardPlayed && e.playerIndex == player }
            ) { game, who -> drawCards(game, who, 1) }
        })
        full()
    },
    card("lyco-bot") {
        reap(techno())
        full()
    },
    card("mind-over-matter") {
        play(removal("Put each creature into its owner's archives", anyCreatureSides,
            { g, _ -> g.players.flatMap { it.creatures } }) {
            (p.creatures + opp.creatures).forEach { remove(it, LeaveDestination.ARCHIVES, "is archived") }
        })
        full()
    },
    card("munchling") {
        fight(custom("You may discard a Logos card from your hand or archives. If you do, gain 1A") {
            val logos = logosCards
            if (logos.isEmpty() || !confirm("munchling", true)) return@custom
            val chosen = logos[chooseIndex(logos) { logos.indices.minBy { playValue(logos[it]) } }]
            discardFromHandOrArchives(chosen)
            gain(1)
        })
        full()
    },
    card("mutagenic-serum") {
        omni(unlocking("Destroy Mutagenic Serum. You may use friendly Mutant creatures this turn", { _, p ->
            p.creatures.filter { it.has("mutant") && !it.exhausted && it.house != p.activeHouse }
        }) {
            r.destroyArtifact(g, c)
            p.creatures.filter { it.has("mutant") }.forEach { p.mayUseCardIdsThisTurn.add(it.instanceId) }
            val player = p.index
            g.turnScopedReactions += TurnScopedReaction(
                player, g.turn, { e -> e is CreatureEnteredPlay }
            ) { _, who ->
                who.creatures.filter { it.has("mutant") }.forEach { who.mayUseCardIdsThisTurn.add(it.instanceId) }
            }
        })
        full()
    },
    card("novu-dynamo") {
        on("At the start of your turn, discard a Logos card from your hand or archives to gain 1A, " +
                "or else destroy Novu Dynamo", { _, p, _, e -> e is TurnStarted && e.playerIndex == p.index }) {
            val logos = logosCards
            if (logos.isNotEmpty() && confirm("novu-dynamo", true)) {
                val chosen = logos[chooseIndex(logos) { logos.indices.minBy { playValue(logos[it]) } }]
                discardFromHandOrArchives(chosen)
                gain(1)
            } else {
                // nothing runs a state check before the house is chosen
                (g.playBridge ?: r.playBridge)?.destroyNow(g, listOf(c)) ?: destroy(c)
            }
        }
        full()
    },
    card("odd-clawde") {
        action("Action", stealing("If your opponent has an odd amount of A, steal 1A",
            { g, p -> if (g.opponent(p).amber % 2 != 0) 1 else 0 }) {
            if (opp.amber % 2 != 0) steal(1)
        })
        full()
    },
    card("opposition-research") {
        play(custom("Enemy creatures cannot reap during your opponent's next turn") {
            opp.cannotReapNextTurn = true
        })
        full()
    },
    card("professor-terato") {
        on("Each Mutant creature gains \"Reap: Draw a card\"", { g, _, _, e ->
            e is CreatureReaped &&
                g.players.any { p -> p.creatures.any { it.instanceId == e.instanceId && it.has("mutant") } }
        }) {
            val reaped = (g.currentEvent as? CreatureReaped)?.let { find(it.instanceId) } ?: return@on
            draw(1, g.player(reaped.controllerIndex))
        }
        full()
    },
    card("q-mechs") {
        play(custom("Draw a card") { draw(1) })
        destroyed(custom("Archive Q-Mechs") { remove(c, LeaveDestination.ARCHIVES, "is archived") })
        full()
    },
    card("sacro-bot") {
        reap(techno())
        full()
    },
    card("titan-engineer") {
        persistent {
            conditional(StaticEffect(StaticEffectKind.KEY_COST_MODIFIER, amount = 1, payer = PayerScope.ANY)) {
                g, self -> !EffectRegistry.isFlank(g, self)
            }
        }
        full()
    },
    card("umbra-bot") {
        reap(techno())
        full()
    },
    card("xeno-bot") {
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        reap(techno())
        full()
    }
)
