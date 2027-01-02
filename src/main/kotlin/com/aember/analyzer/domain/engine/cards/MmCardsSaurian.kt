package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.effects.SpendCapturedAmberOnKeys
import com.aember.analyzer.domain.engine.events.ActionCardPlaying
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.CreatureUsed
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Saurian. */

private fun Ctx.checkState() {
    (g.playBridge ?: r.playBridge)?.checkState(g)
}

private fun techno(): Effect = custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() }

/** "Play: You may exalt it. If you do, deal 3D to a creature." */
private fun exaltToDeal3(cardId: String): Effect = custom("You may exalt this creature. If you do, deal 3D to a creature") {
    mayExalt(theirs.any { kills(it, 3) }) {
        pick(cardId, all) { damageTarget(3) }?.let { damage(it, 3) }
    }
}

/** The friendly creature that loses the least by being exalted: the hardest to destroy. */
private fun Ctx.safest(pool: List<InPlayCard> = mine): InPlayCard? =
    pool.maxByOrNull { it.power - it.damage + it.armor }

/** Each of [holders] captures 1A from [from]; with too little amber for all of them, the player says which do. */
private fun Ctx.captureInTurn(
    purpose: String,
    holders: List<InPlayCard>,
    from: PlayerState,
    best: (List<InPlayCard>) -> InPlayCard?
) {
    val left = holders.toMutableList()
    if (left.size > from.amber) {
        repeat(from.amber) {
            val next = pick(purpose, left) { best(left) } ?: return
            left.remove(next)
            capture(next, 1)
        }
    } else {
        left.forEach { capture(it, 1) }
    }
}

/** Moves [amount] amber from a creature to another one. */
private fun Ctx.moveAmber(from: InPlayCard, to: InPlayCard, amount: Int = 1) {
    val moved = minOf(amount, from.capturedAmber)
    from.capturedAmber -= moved
    to.capturedAmber += moved
    log("$moved amber moves from ${from.cardId} to ${to.cardId}")
}

/**
 * "Move 1A from a creature to another creature", restricted to [pool]. Amber on a creature goes to its opponent when
 * it dies, so by default it moves from ours to their weakest.
 */
private fun inCenter(g: GameState): List<InPlayCard> = standing(g).filter {
    val line = g.player(it.controllerIndex).creatures
    line.size % 2 == 1 && line[line.size / 2] === it
}

private fun Ctx.moveOneAmber(purpose: String, pool: List<InPlayCard>) {
    if (pool.size < 2) return
    val holders = pool.filter { it.capturedAmber > 0 }
    // keyteki lets any creature be picked: one without amber moves nothing
    val from = pick("$purpose-from", pool) {
        holders.firstOrNull { it.controllerIndex == p.index }
            ?: holders.maxByOrNull { it.power - it.damage }
    } ?: return
    if (from.capturedAmber == 0) return
    val rest = pool.filter { it !== from }
    val to = pick("$purpose-to", rest) {
        rest.filter { it.controllerIndex != p.index }.minByOrNull { it.power - it.damage } ?: safest(rest)
    } ?: return
    moveAmber(from, to)
}

internal val mmSaurianCards: List<Pair<String, CardDefinition>> = listOf(
    card("beware-the-ides") {
        play(removal("Deal 23D to a creature in the center of its controller's battleline", anyCreatureSides,
            targets = { _, g, _ -> inCenter(g) }) {
            val centered = inCenter(g)
            pick("beware-the-ides", centered) { damageTarget(23) { it in centered } }?.let { damage(it, 23) }
        })
        full()
    },
    card("blast-from-the-past") {
        play(custom("Exalt a friendly creature. Archive a Saurian creature from your discard pile; deal its power " +
                "as damage to an enemy creature") {
            safest()?.let { pick("blast-exalt", mine) { it } }?.let { exalt(it) }
            val saurians = p.discard.filter { house(it) == House.SAURIAN && data(it)?.type == CardType.CREATURE }
            if (saurians.isEmpty()) return@custom
            val chosen = saurians[chooseIndex(saurians) { saurians.indices.maxBy { data(saurians[it])?.power ?: 0 } }]
            p.discard.remove(chosen)
            p.archives.add(chosen)
            log("${p.name} archives $chosen")
            // the top half of a gigantic creature has no power of its own
            val amount = data(chosen)?.power ?: 0
            if (amount == 0) return@custom
            pick("blast-damage", theirs) { damageTarget(amount) { it.controllerIndex != p.index } }
                ?.let { damage(it, amount) }
        })
        full()
    },
    card("charybdis") {
        on("Each enemy creature gains \"Before Fight: Lose 1A\"", { _, _, card, e ->
            e is FightDeclared && e.attackerController != card.controllerIndex
        }) { lose(opp, 1) }
        full()
    },
    card("citizen-shrix") {
        playReap(custom("Exalt Citizen Shrix. Steal 1A") {
            exalt(c)
            steal(1)
        })
        full()
    },
    card("consul-primus") {
        reap(custom("Move 1A from a creature to another creature") { moveOneAmber("consul-primus", all) })
        full()
    },
    card("cornicen-octavia") {
        action("Action", custom("Capture 2A") { capture(c, 2) })
        full()
    },
    card("crystal-surge") {
        play(custom("Exalt each Mutant creature") { all.filter { it.has("mutant") }.forEach { exalt(it) } })
        full()
    },
    card("curse-of-vanity") {
        play(custom("Exalt a friendly creature and an enemy creature") {
            pick("curse-friendly", mine) { safest() }?.let { exalt(it) }
            pick("curse-enemy", theirs) { theirs.minByOrNull { it.power - it.damage + it.armor } }?.let { exalt(it) }
        })
        full()
    },
    card("dark-centurion") {
        action("Action", custom("Move 1A from a creature to the common supply. If you do, ward that creature") {
            val holders = all.filter { it.capturedAmber > 0 }
            // our own: the amber on it would go to the opponent, and the ward helps us
            val chosen = pick("dark-centurion", all) {
                holders.filter { it.controllerIndex == p.index }.maxByOrNull { it.worth } ?: holders.minByOrNull { it.worth }
            } ?: return@custom
            if (chosen.capturedAmber == 0) return@custom
            chosen.capturedAmber -= 1
            log("1 amber moves from ${chosen.cardId} to the common supply")
            ward(chosen)
        })
        full()
    },
    card("defense-initiative") {
        play(custom("Ward a creature. You may exalt it; if you do, ward each of its neighbors") {
            val chosen = pick("defense-initiative", all) {
                mine.maxByOrNull { neighbors(it).size * 100 + it.worth }
                    ?: theirs.minByOrNull { it.worth }
            } ?: return@custom
            ward(chosen)
            val beside = neighbors(chosen)
            if (!confirm("exalt", chosen.controllerIndex == p.index && beside.any { !it.ward })) return@custom
            exalt(chosen)
            beside.forEach { ward(it) }
        })
        full()
    },
    card("dmo-saurus") {
        play(exaltToDeal3("dmo-saurus"))
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("dreadbone-decimus") {
        val strike = custom("You may exalt Dreadbone Decimus. If you do, destroy a creature with lower power") {
            mayExalt(theirs.any { it.power < c.power }) {
                val weaker = all.filter { it.power < c.power }
                pick("dreadbone-decimus", weaker) { target { it.power < c.power } }?.let { destroy(it) }
            }
        }
        play(strike)
        fight(strike)
        full()
    },
    card("exchange-officer") {
        playFightReap(custom("Use a friendly Star Alliance card") {
            val bridge = g.playBridge ?: r.playBridge ?: return@custom
            val creatures = mine.filter { it !== c && !it.exhausted && it.house == House.STAR_ALLIANCE }
                .filter { bridge.effectUseValue(g, p, it.instanceId, false) != null }
            val artifacts = p.artifacts.filter { it.house == House.STAR_ALLIANCE && r.isUsableArtifact(it) }
            val chosen = pick("exchange-officer", creatures + artifacts) {
                (creatures.map { it to (bridge.effectUseValue(g, p, it.instanceId, false) ?: 0.0) } +
                    artifacts.map { it to r.remoteUseValue(g, p, it) })
                    .maxByOrNull { it.second }?.first
            } ?: return@custom
            if (chosen in p.artifacts) r.useArtifactAsOwn(g, p, chosen)
            else bridge.useByEffect(g, p, chosen.instanceId, false)
        })
        full()
    },
    card("faust-the-great") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_CONTROLLER) { g, self ->
                g.player(self.controllerIndex).creatures.count { it.capturedAmber > 0 }
            }
        }
        play(custom("You may exalt a friendly creature") {
            val fresh = mine.filter { it.capturedAmber == 0 }
            val worthIt = fresh.isNotEmpty() && g.keyTaxExaltDecliner?.invoke(p) != true
            if (mine.isEmpty() || !confirm("exalt", worthIt)) return@custom
            pick("faust-the-great", mine) { safest(fresh) ?: safest() }?.let { exalt(it) }
        })
        full()
    },
    card("forum-of-giants") {
        on("At the start of your turn, the controller of the most powerful creature gains 1A", { _, p, _, e ->
            e is TurnStarted && e.playerIndex == p.index
        }) {
            val creatures = p.creatures + opp.creatures
            val top = creatures.maxOfOrNull { it.power } ?: return@on
            val tied = creatures.filter { it.power == top }
            val chosen = pick("forum-of-giants", tied) {
                tied.firstOrNull { it.controllerIndex == p.index } ?: tied.first()
            } ?: return@on
            gain(1, g.player(chosen.controllerIndex))
        }
        full()
    },
    card("galeatops") {
        hooks { fightDamage = { _, base, _, _ -> minOf(base, 4) } }
        full()
    },
    card("gladiodontus") {
        entersPlayStunned()
        hooks { fightDamage = { _, base, _, _ -> minOf(base, 5) } }
        fightReap(custom("If this is the first time Gladiodontus was used this turn, ready and enrage it") {
            if (c.usedThisTurn != 1 || c !in p.creatures) return@custom
            c.exhausted = false
            log("${c.cardId} is readied")
            enrage(c)
        })
        full()
    },
    card("hedonistic-intent") {
        play(custom("Exalt each flank creature") { all.filter { isFlank(it) }.forEach { exalt(it) } })
        full()
    },
    card("high-priest-torvus") {
        reap(custom("You may exalt High Priest Torvus. If you do, your next action card this turn returns to your " +
                "hand instead of going to the discard pile") {
            val holdsAction = p.hand.any { data(it)?.type == CardType.ACTION }
            mayExalt(holdsAction) {
                val player = p.index
                var next: String? = null
                var done = false
                g.turnScopedReactions += TurnScopedReaction(
                    player, g.turn, { e -> e is ActionCardPlaying && e.playerIndex == player }
                ) { game, _ ->
                    if (!done && next == null) next = (game.currentEvent as? ActionCardPlaying)?.cardId
                }
                g.turnScopedReactions += TurnScopedReaction(
                    player, g.turn, { e -> e is CardPlayed && e.playerIndex == player && e.type == CardType.ACTION }
                ) { game, who ->
                    val played = (game.currentEvent as? CardPlayed)?.cardId
                    if (!done && played != null && played == next) {
                        done = true
                        val at = who.discard.indexOfLast { CardKey.id(it) == played }
                        if (at >= 0) {
                            who.hand.add(who.discard.removeAt(at))
                            game.log("$played returns to ${who.name}'s hand")
                        }
                    }
                }
            }
        })
        full()
    },
    card("humble") {
        play(custom("Exhaust a creature. If you do, move 3A from it to the common supply") {
            val awake = all.filter { !it.exhausted }
            // keyteki lets an exhausted creature be picked: then nothing happens
            val chosen = pick("humble", all) {
                // amber on our creatures goes to the opponent when they die
                mine.filter { !it.exhausted && it.capturedAmber > 0 }.maxByOrNull { it.capturedAmber }
                    ?: theirs.filter { !it.exhausted }.minByOrNull { it.capturedAmber * 100 - it.worth }
                    ?: awake.minByOrNull { it.worth }
            } ?: return@custom
            if (chosen.exhausted) return@custom
            chosen.exhausted = true
            val moved = minOf(3, chosen.capturedAmber)
            chosen.capturedAmber -= moved
            log("${chosen.cardId} is exhausted and $moved amber moves from it to the common supply")
        })
        full()
    },
    card("legion-s-march") {
        play(custom("For the remainder of the turn, after you use a Dinosaur creature, deal 1D to each " +
                "non-Dinosaur creature") {
            val player = p.index
            val resolver = r
            val source = c
            g.turnScopedReactions += TurnScopedReaction(
                player, g.turn, { e -> e is CreatureUsed && e.playerIndex == player }
            ) { game, who ->
                Ctx(resolver, game, who, source).run {
                    val used = (game.currentEvent as? CreatureUsed)?.cardId ?: return@run
                    if (data(used)?.traits?.none { it.equals("dinosaur", true) } != false) return@run
                    (mine + theirs).filter { !it.has("dinosaur") }.forEach { damage(it, 1) }
                    checkState()
                }
            }
        })
        full()
    },
    card("lyco-saurus") {
        play(exaltToDeal3("lyco-saurus"))
        full()
    },
    card("monument-to-faust") {
        action("Action", custom("Keys cost +1A on your opponent's next turn, or +2A with Faust the Great in your " +
                "discard pile") {
            val extra = if (p.discard.holdsCard("faust-the-great")) 2 else 1
            opp.keyCostNextTurnBonus += extra
            log("Keys cost +$extra for ${opp.name} next turn")
        })
        full()
    },
    card("monument-to-ludo") {
        action("Action", custom("Move 1A from a creature to the common supply, or 2A with Praefectus Ludo in your " +
                "discard pile") {
            val holders = all.filter { it.capturedAmber > 0 }
            val chosen = pick("monument-to-ludo", holders) {
                holders.filter { it.controllerIndex == p.index }.maxByOrNull { it.capturedAmber }
                    ?: holders.minByOrNull { it.capturedAmber }
            } ?: return@custom
            val moved = minOf(if (p.discard.holdsCard("praefectus-ludo")) 2 else 1, chosen.capturedAmber)
            chosen.capturedAmber -= moved
            log("$moved amber moves from ${chosen.cardId} to the common supply")
        })
        full()
    },
    card("monument-to-octavia") {
        action("Action", custom("A friendly creature captures 1A, or 2A with Cornicen Octavia in your discard pile") {
            pick("monument-to-octavia", mine) { safest() }
                ?.let { capture(it, if (p.discard.holdsCard("cornicen-octavia")) 2 else 1) }
        })
        full()
    },
    card("monument-to-primus") {
        action("Action", custom("Move 1A between friendly creatures (between any creatures with Consul Primus in " +
                "your discard pile)") {
            val anyone = p.discard.holdsCard("consul-primus")
            moveOneAmber("monument-to-primus", if (anyone) all else mine)
        })
        full()
    },
    card("monument-to-shrix") {
        hooks { staticBehaviors = listOf(SpendCapturedAmberOnKeys) }
        action("Action", custom("Move 1A from your pool (any pool with Citizen Shrix in your discard pile) to " +
                "Monument to Shrix") {
            var from = p
            if (p.discard.holdsCard("citizen-shrix") && opp.amber > 0) {
                if (chooseIndex(listOf("mine", "opponent")) { 1 } == 1) from = opp
            }
            if (from.amber <= 0) return@custom
            from.amber -= 1
            c.capturedAmber += 1
            log("1 amber moves from ${from.name}'s pool to ${c.cardId}")
        })
        full()
    },
    card("nerotaurus") {
        fight(custom("Enemy creatures cannot reap during your opponent's next turn") { opp.cannotReapNextTurn = true })
        reap(custom("Enemy creatures cannot fight during your opponent's next turn") { opp.cannotFightNextTurn = true })
        full()
    },
    card("optio-gorkus") {
        hooks {
            // keyteki grants the neighbors "Destroyed: move each A on this creature to a neighboring Optio Gorkus"
            neighborDestroyed = { _, g, _, optio, destroyed ->
                if (destroyed.capturedAmber > 0) {
                    // between two Optio Gorkus, one is chosen
                    val line = g.player(destroyed.controllerIndex).creatures
                    val at = line.indexOf(destroyed)
                    val both = if (at < 0) emptyList() else
                        listOfNotNull(line.getOrNull(at - 1), line.getOrNull(at + 1)).filter { it.cardId == optio.cardId }
                    val keeper = both.takeIf { it.size == 2 }
                        ?.let { g.creaturePicker?.invoke(optio.cardId, "optio-gorkus", it) } ?: optio
                    keeper.capturedAmber += destroyed.capturedAmber
                    g.log("${destroyed.capturedAmber} amber moves from ${destroyed.cardId} to ${keeper.cardId}")
                    destroyed.capturedAmber = 0
                }
            }
        }
        full()
    },
    card("patronage") {
        play(custom("Move half the A on a creature to your pool (rounding up) and the rest to your opponent's") {
            val holders = all.filter { it.capturedAmber > 0 }
            val chosen = pick("patronage", all) {
                holders.filter { it.controllerIndex == p.index }.maxByOrNull { it.capturedAmber }
                    ?: holders.minByOrNull { it.capturedAmber }
            } ?: return@custom
            val held = chosen.capturedAmber
            chosen.capturedAmber = 0
            gain((held + 1) / 2)
            gain(held / 2, opp)
        })
        full()
    },
    card("sacro-saurus") {
        play(exaltToDeal3("sacro-saurus"))
        full()
    },
    card("sagittarii-s-gaze") {
        play(custom("Exalt a damaged creature") {
            val hurt = all.filter { it.damage > 0 }
            pick("sagittarii-s-gaze", hurt) {
                theirs.filter { it.damage > 0 }.minByOrNull { it.power - it.damage } ?: safest(hurt)
            }?.let { exalt(it) }
        })
        full()
    },
    card("scylla") {
        on("Each enemy creature gains \"Reap: Deal 4D to this creature\"", { g, _, card, e ->
            e is CreatureReaped && g.players.any { who ->
                who.index != card.controllerIndex && who.creatures.any { it.instanceId == e.instanceId }
            }
        }) {
            val reaper = (g.currentEvent as? CreatureReaped)?.let { find(it.instanceId) } ?: return@on
            damage(reaper, 4)
        }
        full()
    },
    card("senator-quintina") {
        on("After a creature reaps, exalt it", { _, _, _, e -> e is CreatureReaped }) {
            val reaper = (g.currentEvent as? CreatureReaped)?.let { find(it.instanceId) } ?: return@on
            exalt(reaper)
        }
        full()
    },
    card("siren-horn") {
        on("This creature gains \"Before Fight: Move 1A from this creature to the creature it fights\"",
            { _, _, card, e -> e is FightDeclared && e.attackerInstanceId == card.hostId }) {
            val declared = g.currentEvent as? FightDeclared ?: return@on
            val wearer = find(declared.attackerInstanceId) ?: return@on
            val fought = find(declared.defenderInstanceId) ?: return@on
            if (wearer.capturedAmber > 0) moveAmber(wearer, fought)
        }
        full()
    },
    card("spoils-of-battle") {
        play(custom("A friendly creature captures 1A. Each creature with A on it captures 1A from its opponent") {
            pick("spoils-of-battle", mine) { mine.filter { it.capturedAmber == 0 }.let { safest(it) } ?: safest() }
                ?.let { capture(it, 1) }
            captureInTurn("spoils-of-battle", p.creatures.filter { it.capturedAmber > 0 }, opp) { safest(it) }
            // amber on their creatures comes back to us when they die: by default the weakest ones take it
            captureInTurn("spoils-of-battle", opp.creatures.filter { it.capturedAmber > 0 }, p) { pool ->
                pool.minByOrNull { it.power - it.damage + it.armor }
            }
        })
        full()
    },
    card("techno-saurus") {
        play(exaltToDeal3("techno-saurus"))
        reap(techno())
        full()
    },
    card("umbra-saurus") {
        play(exaltToDeal3("umbra-saurus"))
        full()
    },
    card("xeno-saurus") {
        play(exaltToDeal3("xeno-saurus"))
        fight(custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") { lookTopThree() })
        full()
    }
)
