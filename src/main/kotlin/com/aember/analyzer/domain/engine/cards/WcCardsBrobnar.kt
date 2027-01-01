package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.takeCard
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.FriendlyCreaturesScope
import com.aember.analyzer.domain.engine.effects.NeighborsCannotReap
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.effects.StaticEffect
import com.aember.analyzer.domain.engine.effects.StaticEffectKind
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.FightUsed
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.House

/** Worlds Collide Brobnar cards, batch B4. */

/** "Give a creature two +1 power counters": one of ours, the one that gains most from it. */
private fun brew(): Effect = custom("Give a creature two +1 power counters") {
    // keyteki: any creature, either side
    pick("brew", all) {
        mine.maxByOrNull { it.power - it.damage } ?: theirs.minByOrNull { it.worth } }
        ?.let { addPower(it, 2) }
}

private fun Ctx.isFlankCreature(target: com.aember.analyzer.domain.engine.model.InPlayCard) = isFlank(target)

internal val wcBrobnarCards: List<Pair<String, CardDefinition>> = listOf(
    card("ballcano") {
        play(removal("Deal 4D to each creature. Gain 2 chains", anyCreatureSides) {
            (mine + theirs).toList().forEach { damage(it, 4) }
            p.chains += 2
            log("${p.name} gains 2 chains (${p.chains})")
        })
        full()
    },
    card("berserker-slam") {
        play(removal(
            "Deal 4D to a flank creature. If this damage destroys it, its controller loses 1A",
            anyCreatureSides) {
                val flank = (mine + theirs).filter { isFlankCreature(it) }
                val victim = pick("berserker-slam", flank) {
                    flank.filter { it.controllerIndex != p.index }
                         .let { enemies ->
                            enemies.filter { kills(it, 4) }
                                    .maxByOrNull { it.worth }
                                    ?: enemies.maxByOrNull { it.worth }
                    } ?: flank.minByOrNull { it.worth }
                } ?: return@removal
                val dies = damageDestroys(victim, 4)
                if (dies) lose(g.player(victim.controllerIndex), 1)
        })
        full()
    },
    card("gron-nine-toes") {
        persistent { conditional(
            StaticEffect(StaticEffectKind.MODIFY_POWER, scope = SelfScope, amount = 4)) {
            _, self -> self.damage > 0 } }
        full()
    },
    card("mega-gron-nine-toes") {
        persistent { conditional(
            StaticEffect(StaticEffectKind.MODIFY_POWER, scope = SelfScope, amount = 4)) {
            _, self -> self.damage > 0 } }
        full()
    },
    card("narp") {
        hooks { staticBehaviors = listOf(NeighborsCannotReap) }
        full()
    },
    card("mega-narp") {
        hooks { staticBehaviors = listOf(NeighborsCannotReap) }
        full()
    },
    card("stilt-kin") {
        on("After a Giant creature is played adjacent to Stilt-Kin, ready and fight with Stilt-Kin", {
            g, _, card, e ->
            e is CreatureEnteredPlay
                && e.played
                && e.playerIndex == card.controllerIndex
                && g.player(card.controllerIndex).creatures.let { line ->
                    val at = line.indexOf(card)
                    listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1))
                        .any { it.instanceId == e.instanceId && it.has("giant") }
            }
        }) {
            c.exhausted = false
            readyAndUse(listOf(c), fightOnly = true)
        }
        full()
    },
    card("warriors--refrain") {
        play(custom("Stun each creature with power 3 or lower") {
            (mine + theirs)
                .filter { it.power <= 3 && !it.stun }
                .forEach { it.stun = true; log("${it.cardId} is stunned") }
        })
        full()
    },
    card("alaka") {
        hooks { entersReadyIf = { _, player -> player.creaturesFoughtThisTurn > 0 } }
        full()
    },
    card("mega-alaka") {
        hooks { entersReadyIf = { _, player -> player.creaturesFoughtThisTurn > 0 } }
        full()
    },
    card("chieftain-s-brew") { play(brew()); full() },
    card("groke-s-brew") { play(brew()); full() },
    card("alaka-s-brew") { play(brew()); full() },
    card("cowfyne-s-brew") { play(brew()); full() },
    card("gron-s-brew") { play(brew()); full() },
    card("mogghunter-s-brew") { play(brew()); full() },
    card("narp-s-brew") { play(brew()); full() },
    card("shorty-s-brew") { play(brew()); full() },
    card("mega-ganger-chieftain") {
        play(custom("You may ready and fight with a neighboring creature") {
            if (confirm("mega-ganger-chieftain", true))
                readyAndUse(neighbors(c), fightOnly = true)
        })
        full()
    },
    card("mega-groke") {
        fight(custom("Your opponent loses 1A") { lose(opp, 1) })
        full()
    },
    card("mogghunter") {
        fight(removal("Deal 2D to a flank creature", anyCreatureSides) {
            val flanks = (mine + theirs).filter { isFlankCreature(it) }
            pick("mogghunter", flanks) {
                target(true) { isFlankCreature(it) } }
                ?.let { damage(it, 2) }
        })
        full()
    },
    card("mega-mogghunter") {
        fight(removal("Deal 2D to a flank creature", anyCreatureSides) {
            val flanks = (mine + theirs).filter { isFlankCreature(it) }
            pick("mega-mogghunter", flanks) {
                target(true) { isFlankCreature(it) } }
                ?.let { damage(it, 2) }
        })
        full()
    },
    card("power-of-fire") {
        play(custom("Sacrifice a friendly creature. " +
                "If you do, each player loses A equal to half its power. Gain 1 chain") {
            val victim = pick("power-of-fire", mine.toList()) {
                mine.minByOrNull { it.worth } }
                ?: run { p.chains += 1; return@custom }
            val half = victim.power / 2
            // "if you do": the destroy event must not be canceled (a ward spent on it cancels it)
            // (a replacement such as Self-Bolstering Automata's rebuild also cancels it,
            // so the destroy is carried out right now)
            (g.playBridge ?: r.playBridge)
                ?.destroyNow(g, listOf(victim))
                ?: destroy(victim)
            val destroyed = victim !in p.creatures || victim.damage == Int.MAX_VALUE
            if (destroyed) log("${p.name} destroys ${victim.cardId}")
            p.chains += 1
            log("${p.name} gains 1 chain (${p.chains})")
            if (destroyed) {
                lose(opp, half)
                lose(p, half)
            }
        })
        full()
    },
    card("mega-cowfyne") {
        beforeFight(DealDamageToFightsNeighbors(2))
        full()
    },
    card("gravelguts") {
        on("After an enemy creature is destroyed fighting Gravelguts, give it two +1 power counters", {
            _, p, card, e ->
                e is FightResolved && ((e.attackerInstanceId == card.instanceId
                        && e.defenderDestroyed && e.defenderController != p.index) ||
                    (e.defenderInstanceId == card.instanceId
                            && e.attackerDestroyed
                            && e.attackerController != p.index))
        }) { addPower(c, 2) }
        full()
    },
    card("guji-dinosaur-hunter") {
        action(
            "Deal 2D to a creature. Deal 6D instead if it is a Dinosaur creature or has A on it",
            removal("Deal 2D (6D to a Dinosaur or a creature with A on it) to a creature",
                anyCreatureSides) {
            fun dmg(t: com.aember.analyzer.domain.engine.model.InPlayCard) =
                if (t.has("dinosaur") || t.capturedAmber > 0) 6 else 2
            val enemies = theirs
            val victim = pick("guji-dinosaur-hunter", mine + theirs) {
                enemies.filter { kills(it, dmg(it)) }
                       .maxByOrNull { it.worth }
                       ?: enemies.maxByOrNull { it.worth * dmg(it) }
                    ?: mine.minByOrNull { it.worth }
            } ?: return@removal
            damage(victim, dmg(victim))
        })
        full()
    },
    card("igon-the-green") {
        destroyed(custom(
            "Purge Igon the Green. Return an Igon the Terrible from your discard pile to your hand") {
            // the card is not in the discard pile yet when its Destroyed ability resolves
            c.relocated = true
            g.player(c.ownerIndex).purged.add(c.key)
            log("igon-the-green is purged")
            p.discard.takeCard("igon-the-terrible")?.let {
                p.hand.add(it); log("igon-the-terrible returns to ${p.name}'s hand") }
        })
        full()
    },
    card("igon-the-terrible") {
        play(custom("If Igon the Green has not been purged, destroy Igon the Terrible") {
            if (!p.purged.holdsCard("igon-the-green")) destroy(c)
        })
        fight(custom("Steal 1A") { steal(1) })
        full()
    },
    card("kaloch-stonefather") {
        persistent {
            conditional(StaticEffect(
                StaticEffectKind.ADD_KEYWORD,
                scope = FriendlyCreaturesScope,
                keyword = Keyword.SKIRMISH, amount = 1)) { g, self ->
                    val line = g.player(self.controllerIndex).creatures
                    line.size % 2 == 1 && line.indexOf(self) == line.size / 2
            }
        }
        full()
    },
    card("nogi-smartfist") {
        fight(custom("Draw 2 cards. Discard 2 random cards from your hand") {
            draw(2)
            repeat(2) {
                if (p.hand.isNotEmpty()) {
                    val pick = p.hand[g.rng.nextInt(p.hand.size)]
                    discardFromHand(pick)
                }
            }
        })
        full()
    },
    card("old-boomy") {
        reap(custom(
            "Reveal cards from the top of your deck until you reveal a Brobnar card or choose to stop. " +
                    "Archive each, 2D to Old Boomy for a Brobnar card") {
            var revealed = 0
            // keyteki: after a non-Brobnar card the player may reveal another or stop, with no limit;
            // by default we stop after three
            while (p.library.isNotEmpty() && (revealed == 0 || confirm("old-boomy", revealed < 3))) {
                val top = p.library.removeAt(0)
                revealed++
                p.archives.add(top)
                log("${p.name} reveals and archives $top")
                if (house(top) == House.BROBNAR) { damage(c, 2); break }
            }
        })
        full()
    },
    card("overrun") {
        play(custom(
            "If 3 or more enemy creatures have been destroyed this turn, your opponent loses 2A") {
            if (opp.creaturesDestroyedThisTurn >= 3) lose(opp, 2)
        })
        full()
    },
    card("ragnarok") {
        play(custom(
            "For the remainder of the turn, creatures cannot reap and you gain 1A whenever a " +
                    "friendly creature fights. At the end of the turn, destroy each creature") {
            g.noReapThisTurn = true
            r.resolveInternal(g, p, c, ActivateTurnReaction("ragnarok"))
        })
        // FightUsed also covers a fight cut short by assault or hazardous (keyteki onUseCard)
        reaction("gain 1A whenever a friendly creature fights",
            GainAmber(1), subscription = true) { _, player, _, e ->
            e is FightUsed && e.attackerController == player.index
        }
        reaction("at the end of the turn, destroy each creature",
            custom("Destroy each creature") {
                (mine + theirs).toList().forEach { destroy(it) } }, subscription = true) { _, _, _, e ->
            e is TurnEnded
        }
        full()
    },
    card("shattered-throne") {
        on("After a creature is used to fight, it captures 1A", { _, _, _, e -> e is FightUsed }) {
            val fight = g.currentEvent as? FightUsed ?: return@on
            find(fight.attackerInstanceId)?.let { capture(it, 1) }
        }
        full()
    },
    card("ragwarg") {
        on("After a creature reaps, if it is the first time a creature has reaped this turn, deal 2D to it",
            { _, _, card, e ->
                e is CreatureReaped && card.counters["reaps"].let { (it ?: 0) == 0 }
        }) {
            val reaped = g.currentEvent as? CreatureReaped ?: return@on
            c.counters["reaps"] = 1
            find(reaped.instanceId)?.let { damage(it, 2) }
        }
        on("Reset the reap count at the start of each turn", { _, _, _, e -> e is TurnStarted }) {
            c.counters["reaps"] = 0 }
        full("A reap by the other player counts as well, as in keyteki")
    },
    card("the-big-one") {
        on("After a creature is played, put a fuse counter on The Big One. With 10 or more, " +
                "destroy each creature and artifact", { _, _, card, e ->
            e is CreatureEnteredPlay && e.played && e.instanceId != card.instanceId
        }) {
            val n = (c.counters["fuse"] ?: 0) + 1
            c.counters["fuse"] = n
            log("${c.cardId} has $n fuse counters")
            if (n >= 10) {
                log("${c.cardId} has 10 fuse counters and destroys all creatures and artifacts")
                (mine + theirs).toList().forEach { destroy(it) }
                (p.artifacts + opp.artifacts).toList().forEach { r.destroyArtifact(g, it) }
            }
        }
        full()
    },
    card("the-floor-is-lava") {
        on("At the start of your turn, deal 1D to a friendly creature and 1D to an enemy creature", {
            _, p, _, e -> e is TurnStarted && e.playerIndex == p.index }) {
                // keyteki: the player picks the friendly creature, then the enemy creature.
                if (mine.isNotEmpty())
                    pick("the-floor-is-lava", mine.toList()) {
                        mine.minByOrNull { it.worth } }?.let { damage(it, 1) }
                if (theirs.isNotEmpty())
                    pick("the-floor-is-lava", theirs.toList()) {
                        theirs.maxByOrNull { it.worth } }?.let { damage(it, 1) }
        }
        full()
    },
    card("barn-razing") {
        play(ActivateTurnReaction("barn razing"))
        reaction("your opponent loses 1A each time a friendly creature fights",
            LoseAmberOpponent(1), subscription = true) { _, player, _, e ->
            e is FightUsed && e.attackerController == player.index
        }
        full()
    },
    card("valoocanth") {
        fightReap(removal("Exhaust an enemy creature and each of its neighbors", anyCreatureSides) {
            val target = pick("valoocanth", theirs) {
                theirs.filter { !it.exhausted }.maxByOrNull { it.worth } ?: theirs.maxByOrNull { it.worth }
            } ?: return@removal
            (listOf(target) + neighbors(target)).forEach { it.exhausted = true }
            log("${target.cardId} and its neighbors are exhausted")
        })
        full("The tide is never low in this engine (no card here changes it)")
    },
    card("timequake") {
        play(custom(
            "Shuffle each friendly card in play into your deck. Draw a card for each card shuffled this way") {
            // keyteki: friendly upgrades first, wherever they are; only cards going to our own deck are drawn for.
            var n = 0
            val shuffled = mutableSetOf<Int>()
            (mine + theirs + p.artifacts + opp.artifacts).forEach { host ->
                host.upgrades.filter { it.controllerIndex == p.index }.forEach { upgrade ->
                    host.upgrades.remove(upgrade)
                    g.player(upgrade.ownerIndex).library.add(upgrade.key)
                    shuffled += upgrade.ownerIndex
                    if (upgrade.ownerIndex == p.index) n++
                    log("${upgrade.cardId} is shuffled into ${g.player(upgrade.ownerIndex).name}'s deck")
                    r.announceLeftPlay(g, upgrade)
                }
            }
            mine.toList().forEach {
                remove(it, LeaveDestination.SHUFFLE_INTO_DECK, "is shuffled into the deck")
                if (it !in mine && it.ownerIndex == p.index) n++
            }
            p.artifacts.toList().forEach { artifact ->
                // Cards under it are not in play: they are discarded.
                artifact.beneathCardIds.forEach { p.discard.add(it.substringAfter(':')) }
                artifact.beneathCardIds.clear()
                remove(artifact,
                    LeaveDestination.SHUFFLE_INTO_DECK,
                    "is shuffled into the deck")
                if (artifact !in p.artifacts && artifact.ownerIndex == p.index) n++
            }
            shuffled.forEach { g.player(it).library.shuffle(g.rng) }
            if (n > 0) draw(n)
        })
        full()
    },
    card("the-grim-reaper") {
        hooks { entersReadyIf = { _, player -> player.discard.size >= 10 } }
        reap(removal("Purge an enemy creature and a friendly creature", anyCreatureSides) {
            val enemy = pick("grim-reaper-enemy", theirs) { theirs.maxByOrNull { it.worth } }
            val friend = pick("grim-reaper-friend", mine) {
                mine.filter { it !== c }
                    .minByOrNull { it.worth }
                    ?: mine.minByOrNull { it.worth }
            }
            enemy?.let { remove(it, LeaveDestination.PURGED, "is purged") }
            friend?.let { remove(it, LeaveDestination.PURGED, "is purged") }
        })
        full()
    },
    card("orb-of-wonder") {
        omni(custom("Sacrifice Orb of Wonder. If you do, " +
                "search your deck for a card and add it to your hand. Then shuffle your deck") {
            r.destroyArtifact(g, c)
            val cards = p.library.toList()
            val found = choose(cards) {
                listOfNotNull(cards.maxByOrNull { playValue(it) }?.let { cards.indexOf(it) }) }
                .firstOrNull()
                ?.let { cards.getOrNull(it) }
            if (found != null) {
                p.library.remove(found)
                p.hand.add(found)
                log("${p.name} adds a card from their deck to their hand")
            }
            p.library.shuffle(g.rng)
        })
        full()
    }
)
