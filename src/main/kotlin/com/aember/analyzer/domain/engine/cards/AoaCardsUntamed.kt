package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.LeftOfSelfScope
import com.aember.analyzer.domain.engine.effects.RightOfSelfScope
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

private fun Ctx.returnBestFromDiscard() {
    val options = p.discard.filter { CardKey.id(it) != c.cardId }
    val chosen = g.recoverChooser?.invoke(p, options.distinct())?.takeIf { it in options }
        ?: options.maxByOrNull {
            (if (house(it) == p.activeHouse) 100 else 0) + playValue(it) } ?: return
    p.discard.remove(chosen)
    p.hand.add(chosen)
    log("${p.name} returns $chosen from the discard pile to hand")
}

/** "Only deals N damage when fighting", then an optional Fight ability on top. */
private fun CardDefinition.limitFightDamage(limit: Int) = hooks {
    fightDamage = { _, base, _, _ -> minOf(base, limit) } }

internal val aoaUntamedCards: List<Pair<String, CardDefinition>> = listOf(
    card("gravid-cycle") {
        play(custom("Return a card from your discard pile to hand") { returnBestFromDiscard() })
        full()
    },
    card("glimmer") {
        play(custom("Return a card from your discard pile to hand") { returnBestFromDiscard() })
        full()
    },
    card("persistence-hunting") {
        play(custom("Exhaust each enemy creature of a house") {
            val house =
                theirs
                    .filter { !it.exhausted }
                    .groupingBy { it.house }
                    .eachCount()
                    .maxByOrNull { it.value }?.key ?: return@custom
            theirs.filter { it.house == house }.forEach {
                it.exhausted = true
                log("${it.cardId} is exhausted")
            }
        })
        full()
    },
    card("punctuated-equilibrium") {
        play(custom("Each player discards their hand and refills it") {
            listOf(p, opp).forEach { player ->
                player.hand.toList().forEach { discardFromHand(it, player) } }
            val library = r.library ?: return@custom
            listOf(p, opp).forEach { TurnPhases.drawPhase(g, library, it) }
        })
        full()
    },
    card("quicksand") {
        play(wipe("Destroy the most powerful creature of each player with no ready Untamed creature") {
            g, p ->
            // The controller's creature goes first.
            listOf(p, g.opponent(p)).map { it.creatures }
                .filter { line -> line.none { !it.exhausted && it.house == House.UNTAMED } }
                .mapNotNull { line -> line.maxByOrNull { it.power } }
        })
        full()
    },
    card("soldiers-to-flowers") {
        play(custom("Purge Untamed creatures from each discard pile; owners gain 1A each") {
            listOf(p, opp).forEach { player ->
                val flowers = player.discard.filter {
                    data(it)?.type == CardType.CREATURE && house(it, player) == House.UNTAMED }
                flowers.forEach {
                    player.discard.remove(it)
                    player.purged.add(it)
                }
                gain(flowers.size, player)
            }
        })
        full()
    },
    card("song-of-spring") {
        play(custom("Shuffle friendly Untamed creatures from hand, discard pile or battleline into the deck") {
            fun untamedCreature(cardId: String) =
                data(cardId)?.type == CardType.CREATURE && house(cardId) == House.UNTAMED
            val inHand = p.hand.filter(::untamedCreature)
            val inPlay = mine.filter { it.house == House.UNTAMED }
            val inDiscard = p.discard.filter(::untamedCreature)
            val options = inHand + inPlay.map { it.cardId } + inDiscard
            // Any number: by default only the discard pile, which costs neither a card in hand nor a creature.
            val picked = choose(options) { options.indices.drop(inHand.size + inPlay.size) }.toSet()
            if (picked.isEmpty()) return@custom
            var shuffled = 0
            picked.sorted().forEach { at ->
                when {
                    at < inHand.size ->
                        if (p.hand.remove(inHand[at])) { p.library.add(inHand[at]); shuffled++ }
                    at < inHand.size + inPlay.size -> {
                        remove(inPlay[at - inHand.size],
                            LeaveDestination.SHUFFLE_INTO_DECK, "is shuffled into the deck")
                        shuffled++
                    }
                    at < options.size ->
                        if (p.discard.remove(options[at])) { p.library.add(options[at]); shuffled++ }
                }
            }
            p.library.shuffle(g.rng)
            log("${p.name} shuffles $shuffled Untamed creature(s) into the deck")
        })
        full()
    },
    card("they-re-everywhere") {
        play(custom("2D to enemy flank creatures, 1D to the others") {
            theirs.map {
                it to if (isFlank(it)) 2 else 1 }
                .forEach { (creature, amount) -> damage(creature, amount) }
        })
        full()
    },
    card("heart-of-the-forest") {
        hooks { forbidsForge = { g, _, payer -> payer.keys > g.opponent(payer).keys } }
        full()
    },
    card("niffle-grounds") {
        action("A creature loses taunt and elusive this turn",
            custom("Strip taunt and elusive") {
                val chosen =
                    theirs
                        .filter { (it.keywords["taunt"] ?: 0) > 0 || (it.keywords["elusive"] ?: 0) > 0 }
                        .maxByOrNull { it.worth }
                    ?: return@custom
            chosen.removedKeywordsThisTurn.addAll(listOf("taunt", "elusive"))
            log("${chosen.cardId} loses taunt and elusive")
        })
        full()
    },
    card("shard-of-life") {
        action("Shuffle a discard card into your deck per friendly Shard",
            custom("Shuffle per Shard") {
                val chosen = p.discard.sortedByDescending { playValue(it) }.take(shardCount())
                if (chosen.isEmpty()) return@custom
                chosen.forEach { p.discard.remove(it) }
                p.library.addAll(chosen)
                p.library.shuffle(g.rng)
                log("${p.name} shuffles ${chosen.size} card(s) from the discard pile into the deck")
        })
        full()
    },
    card("bumblebird") {
        play(custom("Two +1 power counters on each other friendly Untamed creature") {
            mine.filter { it !== c && it.house == House.UNTAMED }.forEach { addPower(it, 2) }
        })
        full()
    },
    card("dharna") {
        play(custom("Gain 1A per damaged friendly creature") {
            gain(mine.count { it.damage > 0 }) })
        reap(custom("Heal 2 from a friendly creature") {
            val chosen = mine.filter { it.damage > 0 }.maxByOrNull { it.damage } ?: return@custom
            chosen.damage = (chosen.damage - 2).coerceAtLeast(0)
            log("${chosen.cardId} heals 2")
        })
        full()
    },
    card("duskwitch") {
        hooks {
            entersReady = true
            grantsEntersReady = {
                self, controller, type -> type == CardType.CREATURE && self.controllerIndex == controller.index }
        }
        full()
    },
    card("fanghouse") { full("Keywords only (assault, hazardous)") },
    card("grovekeeper") {
        on("At the end of your turn, a +1 power counter on each neighbor",
            { _, p, _, e -> e is TurnEnded && e.playerIndex == p.index }) {
            neighbors(c).forEach { addPower(it, 1) } }
        full()
    },
    card("knoxx") {
        persistent {
            modifyPower(SelfScope) { g, self ->
                val line = g.player(self.controllerIndex).creatures
                val at = line.indexOfFirst { it.instanceId == self.instanceId }
                3 * listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).size
            }
        }
        full()
    },
    card("marmo-swarm") {
        persistent { modifyPower(SelfScope) { g, self -> g.player(self.controllerIndex).amber } }
        full()
    },
    card("mberspine-mongrel") {
        on("Gain 1A after the opponent reaps",
            { _, p, _, e -> e is CreatureReaped && e.playerIndex != p.index }) { gain(1) }
        full()
    },
    card("panpaca-anga") {
        persistent { modifyPower(2, RightOfSelfScope) }
        full()
    },
    card("panpaca-jaga") {
        persistent { addKeyword(Keyword.SKIRMISH, 1, LeftOfSelfScope) }
        full()
    },
    card("po-s-pixies") {
        hooks { paysFromSupply = true }
        full()
    },
    card("roxador") {
        limitFightDamage(2)
        on("Fight: stun the attacked creature", { _, _, card, e ->
            e is FightResolved && e.attackerInstanceId == card.instanceId
                    && !e.attackerDestroyed && !e.defenderDestroyed
        }) {
            find((g.currentEvent as FightResolved).defenderInstanceId)?.let {
                it.stun = true
                log("${it.cardId} is stunned")
            }
        }
        full()
    },
    card("rustgnawer") {
        fight(custom("Destroy an artifact and gain its A bonus") {
            val chosen = opp.artifacts.maxByOrNull { data(it.key)?.amber ?: 0 }
                ?: p.artifacts.minByOrNull { if (it.exhausted) 0 else 1 }
                ?: return@custom
            val bonus = data(chosen.key)?.amber ?: 0
            r.destroyArtifact(g, chosen)
            gain(bonus)
        })
        full()
    },
    card("tantadlin") {
        limitFightDamage(2)
        fight(custom("Discard a random card from the opponent's archives") {
            if (opp.archives.isEmpty()) return@custom
            val cardId = opp.archives.removeAt(g.rng.nextInt(opp.archives.size))
            // A creature they abducted from us goes to our discard pile.
            val owner = if (opp.abductedCardIds.remove(cardId)) p else opp
            owner.discard.add(cardId)
            log("$cardId is discarded from ${opp.name}'s archives")
        })
        full()
    },
    card("camouflage") {
        restrictions { selfOnlyAttackedFromFlank() }
        full()
    },
    card("earthbind") {
        hooks { targetsEnemyCreatures = true }
        restrictions { selfCannotUseWhile { _, controller, _ -> controller.discardedHousesThisTurn.isEmpty() } }
        full()
    },
    card("way-of-the-porcupine") {
        persistent { addKeyword(Keyword.HAZARDOUS, 3, HostCreatureScope) }
        full()
    }
)
