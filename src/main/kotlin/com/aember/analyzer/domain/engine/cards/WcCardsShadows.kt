package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.model.takeCard
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.KeyForged
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Worlds Collide Shadows cards, batch B7. */

private fun centeredShadows(g: GameState, card: InPlayCard): Boolean {
    val line = g.player(card.controllerIndex).creatures
    return line.size % 2 == 1 && line.indexOf(card) == line.size / 2
}

/** Creatures of a house that has three or more creatures in play. */
private fun crowded(g: GameState): List<InPlayCard> {
    val all = g.players.flatMap { it.creatures }
    val counts = all.groupingBy { it.house }.eachCount()
    return all.filter { (counts[it.house] ?: 0) >= 3 }
}

private fun flanks(g: GameState): List<InPlayCard> =
    g.players
        .flatMap { listOfNotNull(it.creatures.firstOrNull(), it.creatures.lastOrNull()) }
        .distinctBy { it.instanceId }

/** "Deal 1D to a creature. If this damage destroys that creature, ...": an enemy that dies first. */
private fun Ctx.pingForKill(onKill: Ctx.() -> Unit) {
    val enemies = theirs
    val pick = pick("ping", all) {
        enemies.filter { kills(it, 1) }.maxByOrNull { it.worth }
            ?: enemies.maxByOrNull { it.worth } ?: mine.minByOrNull { it.worth }
    } ?: return
    if (damageDestroys(pick, 1)) onKill()
}

private fun plant(id: String, house: House): Pair<String, CardDefinition> = card(id) {
    on("After a player chooses ${house.name} as their active house, gain 1A", {
        _, _, _, e -> e is HouseChosen && e.house == house }) { gain(1) }
    full()
}

internal val wcShadowsCards: List<Pair<String, CardDefinition>> = listOf(
    card("hock") {
        play(removal("Destroy an artifact. If you do, gain 1A", {
            g, p -> RemovalSides(
            g.opponent(p).artifacts.isNotEmpty(),
            p.artifacts.isNotEmpty()) }) {
            val art = opp.artifacts.firstOrNull() ?: p.artifacts.firstOrNull() ?: return@removal
            r.destroyArtifact(g, art)
            gain(1)
        })
        full()
    },
    card("inky-gloom") {
        play(custom("Your opponent cannot use creatures to reap on their next turn") {
            opp.cannotReapNextTurn = true
            log("${opp.name} cannot reap on their next turn")
        })
        full()
    },
    card("trust-no-one") {
        play(custom(
            "Steal 1A. If there are no friendly creatures in play, " +
                    "steal 1A for each house among enemy creatures (max 3)") {
            steal(
                if (p.creatures.isNotEmpty()) 1
                else minOf(3, housesAmong(opp.creatures).size))
        })
        full()
    },
    card("hit-and-run") {
        play(removal(
            "Deal 2D to a creature. Return a friendly creature to your hand", anyCreatureSides) {
            val enemies = theirs
            val hit = pick("hit-and-run", all) {
                enemies
                    .filter { kills(it, 2) }
                    .maxByOrNull { it.worth }
                    ?: enemies.maxByOrNull { it.worth }
                    ?: mine.minByOrNull { it.worth }
            }
            hit?.let { damage(it, 2) }
            val back = pick("hit-and-run-return", mine) {
                g.bounceChooser
                    ?.invoke(p, mine)
                    ?.takeIf { it in mine }
                    ?: mine.maxByOrNull { it.damage }
                           ?.takeIf { it.damage > 0 }
                    ?: mine.minByOrNull { it.worth }
            }
            back?.let { bounce(it) }
        })
        full()
    },
    card("a-vinda") {
        reap(removal("Deal 1D to a creature. " +
                "If this damage destroys it, your opponent discards a random card", anyCreatureSides) {
            pingForKill {
                if (opp.hand.isNotEmpty())
                    discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp) }
        })
        full()
    },
    card("j-vinda") {
        reap(removal("Deal 1D to a creature. If this damage destroys it, steal 1A", anyCreatureSides) {
            pingForKill { steal(1) }
        })
        full()
    },
    card("subtle-chain") {
        play(custom("Your opponent discards a random card from their hand") {
            if (opp.hand.isNotEmpty())
                discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp)
        })
        full()
    },
    card("chain-gang") {
        on("After you play Subtle Chain, ready Chain Gang", {
            _, p, _, e -> e is CardPlayed && e.playerIndex == p.index && e.cardId == "subtle-chain" }) {
            c.exhausted = false
            log("${c.cardId} is readied")
        }
        action("Steal 1A. Shuffle a Subtle Chain from your discard pile into your deck",
            custom("Steal 1A; shuffle a Subtle Chain from the discard pile into the deck") {
            steal(1)
            p.discard.takeCard("subtle-chain")?.let { chain ->
                p.library.add(g.rng.nextInt(p.library.size + 1), chain)
                log("subtle-chain is shuffled into ${p.name}'s deck")
            }
        })
        full()
    },
    card("fidgit") {
        reap(custom(
            "Discard a random card from your opponent's archives or the top card of their deck. " +
                    "If it is an action, play it as if it were yours") {
            if (opp.archives.isEmpty() && opp.library.isEmpty()) return@custom
            val fromArchives = confirm("fidgit-archives", opp.archives.isNotEmpty())
            val id = when {
                fromArchives && opp.archives.isNotEmpty() ->
                    opp.archives.removeAt(g.rng.nextInt(opp.archives.size))
                !fromArchives && opp.library.isNotEmpty() -> opp.library.removeAt(0)
                else -> return@custom
            }
            log("$id is discarded from ${opp.name}'s ${if (fromArchives) "archives" else "deck"}")
            // A creature the opponent abducted from us goes back to our hand instead of their discard pile.
            if (fromArchives && opp.abductedCardIds.remove(id)) p.hand.add(id)
            else if (data(id)?.type == CardType.ACTION) playNow(id, opp)
            else opp.discard.add(id)
        })
        full()
    },
    card("hugger-mugger") {
        play(custom("Capture 1A. Then, if your opponent has more forged keys than you, steal 1A") {
            capture(c, 1)
            if (opp.keys > p.keys) steal(1)
        })
        full()
    },
    card("breaker-hill") {
        hooks {
            grantsActions = { g, source, target ->
                if (target !== source
                    && target.controllerIndex == source.controllerIndex
                    && target in neighborsInLine(g, source)) {
                    listOf("Steal 1A" to StealAmber(1))
                } else emptyList()
            }
        }
        full()
    },
    card("keyforgery") {
        hooks {
            interceptsForge = { r, g, source, payer ->
                if (source.controllerIndex == payer.index) false
                else {
                    val owner = g.player(source.controllerIndex)
                    val houses = owner.deck.houses
                    val revealed =
                        if (owner.hand.isEmpty()) null
                        else owner.hand[g.rng.nextInt(owner.hand.size)]
                    if (revealed == null || houses.isEmpty()) false
                    else {
                        // keyteki: any house may be named (naming one outside the deck always loses the artifact)
                        val named = g.keyforgeryChooser?.invoke(payer, owner)
                            ?: houses[g.rng.nextInt(houses.size)]
                        val actual =
                            r.library
                                ?.cardData(revealed, owner.deck)
                                ?.house
                        g.log("${payer.name} names $named; ${owner.name} reveals $revealed")
                        if (actual != named) {
                            g.log("keyforgery destroys itself and the forge is skipped")
                            r.destroyArtifact(g, source)
                            true
                        } else false
                    }
                }
            }
        }
        full()
    },
    card("kymoor-eclipse") {
        play(removal("Shuffle each flank creature into its owner's deck", anyCreatureSides) {
            flanks(g).forEach { remove(it, LeaveDestination.SHUFFLE_INTO_DECK,
                "is shuffled into its owner's deck") }
        })
        full()
    },
    card("spike-trap") {
        omni(removal(
            "Sacrifice Spike Trap. If you do, deal 3D to each flank creature", anyCreatureSides) {
            r.destroyArtifact(g, c)
            flanks(g).forEach { damage(it, 3) }
        })
        full()
    },
    card("into-the-night") {
        play(custom("Until the start of your next turn, non-Shadows creatures cannot be used to fight") {
            g.noNonShadowsFightUntilTurnOf = p.index
        })
        full()
    },
    plant("logos-plant", House.LOGOS),
    plant("dis-plant", House.DIS),
    plant("brobnar-plant", House.BROBNAR),
    plant("saurian-plant", House.SAURIAN),
    plant("star-alliance-plant", House.STAR_ALLIANCE),
    plant("untamed-plant", House.UNTAMED),
    card("mug") {
        play(removal("Move 1A from a creature to your pool. " +
                "Deal 2D to that creature", anyCreatureSides) {
            val pool = mine + theirs
            val withAmber = pool.filter { it.capturedAmber > 0 }
            val pick = pick("mug", pool) {
                withAmber.filter { it.controllerIndex != p.index }.maxByOrNull { it.capturedAmber }
                    ?: theirs.filter { kills(it, 2) }
                        .maxByOrNull { it.worth }?: theirs.maxByOrNull { it.worth }
                    ?: withAmber.maxByOrNull { it.capturedAmber } ?: mine.minByOrNull { it.worth }
            } ?: return@removal
            if (pick.capturedAmber > 0) {
                pick.capturedAmber -= 1
                gain(1)
                log("1 amber moves from ${pick.cardId} to ${p.name}'s pool")
            }
            damage(pick, 2)
        })
        full()
    },
    card("no-safety-in-numbers") {
        play(removal(
            "Deal 3D to each creature that belongs to a house with 3 or more creatures in play", {
                g, p ->
                    val victims = crowded(g)
                    RemovalSides(
                        victims.any { it.controllerIndex != p.index },
                        victims.any { it.controllerIndex == p.index })
        }) { crowded(g).toList().forEach { damage(it, 3) } })
        full()
    },
    card("symon") {
        on("Fight: put the creature Symon fights on top of its owner's deck", { _, _, card, e ->
            e is FightResolved && e.attackerInstanceId == card.instanceId && !e.defenderDestroyed
        }) {
            val fight = g.currentEvent as? FightResolved ?: return@on
            find(fight.defenderInstanceId)?.let {
                remove(it, LeaveDestination.TOP_OF_DECK,
                    "is put on top of its owner's deck") }
        }
        full()
    },
    card("the-quiet-anvil") {
        persistent { modifyKeyCost(-2, PayerScope.ANY) }
        on("After a player forges a key, destroy The Quiet Anvil", {
            _, _, _, e -> e is KeyForged }) { r.destroyArtifact(g, c) }
        full()
    },
    card("whisper") {
        action("Lose 1A. If you do, destroy a creature", removal(
            "Lose 1A. If you do, destroy a creature", anyCreatureSides) {
            if (p.amber < 1) return@removal
            val pick = pick("whisper", mine + theirs) {
                theirs
                    .maxByOrNull { it.worth }
                    ?: mine.minByOrNull { it.worth } } ?: return@removal
            lose(p, 1)
            destroy(pick)
        })
        full()
    },
    card("weasand") {
        on("After a player forges a key, gain 2A", {
            _, _, _, e -> e is KeyForged }) { gain(2) }
        restrictions { selfDestructIf { g, _, card -> EffectRegistry.isFlank(g, card) } }
        full()
    },
    card("finch-cloak") {
        fightReap(custom("If you have less A than your opponent, steal 1A. " +
                "Otherwise, each player gains 1A") {
            if (p.amber < opp.amber) steal(1) else { gain(1); gain(1, opp) }
        })
        full()
    },
    card("gambling-den") {
        on("At the start of each player's turn, " +
                "that player may name a house and reveal the top card of their deck", {
                    _, _, _, e -> e is TurnStarted }) {
            val who = g.player((g.currentEvent as? TurnStarted)?.playerIndex ?: return@on)
            val top = who.library.firstOrNull() ?: return@on
            val counts = who.library
                .groupingBy { r.library?.cardData(it, who.deck)?.house }
                .eachCount()
            val best = counts.maxByOrNull { it.value } ?: return@on
            // A person only gambles when the named house is more likely than not (they know what is left in their deck).
            if (!confirm("gambling-den", best.value * 2 > who.library.size)) return@on
            val houses = House.entries.toList()
            val named = houses.getOrNull(choose(houses.map { it.name }) {
                listOf(houses.indexOf(best.key)) }
                .firstOrNull() ?: -1) ?: return@on
            val hit = r.library?.cardData(top, who.deck)?.house == named
            log("${who.name} names $named and reveals $top")
            if (hit) gain(2, who) else lose(who, 2)
        }
        full()
    },
    card("manchego") {
        play(custom("If you have 5 or fewer cards in your deck, steal 2A") {
            if (p.library.size <= 5) steal(2) })
        fightReap(custom("You may shuffle Manchego into your deck") {
            if (confirm("manchego", p.library.size <= 4))
                remove(c, LeaveDestination.SHUFFLE_INTO_DECK, "is shuffled into its owner's deck")
        })
        full()
    },
    card("the-shadow-council") {
        hooks {
            grantsActions = { g, source, target ->
                if (target === source && centeredShadows(g, source))
                    listOf("Steal 2A" to StealAmber(2)) else emptyList()
            }
        }
        full()
    }
)

private fun neighborsInLine(g: GameState, card: InPlayCard): List<InPlayCard> {
    val line = g.player(card.controllerIndex).creatures
    val i = line.indexOf(card)
    return listOfNotNull(line.getOrNull(i - 1), line.getOrNull(i + 1))
}
