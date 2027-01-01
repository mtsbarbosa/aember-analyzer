package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.AmberStolen
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

internal val wcUntamedCards: List<Pair<String, CardDefinition>> = listOf(
    card("bramble-lynx") {
        hooks { entersReadyIf = { _, player -> player.reapedThisTurn } }
        full()
    },
    card("imprinted-murmook") {
        persistent { modifyKeyCost(-1, PayerScope.CONTROLLER) }
        full()
    },
    card("unsuspecting-prey") {
        play(removal("Deal 2D to up to 3 undamaged creatures", anyCreatureSides) {
            val undamaged = (mine + theirs).filter { it.damage == 0 }
            val greedy = theirs.filter { it.damage == 0 }
                .sortedByDescending { (if (kills(it, 2)) 100 else 0) + it.worth }
                .take(3)
            // keyteki: up to 3 undamaged creatures, any side (a scripted empty answer picks none)
            choose(undamaged.map { it.cardId }) { greedy.map { undamaged.indexOf(it) } }
                .filter { it in undamaged.indices }.distinct().take(3).map { undamaged[it] }
                .forEach { damage(it, 2) }
        })
        full()
    },
    card("cauldron-boil") {
        play(removal(
            "Deal damage to each creature equal to the damage on it",
            { g, p ->
                RemovalSides(
                    g.opponent(p).creatures.any { it.damage > 0 },
                    p.creatures.any { it.damage > 0 }) },
            { g, _ ->
                g.players
                    .flatMap { it.creatures }
                    .filter { it.damage > 0 } }
        ) {
            (p.creatures + opp.creatures)
                .filter { it.damage > 0 }
                .toList()
                .forEach { damage(it, it.damage) }
        })
        full()
    },
    card("fangtooth-cavern") {
        on("At the end of your turn, destroy the least powerful creature", {
            _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            val pool = mine + theirs
            val least = pool.minOfOrNull { it.power } ?: return@on
            val ties = pool.filter { it.power == least }
            // keyteki `mostStat`: the player chooses among the tied creatures of either side.
            pick("fangtooth-cavern", ties) {
                ties.firstOrNull { it.controllerIndex != p.index }
                    ?: ties.first() }
            ?.let { destroy(it) }
        }
        full()
    },
    card("ghosthawk") {
        play(custom("You may reap with each neighboring creature, one at a time") {
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            // keyteki `eachNeighbor`: the player picks the first neighbor (or none),
            // then the one on the other side reaps too.
            val line = p.creatures
            val at = line.indexOf(c)
            val left = line.getOrNull(at - 1)
            val right = line.getOrNull(at + 1)
            val options = listOfNotNull(left, right)
            if (options.isEmpty() || !confirm("ghosthawk", true)) return@custom
            val first = pick("ghosthawk", options) { options.first() } ?: return@custom
            val firstWasLeft = first === left
            val otherSide = if (firstWasLeft) right else left
            bridge.reapWith(g, p, first.instanceId)
            // the other side as it is now (Ghosthawk may have left play; then the neighbor it had)
            val now = p.creatures.indexOf(c)
            val second =
                if (now >= 0) p.creatures.getOrNull(if (firstWasLeft) now + 1 else now - 1)
                else otherSide?.takeIf { it in p.creatures }
            if (second != null && second !== first)
                bridge.reapWith(g, p, second.instanceId)
        })
        full()
    },
    card("harmonia") {
        on("After you play a creature, " +
                "if there are more enemy creatures than friendly creatures, gain 1A", { _, p, _, e ->
            e is CreatureEnteredPlay && e.played && e.playerIndex == p.index
        }) { if (p.creatures.size < opp.creatures.size) gain(1) }
        full()
    },
    card("kangaphant") {
        on("Each creature gains Reap: Destroy this creature", {
            _, _, _, e -> e is CreatureReaped }) {
            val reaped = g.currentEvent as? CreatureReaped ?: return@on
            find(reaped.instanceId)?.let { destroy(it) }
        }
        full()
    },
    card("mab-the-mad") {
        reap(custom("Shuffle Mab the Mad into your deck") {
            remove(c, LeaveDestination.SHUFFLE_INTO_DECK,
                "is shuffled into its owner's deck") })
        full()
    },
    card("molephin") {
        on("After A is stolen from you, deal 1D to each enemy creature for each A stolen", {
            _, p, _, e -> e is AmberStolen && e.victimIndex == p.index }) {
            val stolen = g.currentEvent as? AmberStolen ?: return@on
            theirs.toList().forEach { damage(it, stolen.amount) }
        }
        full()
    },
    card("musthic-murmook") {
        persistent { modifyKeyCost(1, PayerScope.ANY) }
        play(removal("Deal 4D to a creature", anyCreatureSides) {
            val enemies = theirs
            pick("musthic-murmook", all) {
                enemies
                    .filter { kills(it, 4) }
                    .maxByOrNull { it.worth }
                    ?: enemies.maxByOrNull { it.worth }
                    ?: mine.filter { it !== c }.minByOrNull { it.worth } ?: c }
            ?.let { damage(it, 4) }
        })
        full()
    },
    card("unnatural-selection") {
        val others = { g: GameState, p: PlayerState ->
            val own = p.creatures.sortedByDescending { it.worth }.take(3)
            val enemy = g.opponent(p).creatures.sortedBy { it.worth }.take(3)
            (p.creatures + g.opponent(p).creatures).filter { it !in own && it !in enemy && !it.ward }
        }
        play(removal(
            "Choose 3 friendly creatures and 3 enemy creatures. Destroy each other creature",
            anyCreatureSides, others) {
            // keyteki prompts only when a side has more than 3 creatures (otherwise they are all chosen)
            fun kept(side: List<InPlayCard>, default: List<InPlayCard>): List<InPlayCard> =
                if (side.size <= 3) side
                else choose(side.map { it.cardId }) { default.map { side.indexOf(it) } }
                    .filter { it in side.indices }.distinct().take(3).map { side[it] }
            val own = mine.toList()
            val enemy = theirs.toList()
            val keepOwn = kept(own, own.sortedByDescending { it.worth }.take(3))
            val keepEnemy = kept(enemy, enemy.sortedBy { it.worth }.take(3))
            (own + enemy).filter { it !in keepOwn && it !in keepEnemy }.forEach { destroy(it) }
        })
        full()
    },
    card("vineapple-tree") {
        persistent { modifyKeyCostDynamic(PayerScope.ANY) { _, self -> self.counters["growth"] ?: 0 } }
        action("Put a growth counter on Vineapple Tree",
            custom("Put a growth counter on Vineapple Tree") {
            c.counters["growth"] = (c.counters["growth"] ?: 0) + 1
            log("${c.cardId} gets a growth counter (${c.counters["growth"]})")
        })
        on("After a player forges a key, remove each growth counter", {
            _, _, _, e -> e is KeyForged }) {
            c.counters.remove("growth") }
        full()
    },
    card("deepwood-druid") {
        playReap(custom("Fully heal a neighboring creature") {
            val options = neighbors(c).toList()
            pick("deepwood-druid", options) {
                options.filter { it.damage > 0 }.maxByOrNull { it.damage } }?.let {
                    it.damage = 0
                    log("${it.cardId} is fully healed")
            }
        })
        full()
    },
    card("eldest-bear") {
        beforeFight(custom("While in the center of your battleline: gain 2A") {
            if (inCenter()) gain(2) })
        full()
    },
    card("instrument-of-silence") {
        persistent { addKeyword(Keyword.SKIRMISH, 1, HostCreatureScope) }
        on("This creature gains Fight: Gain 1A", { _, _, card, e ->
            e is FightResolved && card.hostId == e.attackerInstanceId && !e.attackerDestroyed
        }) { gain(1) }
        full()
    },
    card("low-dawn") {
        play(custom("If there are 3 or more Untamed creatures in your discard pile, gain 2A. " +
                "Shuffle each Untamed creature from your discard pile into your deck") {
            val untamed = p.discard.filter { id ->
                data(id)
                    ?.let { it.type == CardType.CREATURE && house(id) == House.UNTAMED } == true }
            if (untamed.size >= 3) gain(2)
            untamed.forEach {
                p.discard.remove(it); p.library.add(it) }
            if (untamed.isNotEmpty()) {
                p.library.shuffle(g.rng)
                log("${untamed.size} Untamed creatures are shuffled into ${p.name}'s deck")
            }
        })
        full()
    },
    card("song-of-the-wild") {
        play(custom("For the remainder of the turn, each friendly creature gains Reap: Gain 1A") {
            p.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_REAPS] =
                (p.turnTriggerAmber[TurnTrigger.FRIENDLY_CREATURE_REAPS] ?: 0) + 1
        })
        full()
    },
    card("the-fittest") {
        play(custom("Give each friendly creature a +1 power counter") {
            mine.forEach { addPower(it, 1) } })
        full()
    },
    card("creed-of-nature") {
        omni(custom("Sacrifice Creed of Nature. Choose a creature: " +
                "it gains skirmish and assault X (its power) this turn") {
            r.destroyArtifact(g, c)
            // keyteki: "if you do, choose a creature" (any side)
            val pick = pick("creed-of-nature", all) {
                mine.filter { !it.exhausted }
                    .maxByOrNull { it.power }
                    ?: mine.maxByOrNull { it.power } ?: theirs.minByOrNull { it.worth } }
            pick?.let {
                it.grantedKeywordsThisTurn["skirmish"] = 1
                it.grantedKeywordsThisTurn["assault"] = it.power
                log("${it.cardId} gains skirmish and assault ${it.power} this turn")
            }
        })
        full()
    },
    card("giant-gnawbill") {
        on("After a player chooses an active house, that player destroys an artifact of that house", {
            _, _, _, e -> e is HouseChosen }) {
            val chosen = g.currentEvent as? HouseChosen ?: return@on
            val chooser = g.player(chosen.playerIndex)
            val other = g.player(1 - chosen.playerIndex)
            // keyteki: the player who chose picks any artifact of that house, either side
            // (the opponent's first by default)
            val options = other.artifacts.filter { house(it.cardId, other) == chosen.house } +
                chooser.artifacts.filter { house(it.cardId, chooser) == chosen.house }
            if (options.isEmpty()) return@on
            val picked =
                choose(options.map { it.cardId }) { listOf(0) }
                    .firstOrNull()
                    ?.let { options.getOrNull(it) }
                    ?: options.first()
            r.destroyArtifact(g, picked)
        }
        full()
    },
    card("moor-wolf") {
        play(custom("Ready each other Wolf creature") {
            all.filter { it !== c && it.has("wolf") }.forEach {
                it.exhausted = false; log("${it.cardId} is readied") }
        })
        full()
    },
    card("nepeta-gigantica") {
        fun stunnable(t: InPlayCard) = !t.stun && (t.power >= 5 || t.has("giant"))
        action("Stun a creature with power 5 or higher, or stun a Giant creature",
            removal("Stun a creature with power 5 or higher or a Giant", { g, p ->
            RemovalSides(g.opponent(p).creatures.any { stunnable(it) },
                p.creatures.any { stunnable(it) })
        }) {
            // either side (keyteki): with only our own to choose, one of ours is stunned
            val options = (mine + theirs).filter { stunnable(it) }
            pick("nepeta-gigantica", options) {
                theirs.filter { stunnable(it) }.maxByOrNull { it.worth } ?: options.minByOrNull { it.worth }
            }?.let {
                it.stun = true
                log("${it.cardId} is stunned")
            }
        })
        full()
    },
    card("toad") {
        restrictions { selfCannotReap() }
        full()
    },
    card("wild-spirit") {
        grantsReap = true
        on("This creature gains Reap: Capture 1A", {
            _, _, card, e -> e is CreatureReaped && card.hostId == e.instanceId }) {
            host?.let { capture(it, 1) }
        }
        full()
    },
    card("xenos-bloodshadow") { full() }
)
