package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/*
 * Keyteki audit of the cards that still ran on raw generator output (anomaly-fix batch 28). The generator
 * stamped "All effect sentences mapped" on texts whose qualifiers it had dropped: "for the remainder of the
 * turn" became a flat gain, "a creature with power 3 or lower" became any creature, "2 enemy creatures"
 * became every enemy creature, and so on.
 */

private fun InPlayCard.gone() = damage == Int.MAX_VALUE

private fun PlayerState.isOnFlank(card: InPlayCard) =
    creatures.firstOrNull() === card || creatures.lastOrNull() === card

/** Greedy removal target: the most valuable enemy creature passing [filter]; an own one only when mandatory. */
private fun removalTarget(
    g: GameState,
    p: PlayerState,
    mandatory: Boolean,
    filter: (PlayerState, InPlayCard) -> Boolean): InPlayCard? {
    val opp = g.opponent(p)
    return opp.creatures
        .filter { !it.gone() && filter(opp, it) }
        .maxByOrNull { it.power + 2 * it.capturedAmber }
        ?: if (mandatory) p.creatures.filter { !it.gone() && filter(p, it) }.cheapestFirst().firstOrNull() else null
}

private fun destroyNow(g: GameState, p: PlayerState, target: InPlayCard) {
    if (!g.markDestroyed(target)) return
    g.lastDamagedTargetId = target.instanceId
    g.lastDamageDestroyed = true
    g.log("${p.name} destroys ${target.cardId}")
}

/** Sides [removalTarget] could hit; an own creature only counts when the removal is mandatory. */
private fun removalSides(
    mandatory: Boolean,
    filter: (PlayerState, InPlayCard) -> Boolean): (GameState, PlayerState) -> RemovalSides =
    { g, p ->
        val opp = g.opponent(p)
        RemovalSides(
            opp.creatures.any { filter(opp, it) }, mandatory && p.creatures.any { filter(p, it) })
    }

private fun destroyTarget(notes: String, mandatory: Boolean, filter: (PlayerState, InPlayCard) -> Boolean) =
    CustomEffect(notes, removalSides(mandatory, filter)) { _, g, p, _ ->
        val target =
            removalTarget(g, p, mandatory, filter) ?: return@CustomEffect g.log("${p.name} has no creature to destroy")
        destroyNow(g, p, target)
    }

private fun purgeTarget(notes: String, filter: (InPlayCard) -> Boolean) =
    CustomEffect(notes, removalSides(true) { _, c -> filter(c) }) { r, g, p, _ ->
        val target = removalTarget(g, p, mandatory = true) { _, c -> filter(c) }
            ?: return@CustomEffect g.log("${p.name} has no creature to purge")
        r.leavePlay(g, target, LeaveDestination.PURGED, "${target.cardId} is purged")
    }

private fun stealIf(notes: String, amount: Int, condition: (GameState, PlayerState) -> Boolean) =
    CustomEffect(notes) { r, g, p, _ ->
        if (condition(g, p))
            r.stealAmber(g, p, amount) else g.log("${p.name}'s steal condition is not met")
    }

/** Kill value of dealing [amount] damage to [c] (its power when it dies, a sliver otherwise). */
private fun killValue(c: InPlayCard, amount: Int): Double =
    if (amount - c.armorLeft >= c.power - c.damage)
        c.power + 2.0 * c.capturedAmber else 0.1 * amount

val dslCardOverridesAudit: List<Pair<String, CardDefinition>> = listOf(
    card("full-moon") {
        play(GainAmberOnTriggerThisTurn(1, TurnTrigger.FRIENDLY_CREATURE_PLAYED))
        fidelity(FidelityLevel.FULL,
            "Play: for the remainder of the turn, gain 1A each time you play a creature")
    },
    card("crystal-hive") {
        action(
            "For the remainder of the turn gain 1A each time a creature reaps",
            GainAmberOnTriggerThisTurn(1, TurnTrigger.CREATURE_REAPS))
        fidelity(
            FidelityLevel.FULL,
            "Action: for the remainder of the turn, gain 1A each time a creature reaps")
    },
    card("grabber-jammer") {
        persistent { modifyKeyCost(1, PayerScope.OPPONENT_OF_CONTROLLER) }
        reap(CaptureAmber(1, SelfCreature))
        fight(CaptureAmber(1, SelfCreature))
        fidelity(FidelityLevel.FULL, "Your opponent's keys cost +1A; Fight/Reap: capture 1A")
    },
    // "Capture N" without a chosen creature: the card itself captures (keyteki capture() targets the source).
    card("charette") {
        play(CaptureAmber(3, SelfCreature))
        fidelity(FidelityLevel.FULL, "Play: capture 3A")
    },
    card("champion-tabris") {
        fight(CaptureAmber(1, SelfCreature))
        fidelity(FidelityLevel.FULL, "Fight: capture 1A")
    },
    card("raiding-knight") {
        play(CaptureAmber(1, SelfCreature))
        fidelity(FidelityLevel.FULL, "Play: capture 1A")
    },
    card("sequis") {
        reap(CaptureAmber(1, SelfCreature))
        fidelity(FidelityLevel.FULL, "Reap: capture 1A")
    },
    card("old-bruno") {
        play(CaptureAmber(3, SelfCreature))
        fidelity(FidelityLevel.FULL, "Elusive; Play: capture 3A")
    },
    card("troll") {
        reap(Heal(3, SelfCreature))
        fidelity(FidelityLevel.FULL, "Reap: Troll heals 3 damage")
    },
    card("commander-remiel") {
        reap(UseCreature(FriendlyCreature(), excludeHouse = House.SANCTUM))
        fidelity(FidelityLevel.FULL, "Reap: use a friendly non-Sanctum creature (real use path)")
    },
    card("ulyq-megamouth") {
        reap(UseCreature(FriendlyCreature(), excludeHouse = House.MARS))
        fight(UseCreature(FriendlyCreature(), excludeHouse = House.MARS))
        fidelity(FidelityLevel.FULL, "Fight/Reap: use a friendly non-Mars creature (real use path)")
    },
    card("relentless-assault") {
        play(ReadyAndFight(FriendlyCreature(Scope.ALL)))
        fidelity(
            FidelityLevel.FULL,
            "Play: ready and fight with up to 3 different friendly creatures, one at a time")
    },
    card("lights-out") {
        play(CustomEffect("return 2 enemy creatures to their owner's hand") { r, g, p, _ ->
            g.opponent(p).creatures.filter { !it.gone() }
                .sortedByDescending { it.power + 2 * it.capturedAmber + it.upgrades.size }
                .take(2)
                .forEach {
                    r.leavePlay(g, it, LeaveDestination.HAND,
                        "${it.cardId} returns to its owner's hand") }
        })
        fidelity(FidelityLevel.FULL, "Play: return 2 enemy creatures to their owner's hand")
    },
    card("mighty-lance") {
        play(CustomEffect("deal 3D to a creature and 3D to a neighbor of it") { r, g, p, _ ->
            val enemies = g.opponent(p).creatures.filter { !it.gone() }
            val best = enemies.indices.maxByOrNull { i ->
                killValue(enemies[i], 3) +
                        (listOfNotNull(enemies.getOrNull(i - 1), enemies.getOrNull(i + 1))
                            .maxOfOrNull { killValue(it, 3) }
                    ?: 0.0)
            } ?: return@CustomEffect
            val target = enemies[best]
            val neighbor =
                listOfNotNull(enemies.getOrNull(best - 1), enemies.getOrNull(best + 1))
                    .maxByOrNull { killValue(it, 3) }
            r.applyDamage(g, target, 3)
            neighbor?.let { r.applyDamage(g, it, 3) }
        })
        fidelity(FidelityLevel.FULL, "Play: deal 3D to a creature and 3D to a neighbor of that creature")
    },
    card("sloppy-labwork") {
        play(Sequence(listOf(
            ArchiveFromHand(1, SelfPlayer),
            CustomEffect("discard a card") { r, g, p, _ ->
                // Discard the card least likely to be played soon: from the house with the fewest cards in hand.
                val lib = r.library
                val byHouse = p.hand.groupingBy { lib?.cardData(it, p.deck)?.house }.eachCount()
                val pick = g.handDiscardChooser?.invoke(p, p.hand.toList())?.takeIf { it in p.hand }
                    ?: p.hand.minByOrNull {
                        byHouse[lib?.cardData(it, p.deck)?.house] ?: 0 } ?: return@CustomEffect
                g.log("${p.name} discards ${r.cardName(pick)}")
                discardFromHand(r.library, g, p, pick)
            }
        )))
        fidelity(FidelityLevel.FULL, "Play: archive a card; discard a card")
    },
    card("oubliette") {
        play(purgeTarget("purge a creature with power 3 or lower") { it.power <= 3 })
        fidelity(FidelityLevel.FULL, "Play: purge a creature with power 3 or lower")
    },
    card("the-harder-they-come") {
        play(purgeTarget("purge a creature with power 5 or higher") { it.power >= 5 })
        fidelity(FidelityLevel.FULL, "Play: purge a creature with power 5 or higher")
    },
    card("hand-of-dis") {
        play(destroyTarget("destroy a creature that is not on a flank", mandatory = true) {
            side, c -> !side.isOnFlank(c) })
        fidelity(FidelityLevel.FULL, "Play: destroy a creature that is not on a flank")
    },
    card("master-of-2") {
        reap(destroyTarget("you may destroy a creature with 2 power", mandatory = false)
        { _, c -> c.power == 2 })
        fidelity(FidelityLevel.FULL, "Reap: you may destroy a creature with 2 power (enemy only)")
    },
    card("master-of-3") {
        reap(destroyTarget("you may destroy a creature with 3 power", mandatory = false)
        { _, c -> c.power == 3 })
        fidelity(FidelityLevel.FULL, "Reap: you may destroy a creature with 3 power (enemy only)")
    },
    card("regrowth") {
        play(CustomEffect("return a creature from your discard pile to your hand") { r, g, p, _ ->
            val lib = r.library ?: return@CustomEffect
            val creatures = p.discard.filter { lib.cardData(it)?.type == CardType.CREATURE }
            val pick = creatures.lastOrNull { CardKey.id(it) == "chota-hazri" }
                ?: creatures.maxByOrNull { lib.cardData(it)?.power ?: 0 }
                ?: return@CustomEffect g.log("${p.name} has no creature in the discard pile")
            p.discard.remove(pick)
            p.hand.add(pick)
            g.log("${p.name} returns ${r.cardName(pick)} from the discard pile to hand")
        })
        fidelity(FidelityLevel.FULL, "Play: return a creature from your discard pile to your hand")
    },
    card("horseman-of-death") {
        play(CustomEffect("return each Horseman creature from your discard pile to your hand") { r, g, p, _ ->
            val lib = r.library ?: return@CustomEffect
            val horsemen = p.discard.filter { id ->
                lib.cardData(id)?.let {
                    it.type == CardType.CREATURE && it.traits.any { t ->
                        t.equals("horseman", true) } } == true
            }
            horsemen.forEach { p.discard.remove(it); p.hand.add(it) }
            g.log("${p.name} returns ${horsemen.size} Horseman creature(s) from the discard pile to hand")
        })
        fidelity(FidelityLevel.FULL, "Play: return each Horseman creature from your discard pile to your hand")
    },
    card("lifeweb") {
        play(stealIf("if your opponent played 3 or more creatures on their previous turn, " +
                "steal 2A", 2) { g, p ->
            g.opponent(p).creaturesPlayedPreviousTurn >= 3
        })
        fidelity(FidelityLevel.FULL,
            "Play: if your opponent played 3 or more creatures on their previous turn, steal 2A")
    },
    card("stampede") {
        play(stealIf("if you used 3 or more creatures this turn, steal 2A", 2) { _, p ->
            p.creatures.count { it.usedThisTurn > 0 } >= 3
        })
        fidelity(FidelityLevel.PARTIAL,
            "Play: if you used 3 or more creatures this turn, steal 2A (creatures that left play since are not counted)")
    },
    card("take-that-smartypants") {
        play(stealIf(
            "steal 2A if your opponent has 3 or more Logos cards in play", 2) { g, p ->
            val opp = g.opponent(p)
            (opp.creatures + opp.artifacts)
                .sumOf { c ->
                    (if (c.house == House.LOGOS) 1 else 0) + c.upgrades.count { it.house == House.LOGOS } } >= 3
        })
        fidelity(FidelityLevel.FULL, "Play: steal 2A if your opponent has 3 or more Logos cards in play")
    },
    card("irradiated-mber") {
        play(Conditional(
            OpponentAmberAtLeast(6), DealDamage(3, EnemyCreature(Scope.ALL))))
        fidelity(FidelityLevel.FULL,
            "Play: if your opponent has 6A or more, deal 3D to each enemy creature")
    },
    card("radiant-truth") {
        play(CustomEffect("stun each enemy creature not on a flank") { _, g, p, _ ->
            val opp = g.opponent(p)
            val hit = opp.creatures.filter { !opp.isOnFlank(it) }
            hit.forEach { it.stun = true }
            if (hit.isNotEmpty()) g.log("${hit.joinToString(", ") { it.cardId }} is stunned")
        })
        fidelity(FidelityLevel.FULL, "Play: stun each enemy creature not on a flank")
    },
    card("mack-the-knife") {
        restrictions { selfUsableAsActiveHouse() }
        action("Deal 1D to a creature",
            Sequence(
                listOf(DealDamage(1, AnyCreature()),
                Conditional(DamageDestroyedTarget, GainAmber(1)))))
        fidelity(FidelityLevel.FULL,
            "Elusive; usable as if it belonged to the active house; Action: deal 1D, gain 1A if it destroys")
    },
    card("dysania") {
        play(CustomEffect("your opponent discards each archived card; gain 1A for each") { _, g, p, _ ->
            val opp = g.opponent(p)
            val archived = opp.archives.toList()
            opp.archives.clear()
            var own = 0
            archived.forEach { id ->
                // Abducted cards go to their owner's discard and do not pay (keyteki counts owner == controller).
                if (id in opp.abductedCardIds) {
                    opp.abductedCardIds.remove(id); p.discard.add(id)
                } else { opp.discard.add(id); own++ }
            }
            g.log("${opp.name} discards ${archived.size} archived card(s)")
            if (own > 0) g.gainAmber(p, own, "${p.name} gains $own amber from Dysania")
        })
        fidelity(FidelityLevel.FULL,
            "Play: your opponent discards each archived card; gain 1A for each of their own cards discarded")
    },
    card("feeding-pit") {
        action(
            "Discard a creature from your hand",
            CustomEffect("discard a creature from your hand; if you do, gain 1A") { r, g, p, _ ->
                val lib = r.library ?: return@CustomEffect
                val pick =
                    p.hand
                        .filter { lib.cardData(it)?.type == CardType.CREATURE }
                        .minByOrNull { lib.cardData(it)?.power ?: 0 }
                    ?: return@CustomEffect g.log("${p.name} has no creature in hand to discard")
                g.log("${p.name} discards ${r.cardName(pick)}")
                discardFromHand(r.library, g, p, pick)
                g.gainAmber(p, 1, "${p.name} gains 1 amber from Feeding Pit")
        })
        fidelity(FidelityLevel.FULL, "Action: discard a creature from your hand; if you do, gain 1A")
    },
    card("word-of-returning") {
        play(CustomEffect("deal 1D per amber on each enemy creature; return that amber to your pool") {
            r, g, p, _ ->
                val carriers = g.opponent(p).creatures.filter { it.capturedAmber > 0 }
                carriers.forEach { r.applyDamage(g, it, it.capturedAmber) }
                val total = carriers.sumOf { it.capturedAmber }
                carriers.forEach { it.capturedAmber = 0 }
                if (total > 0)
                    g.gainAmber(p, total,
                        "${p.name} returns $total amber from enemy creatures to their pool")
        })
        fidelity(FidelityLevel.FULL,
            "Play: deal 1D to each enemy creature for each A on it; return all that A to your pool")
    },
    card("creeping-oblivion") {
        play(PurgeFromDiscard(2, OpponentPlayer))
        fidelity(FidelityLevel.FULL, "Play: purge up to 2 cards from a discard pile (the AI picks the opponent's)")
    },
    card("crazy-killing-machine") {
        action(
            "Discard the top card of each player's deck",
            CustomEffect("discard each top card; destroy a creature or artifact of each card's house") {
                r, g, p, source ->
                    val lib = r.library ?: return@CustomEffect
                    val drawn =
                        g.players.mapNotNull {
                            pl -> pl.library.removeFirstOrNull()?.also { pl.discard.add(it) }?.let { it to pl } }
                    val tops = drawn.map { it.first }
                    g.log("${p.name} discards ${tops.joinToString(", ") { r.cardName(it) }} " +
                            "from the top of the decks")
                    var destroyed = 0
                    val hit = mutableSetOf<String>()
                    drawn.forEach { (id, from) ->
                        val house = lib.cardData(id, from.deck)?.house ?: return@forEach
                        val opp = g.opponent(p)
                        // Enemy cards first (strongest creature, then artifact), our own cheapest only when nothing else.
                        val pick =
                            opp.creatures
                                .filter { it.house == house && !it.gone() && it.instanceId !in hit }
                                .maxByOrNull { it.power }
                            ?: opp.artifacts.firstOrNull { it.house == house && it.instanceId !in hit }
                            ?: p.artifacts.firstOrNull {
                                it.house == house && it.instanceId != source.instanceId && it.instanceId !in hit }
                            ?: p.creatures.filter {
                                it.house == house && !it.gone() && it.instanceId !in hit }.cheapestFirst().firstOrNull()
                            ?: (source.takeIf { it.house == house && it.instanceId !in hit })
                            ?: return@forEach
                        hit += pick.instanceId
                        destroyed++
                        if (pick.type == CardType.ARTIFACT)
                            r.destroyArtifact(g, pick) else destroyNow(g, p, pick)
                    }
                    if (destroyed < 2 && source.instanceId !in hit) r.destroyArtifact(g, source)
        })
        fidelity(FidelityLevel.FULL,
            "Action: discard each top card; destroy a creature or artifact of each card's house; " +
                    "destroy itself unless 2 were destroyed")
    }
)
