package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.FriendlyCreaturesScope
import com.aember.analyzer.domain.engine.effects.NeighborsOfSelfScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.events.AmberStolen
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.FightUsed
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Sanctum. */

private fun Ctx.inPlayNow(card: InPlayCard) = card in g.player(card.controllerIndex).creatures

internal val mmSanctumCards: List<Pair<String, CardDefinition>> = listOf(
    card("lady-loreena") {
        hooks {
            tauntsNeighborsNeighbors = true
            protectsNeighbors = true
        }
        full()
    },
    card("angry-mob") {
        beforeFight(custom("You may discard cards from the top of your deck until you discard an Angry Mob; " +
                "put it into your hand") {
            if (p.library.isEmpty() || !confirm("angry-mob", p.library.holdsCard("angry-mob"))) return@custom
            while (p.library.isNotEmpty()) {
                val top = p.library.removeAt(0)
                if (CardKey.id(top) == "angry-mob") {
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
    card("baldric-the-bold") {
        beforeFight(custom("If the creature fought is the most powerful enemy creature, gain 2A") {
            val fought = find(g.currentFightTargetId) ?: return@custom
            if (fought.power == opp.creatures.maxOf { it.power }) gain(2)
        })
        full()
    },
    card("berinon") {
        on("After a Mutant creature enters play, enrage Berinon", { g, _, _, e ->
            e is CreatureEnteredPlay &&
                g.players.any { p -> p.creatures.any { it.instanceId == e.instanceId && it.has("mutant") } }
        }) { enrage(c) }
        reap(custom("Capture 2A") { capture(c, 2) })
        full()
    },
    card("book-of-malefaction") {
        on("After your amber is stolen, put a warrant counter on Book of Malefaction for each", { _, p, _, e ->
            e is AmberStolen && e.victimIndex == p.index
        }) {
            val stolen = (g.currentEvent as? AmberStolen)?.amount ?: return@on
            c.counters["warrant"] = (c.counters["warrant"] ?: 0) + stolen
        }
        omni(removal("Remove a warrant counter; if you do, purge a creature", anyCreatureSides) {
            val warrants = c.counters["warrant"] ?: 0
            if (warrants <= 0) return@removal
            c.counters["warrant"] = warrants - 1
            pick("purge", all) { target() }?.let { remove(it, LeaveDestination.PURGED, "is purged") }
        })
        full()
    },
    card("bring-low") {
        play(custom("Capture all but 5 of your opponent's A, distributed among friendly creatures") {
            repeat((opp.amber - 5).coerceAtLeast(0)) {
                val holder = pick("bring-low", mine) { mine.maxByOrNull { it.power - it.damage + it.armor } }
                    ?: return@custom
                capture(holder, 1)
            }
        })
        full()
    },
    card("bull-wark") {
        persistent {
            // numbered keywords add up (keyteki): the neighbor's own assault plus 2 per Bull-wark beside it
            effects += StaticEffect(
                StaticEffectKind.ADD_KEYWORD,
                scope = NeighborsOfSelfScope,
                keyword = Keyword.ASSAULT,
                perTarget = { g, _, target ->
                    val line = g.player(target.controllerIndex).creatures
                    val at = line.indexOf(target)
                    val beside = listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1))
                        .count { (it.copyOf ?: it.cardId) == "bull-wark" && !it.blanked }
                    (if (target.blanked) 0 else target.baseKeywords["assault"] ?: 0) + 2 * beside
                }
            )
        }
        full()
    },
    card("burning-glare") {
        play(custom("Stun an enemy creature, or stun each enemy Mutant creature") {
            if (theirs.isEmpty()) return@custom
            val mutants = theirs.filter { it.has("mutant") }
            val each = chooseIndex(listOf("creature", "mutants")) { if (mutants.count { !it.stun } > 1) 1 else 0 } == 1
            val stunned = if (each) mutants else listOfNotNull(pick("stun", theirs) {
                theirs.filter { !it.stun }.maxByOrNull { it.worth } ?: theirs.maxByOrNull { it.worth }
            })
            stunned.forEach { it.stun = true; log("${it.cardId} is stunned") }
        })
        full()
    },
    card("call-to-action") {
        play(custom("Ready each friendly Knight creature") {
            p.creatures.filter { it.has("knight") && it.exhausted }.forEach {
                it.exhausted = false
                log("${it.cardId} is readied")
            }
        })
        full()
    },
    card("commandeer") {
        play(custom("For the remainder of the turn, after you play another card, a friendly creature captures 1A") {
            var itsOwnPlay = true
            val resolver = r
            val source = c
            val player = p.index
            g.turnScopedReactions += TurnScopedReaction(
                player, g.turn, { e -> e is CardPlayed && e.playerIndex == player }
            ) { game, who ->
                // the first card played after this resolves is Commandeer itself
                if (itsOwnPlay) {
                    itsOwnPlay = false
                } else {
                    Ctx(resolver, game, who, source).run {
                        pick("commandeer", mine) { mine.maxByOrNull { it.power - it.damage + it.armor } }
                            ?.let { capture(it, 1) }
                    }
                }
            }
        })
        full()
    },
    card("dino-knight") {
        play(custom("You may exalt Dino-Knight. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-knight", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        full()
    },
    card("dmo-knight") {
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("fangs-of-gizelhart") {
        play(removal("Purge the most powerful creature", anyCreatureSides, targets = { _, g, _ -> mostPowerful(g) }) {
            val top = all.maxOfOrNull { it.power } ?: return@removal
            val tied = all.filter { it.power == top }
            pick("fangs-of-gizelhart", tied) {
                tied.filter { it.controllerIndex != p.index }.maxByOrNull { it.worth } ?: tied.minByOrNull { it.worth }
            }?.let { remove(it, LeaveDestination.PURGED, "is purged") }
        })
        full()
    },
    card("font-of-the-eye") {
        omni(custom("If an enemy creature was destroyed this turn, a friendly creature captures 1A") {
            if (opp.creaturesDestroyedThisTurn == 0) return@custom
            pick("font-of-the-eye", mine) { mine.maxByOrNull { it.power - it.damage + it.armor } }
                ?.let { capture(it, 1) }
        })
        full()
    },
    card("general-xalvador") { full("Keywords only (Enhance)") },
    card("gizelhart-s-standard") {
        persistent {
            effects += StaticEffect(
                StaticEffectKind.MODIFY_ARMOR,
                scope = FriendlyCreaturesScope,
                perTarget = { _, _, target -> if (target.capturedAmber > 0) 1 else 0 }
            )
        }
        play(custom("Exalt a friendly creature") {
            pick("exalt", mine) { mine.maxByOrNull { it.power - it.damage + it.armor } }?.let { exalt(it) }
        })
        full()
    },
    card("gizelhart-s-wrath") {
        play(wipe("Destroy each Mutant creature") { g, _ ->
            g.players.flatMap { it.creatures }.filter { it.has("mutant") }
        })
        full()
    },
    card("gizelhart-s-zealot") {
        hooks { entersReady = true }
        on("Gizelhart's Zealot enters play enraged", { _, _, card, e ->
            e is CreatureEnteredPlay && e.instanceId == card.instanceId
        }) { enrage(c) }
        full()
    },
    card("lieutenant-gorvenal") {
        on("After you fight with a creature, Lieutenant Gorvenal captures 1A", { _, _, card, e ->
            e is FightUsed && e.attackerController == card.controllerIndex
        }) { capture(c, 1) }
        full()
    },
    card("lyco-knight") { full("Keywords only (skirmish)") },
    card("mad-prophet-gizelhart") {
        hooks {
            grantsActions = { g, source, target ->
                val line = g.player(source.controllerIndex).creatures
                if (source !== target || line.size % 2 == 0 || line.getOrNull(line.size / 2) !== source) emptyList()
                else listOf("Heal" to custom("Fully heal each non-Mutant creature. Gain 1A for each healed") {
                    val hurt = (p.creatures + opp.creatures).filter { it.damage > 0 && !it.has("mutant") }
                    hurt.forEach { heal(it, it.damage) }
                    gain(hurt.size)
                })
            }
        }
        full()
    },
    card("mberheart") {
        action("Action", custom("Exalt, ward, and fully heal a friendly creature") {
            val chosen = pick("mberheart", mine) {
                mine.maxByOrNull { it.worth + it.damage + (if (it.ward) 0 else 3) }
            } ?: return@custom
            exalt(chosen)
            ward(chosen)
            heal(chosen, chosen.damage)
        })
        full()
    },
    card("purify") {
        play(removal(
            "Purge a Mutant creature; put the first non-Mutant creature of its controller's deck into play",
            { g, p ->
                RemovalSides(g.opponent(p).creatures.any { it.has("mutant") }, p.creatures.any { it.has("mutant") })
            }
        ) {
            val mutants = all.filter { it.has("mutant") }
            val purged = pick("purify", mutants) { target { it.has("mutant") } } ?: return@removal
            val controller = g.player(purged.controllerIndex)
            remove(purged, LeaveDestination.PURGED, "is purged")
            if (inPlayNow(purged)) return@removal
            while (controller.library.isNotEmpty()) {
                val top = controller.library.removeAt(0)
                val found = r.library?.cardData(top, controller.deck)
                if (found?.type == CardType.CREATURE && found.traits.none { it.equals("mutant", true) }) {
                    // half of a gigantic creature ends the search but cannot enter play
                    if (Gigantic.isHalf(CardKey.id(top))) {
                        controller.discard.add(top)
                        log("${controller.name} discards $top from their deck")
                        return@removal
                    }
                    (g.playBridge ?: r.playBridge)
                        ?.putCreatureIntoPlay(g, controller, top, controller.creatures.size, controller.index)
                    return@removal
                }
                controller.discard.add(top)
                log("${controller.name} discards $top from their deck")
            }
        })
        full()
    },
    card("seeker-of-truth") {
        fight(custom("You may fight with a friendly non-Sanctum creature") {
            mayFightWith(mine.filter { it !== c && it.house != House.SANCTUM })
        })
        full()
    },
    card("squire-alys") {
        play(custom("Capture 2A") { capture(c, 2) })
        full()
    },
    card("techno-knight") {
        reap(custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() })
        full()
    },
    card("umbra-knight") { full("Keywords only (elusive)") },
    card("xeno-knight") {
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        full()
    }
)
