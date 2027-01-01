package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.OpponentMaySpendHostAmber
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.UpgradeAttached
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.TimedGrant
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.House

/** Mass Mutation: the cards that change a rule (what a creature may do, how damage works, what may be played). */

/** "Until the start of your next turn, a creature gains [keyword] and the Mutant trait." */
private fun mutation(keyword: String, value: Int, friendlyByDefault: Boolean) =
    custom("A creature gains $keyword $value and the Mutant trait until the start of your next turn") {
        // by default the best friendly creature, else one the keyword does nothing for on the other side
        val target = pick("mutation", all) { mine.maxByOrNull { it.worth } ?: theirs.minByOrNull { it.worth } } ?: return@custom
        val adds = "mutant" !in target.traits || target.timedGrants.any { it.addedTrait }
        target.timedGrants.add(TimedGrant(p.index, keyword, value, "mutant", adds))
        target.traits = if ("mutant" in target.traits) target.traits else target.traits + "mutant"
        target.keywords = target.keywords + (keyword to maxOf(target.keywords[keyword] ?: 0, value))
        log("${target.cardId} gains $keyword and the Mutant trait")
    }

/** Animator: the artifact becomes a 3-power creature of the active house on a flank of its controller's battleline. */
private fun Ctx.animate() {
    val artifacts = g.players.flatMap { it.artifacts }.filter { it.type == CardType.ARTIFACT }
    // by default a ready artifact of ours, which can reap at once; else an enemy one to fight
    val target = pick("animate", artifacts) {
        p.artifacts.firstOrNull { !it.exhausted && it !== c }
            ?: opp.artifacts.firstOrNull().takeIf { mine.any { creature -> !creature.exhausted && creature.power >= 3 } }
            ?: c
    } ?: return
    val controller = g.player(target.controllerIndex)
    val right = confirm("flank-right", true)
    if (!controller.artifacts.remove(target)) return
    target.animatedFromHouse = target.house
    target.type = CardType.CREATURE
    target.basePower = 3 + target.powerCounters
    target.power = target.basePower
    p.activeHouse?.let {
        target.house = it
        target.baseHouse = it
    }
    controller.creatures.add(if (right) controller.creatures.size else 0, target)
    log("${target.cardId} becomes a 3-power creature on a flank")
}

/** "Play: Name a card": by default the card of the opponent's still unseen cards with the most copies. */
private fun Ctx.nameACard() {
    val unseen = (opp.library + opp.hand + opp.archives).map(CardKey::id)
    val all = (unseen + g.players.flatMap { side ->
        (side.discard + side.library + side.hand + side.archives).map(CardKey::id) + side.cardsInPlay().map { it.cardId }
    }).distinct()
    if (all.isEmpty()) return
    val named = all[chooseIndex(all) {
        val best = unseen.groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }
                .thenByDescending { data(it.key)?.amber ?: 0 }.thenBy { it.key })
            .firstOrNull()?.key
        best?.let { all.indexOf(it) } ?: 0
    }]
    c.namedCardId = named
    log("${p.name} names $named")
}

/** Saurian Egg: "Discard the top 2 cards of your deck. If you discard any Saurian creatures this way, ..." */
private fun Ctx.hatch() {
    val discarded = (1..2).mapNotNull {
        p.library.removeFirstOrNull()?.also { card ->
            p.discard.add(card)
            log("${p.name} discards $card from their deck")
        }
    }
    val saurians = discarded.filter { data(it)?.type == CardType.CREATURE && house(it) == House.SAURIAN }
    if (saurians.isEmpty()) return
    // Half a gigantic creature stays in the discard pile unless the other half came with it.
    Gigantic.assemble(saurians).forEach { key ->
        val cards = CardKey.parts(key)
        if (!p.discard.containsAll(cards)) return@forEach
        val index = if (chooseIndex(listOf("left", "right")) { 1 } == 0) 0 else p.creatures.size
        cards.forEach { p.discard.removeAt(p.discard.lastIndexOf(it)) }
        val creature = putIntoPlay(key, index)
        if (creature == null) {
            p.discard.addAll(cards)
        } else {
            creature.exhausted = false
            addPower(creature, 3)
        }
    }
    destroy(c)
}

internal val mmRuleCards: List<Pair<String, CardDefinition>> = listOf(
    // Star Alliance
    card("access-denied") {
        hooks {
            targetsEnemyCreatures = true
            hostRestrictions = listOf(SelfRestriction.CannotReap)
        }
        full()
    },
    card("detention-coil") {
        hooks {
            targetsEnemyCreatures = true
            hostRestrictions = listOf(SelfRestriction.CannotFight)
        }
        full()
    },
    // Shadows
    card("shoulder-id") {
        restrictions { selfCannotFight() }
        hooks { stealsInsteadOfDamage = true }
        full()
    },
    card("lucky-dice") {
        omni(custom("Destroy Lucky Dice; friendly creatures cannot be damaged during the opponent's next turn") {
            p.damageShieldNextOpponentTurn = true
            r.destroyArtifact(g, c)
        })
        full()
    },
    // Saurian
    card("saurian-egg") {
        restrictions {
            selfCannotReap()
            selfCannotFight()
        }
        omni(custom("Discard the top 2 cards; hatch the Saurian creatures among them") { hatch() })
        full()
    },
    // Sanctum
    card("ardent-hero") {
        hooks {
            immuneToDamageFrom = { source ->
                source.type == CardType.CREATURE && (source.power >= 5 || "mutant" in source.traits)
            }
        }
        full()
    },
    card("purifier-of-souls") {
        hooks { blocksDestroyedAbilities = true }
        full()
    },
    // Dis
    card("drecker") {
        hooks { copiesNeighborFightDamage = true }
        reap(custom("Steal 1A") { steal(1) })
        full()
    },
    card("etan-s-jar") {
        play(custom("Name a card; cards with that name cannot be played") { nameACard() })
        hooks { forbidsPlaying = { jar, cardId -> jar.namedCardId == cardId } }
        full()
    },
    card("the-pale-star") {
        omni(custom("Destroy The Pale Star; each creature has 1 power and 0 armor for the rest of the turn") {
            g.creaturesReducedThisTurn = true
            r.destroyArtifact(g, c)
        })
        full()
    },
    // Untamed
    card("cephaloist") {
        restrictions { noStealWhileAmberAtLeast(4) }
        full()
    },
    // Untamed
    card("fandangle") {
        hooks {
            readiesEntering = { source, controller, house ->
                source.controllerIndex == controller.index && controller.amber >= 4 && house != House.UNTAMED
            }
        }
        full()
    },
    card("mutation-of-cunning") {
        play(mutation("elusive", 1, true))
        full()
    },
    card("mutation-of-fury") {
        play(mutation("assault", 3, true))
        full()
    },
    card("mutation-of-instinct") {
        play(mutation("skirmish", 1, true))
        full()
    },
    card("blossom-drake") {
        persistent {
            modifyPower(SelfScope) { g, _ -> g.players.sumOf { it.artifacts.size } }
        }
        hooks { blanksArtifacts = true }
        full()
    },
    // Dis
    card("sloth") {
        on("At the end of your turn, if you did not use any creatures, gain 1A per friendly Sin creature", { _, p, _, e ->
            e is TurnEnded && e.playerIndex == p.index && !p.creaturesUsedThisTurn
        }) { gain(mine.count { it.has("sin") }) }
        full()
    },
    card("relentless-creeper") {
        hooks { returnsFromDiscardOnHouse = House.DIS }
        full()
    },
    card("waking-nightmare") {
        play(custom("Keys cost +1A per Dis creature in play during the opponent's next turn") {
            opp.keyCostPerDisCreatureNextTurn++
        })
        full()
    },
    // Logos
    card("animator") {
        action("Move an artifact to a flank as a 3-power creature of the active house", custom("Animate an artifact") { animate() })
        full()
    },
    card("the-archivist") {
        hooks { partialArchivePickup = true }
        full()
    },
    // Shadows
    card("johnny-longfingers") {
        hooks {
            grantedDestroyed = { resolver, game, source, creature ->
                if (creature.controllerIndex == source.controllerIndex && "mutant" in creature.traits) {
                    resolver.stealAmber(game, game.player(source.controllerIndex), 1)
                }
            }
        }
        full()
    },
    card("mole") {
        hooks {
            staticBehaviors = listOf(OpponentMaySpendHostAmber)
            targetsAnyCreature = true
        }
        full()
    },
    // Saurian
    card("curia-saurus") {
        hooks {
            grantedDestroyed = { _, game, source, creature ->
                if (creature.capturedAmber > 0) {
                    val enemies = game.players[1 - creature.controllerIndex].creatures.filter { it.damage < it.power }
                    val most = enemies.maxOfOrNull { it.power }
                    val tied = enemies.filter { it.power == most }
                    val chosen = game.creaturePicker?.invoke(source.cardId, "curia-saurus", tied)?.takeIf { it in tied }
                        ?: tied.firstOrNull()
                    if (chosen != null) {
                        creature.capturedAmber--
                        chosen.capturedAmber++
                        game.log("1 amber moves from ${creature.cardId} to ${chosen.cardId}")
                    }
                }
            }
        }
        full()
    },
    // Star Alliance
    card("commander-dhrxgar") {
        on("After an upgrade is attached to it or a neighbor, gain 1A", { _, _, _, e -> e is UpgradeAttached }) {
            val attached = g.currentEvent as? UpgradeAttached ?: return@on
            if (attached.hostInstanceId == c.instanceId || neighbors(c).any { it.instanceId == attached.hostInstanceId }) gain(1)
        }
        full()
    }
)
