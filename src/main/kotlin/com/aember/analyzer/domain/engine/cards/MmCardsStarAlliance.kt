package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.events.EventBus
import com.aember.analyzer.domain.engine.events.UpgradeAttached
import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.events.CardPlayed
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.CreatureUsed
import com.aember.analyzer.domain.engine.events.FightDeclared
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.events.TurnEnded
import com.aember.analyzer.domain.engine.events.TurnStarted
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.TypedNonHousePlay
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Mass Mutation, Star Alliance. */

private fun xeno(): Effect = custom("Look at the top 3 cards of your deck: 1 into your hand, 1 on the bottom") {
    lookTopThree()
}

private fun techno(): Effect = custom("Discard a card from your hand. If you do, draw a card") { discardThenDraw() }

/** Matter Maker: its controller may play upgrades of any house this turn. */
private fun Ctx.allowUpgrades() {
    val active = p.activeHouse ?: return
    if (p.typedNonHousePlays.any { it.source == c.instanceId }) return
    val self = c
    val owner = p
    p.typedNonHousePlays += TypedNonHousePlay(
        active, setOf(CardType.UPGRADE), left = Int.MAX_VALUE, source = self.instanceId,
        live = { self in owner.artifacts }
    )
}

/** "This creature gains, 'Fight/Reap: ...'" on an upgrade. */
private fun CardDefinition.grantsHostReap(notes: String, run: Ctx.() -> Unit) {
    grantsReap = true
    on("$notes (reap)", { _, _, card, e -> e is CreatureReaped && card.hostId == e.instanceId }, run)
}

private fun CardDefinition.grantsHostFight(notes: String, run: Ctx.() -> Unit) {
    on("$notes (fight)", { _, _, card, e ->
        e is FightResolved && card.hostId == e.attackerInstanceId && !e.attackerDestroyed
    }, run)
}

internal val mmStarAllianceCards: List<Pair<String, CardDefinition>> = listOf(
    card("ambassador-liu") {
        action("Action", custom("Discard a card from your hand. Dis or Shadows: steal 1A. Logos or Untamed: gain " +
                "2A. Sanctum or Saurian: capture 3A") {
            if (p.hand.isEmpty()) return@custom
            fun value(cardId: String): Int = when (house(cardId)) {
                House.DIS, House.SHADOWS -> if (opp.amber > 0) 6 else 0
                House.LOGOS, House.UNTAMED -> 6
                House.SANCTUM, House.SAURIAN -> 2 * minOf(3, opp.amber)
                else -> 0
            }
            val hand = p.hand.toList()
            val cardId = hand[chooseIndex(hand) { hand.indices.maxBy { value(hand[it]) * 4 - playValue(hand[it]) } }]
            val discarded = house(cardId)
            discardFromHand(cardId)
            when (discarded) {
                House.DIS, House.SHADOWS -> steal(1)
                House.LOGOS, House.UNTAMED -> gain(2)
                House.SANCTUM, House.SAURIAN -> capture(c, 3)
                else -> Unit
            }
        })
        full()
    },
    card("ant1-10ny") {
        play(custom("Capture all of your opponent's A") { capture(c, opp.amber) })
        on("At the end of your turn, move 1A from ANT1-10NY to your opponent's pool", { g, p, card, e ->
            e is TurnEnded && g.activePlayerIndex == p.index && card.capturedAmber > 0
        }) {
            c.capturedAmber -= 1
            gain(1, opp)
        }
        full()
    },
    card("armory-officer-nel") {
        on("After an upgrade enters play, draw a card", { _, _, _, e ->
            e is CardPlayed && e.type == CardType.UPGRADE
        }) { draw(1) }
        full()
    },
    card("away-team") {
        destroyed(custom("Put each upgrade on Away Team into its owner's archives") {
            c.upgrades.toList().forEach { upgrade ->
                c.upgrades.remove(upgrade)
                g.player(upgrade.ownerIndex).archives.add(upgrade.key)
                log("${upgrade.cardId} is archived")
                r.announceLeftPlay(g, upgrade)
            }
        })
        full()
    },
    card("blast-shielding") {
        persistent { modifyArmor(2, HostCreatureScope) }
        on("After this creature is used, you may attach Blast Shielding to one of its neighbors", { _, _, card, e ->
            e is CreatureUsed && card.hostId == e.instanceId
        }) {
            val wearer = host ?: return@on
            val beside = neighbors(wearer)
            if (beside.isEmpty()) return@on
            val better = beside.filter { it.controllerIndex == p.index && it.worth > wearer.worth }
            if (!confirm("blast-shielding", better.isNotEmpty())) return@on
            val next = pick("blast-shielding", beside) { better.maxByOrNull { it.worth } ?: beside.first() } ?: return@on
            wearer.upgrades.remove(c)
            c.hostId = next.instanceId
            next.upgrades.add(c)
            log("${c.cardId} is attached to ${next.cardId}")
            r.library?.let { EventBus.emit(it, g, UpgradeAttached(p.index, next.instanceId)) }
        }
        full()
    },
    card("crewman-jrg") {
        action("Action", stealing("If Crewman Jörg has no Star Alliance neighbors, steal 1A",
            { _, p ->
                // any of ours without a Star Alliance neighbor
                val line = p.creatures
                val alone = line.indices.any { i ->
                    line[i].cardId == "crewman-jrg" &&
                        listOfNotNull(line.getOrNull(i - 1), line.getOrNull(i + 1)).none { it.house == House.STAR_ALLIANCE }
                }
                if (alone) 1 else 0
            }) {
            if (neighbors(c).none { it.house == House.STAR_ALLIANCE }) steal(1)
        })
        full()
    },
    card("dino-alien") {
        play(custom("You may exalt Dino-Alien. If you do, deal 3D to a creature") {
            mayExalt(theirs.any { kills(it, 3) }) {
                pick("dino-alien", all) { damageTarget(3) }?.let { damage(it, 3) }
            }
        })
        fight(xeno())
        full()
    },
    card("dmo-alien") {
        fight(xeno())
        destroyed(custom("Steal 1A") { steal(1) })
        full()
    },
    card("hadron-collision") {
        play(removal("Remove a ward from a creature and deal 3D to it, not preventable by armor", anyCreatureSides) {
            val target = pick("hadron-collision", all) {
                theirs.filter { it.damage + 3 >= it.power }.maxByOrNull { it.worth + if (it.ward) 2 else 0 }
                    ?: damageTarget(3)
            } ?: return@removal
            target.ward = false
            damage(target, 3, ignoreArmor = true)
        })
        full()
    },
    card("hapless-cadet") {
        destroyed(custom("Your opponent loses 3A") { lose(opp, 3) })
        full()
    },
    card("hayden-oswin") {
        reap(custom("Gain 1A for each upgrade on Hayden Oswin") { gain(c.upgrades.size) })
        full()
    },
    card("hold-the-line") {
        play(custom("Draw cards equal to the number of enemy creatures over friendly ones") {
            draw(opp.creatures.size - p.creatures.size)
        })
        full()
    },
    card("jon-cargo") {
        reap(custom("Discard the top card of your deck and reveal your hand; archive each card that shares a house " +
                "with the discarded card") {
            val top = p.library.removeFirstOrNull() ?: return@custom
            p.discard.add(top)
            log("${p.name} discards $top and reveals their hand: ${p.hand.joinToString()}")
            val shared = house(top)
            p.hand.filter { house(it) == shared }.forEach { archiveFromHand(it) }
        })
        full()
    },
    card("kartanoo") {
        reap(custom("Use an artifact controlled by any player as if it were yours") {
            val ready = (p.artifacts + opp.artifacts).filter { r.isUsableArtifact(it) }
            val chosen = pick("kartanoo", ready) { ready.maxByOrNull { r.remoteUseValue(g, p, it) } } ?: return@custom
            r.useArtifactAsOwn(g, p, chosen)
        })
        full()
    },
    card("lyco-alien") {
        fight(xeno())
        full()
    },
    card("matter-maker") {
        on("You may play upgrades as if they were in the active house", { g, p, _, e ->
            g.activePlayerIndex == p.index &&
                ((e is HouseChosen && e.playerIndex == p.index) ||
                    (e is CardPlayed && e.playerIndex == p.index && e.cardId == "matter-maker"))
        }) { allowUpgrades() }
        full()
    },
    card("mutagenesis-researcher") { full("Keywords only (Enhance)") },
    card("new-frontiers") {
        play(custom("Choose a house. Reveal the top 3 cards of your deck: archive those of that house, discard the rest") {
            if (p.library.isEmpty()) return@custom
            val houses = p.deck.houses.distinct()
            // not by looking at the top cards: the house with the most cards left in the deck
            val named = houses[chooseIndex(houses.map { it.name }) {
                houses.indices.maxBy { i -> p.library.count { house(it) == houses[i] } }
            }]
            val top = p.library.take(3)
            repeat(top.size) { p.library.removeAt(0) }
            top.forEach { cardId ->
                if (house(cardId) == named) {
                    p.archives.add(cardId)
                    log("${p.name} archives $cardId")
                } else {
                    p.discard.add(cardId)
                    log("${p.name} discards $cardId from their deck")
                }
            }
        })
        full()
    },
    card("observ-u-max") {
        val capture: Ctx.() -> Unit = { host?.let { capture(it, 1) } }
        grantsHostReap("This creature gains Fight/Reap: Capture 1A", capture)
        grantsHostFight("This creature gains Fight/Reap: Capture 1A", capture)
        full()
    },
    card("particle-sweep") {
        play(removal("Deal 2D to a creature; destroy it instead if it is a Mutant", anyCreatureSides) {
            val target = pick("particle-sweep", all) {
                theirs.filter { it.has("mutant") }.maxByOrNull { it.worth } ?: damageTarget(2)
            } ?: return@removal
            if (target.has("mutant")) destroy(target) else damage(target, 2)
        })
        full()
    },
    card("sacro-alien") {
        fight(xeno())
        full()
    },
    card("scout-pete") {
        playFightReap(custom("Look at the top card of your deck. You may discard it") {
            val top = p.library.firstOrNull() ?: return@custom
            // by default a card we would not be keen to play goes
            if (!confirm("scout-pete", playValue(top) < 5)) return@custom
            p.library.removeAt(0)
            p.discard.add(top)
            log("${p.name} discards $top from their deck")
        })
        full()
    },
    card("securi-droid") {
        asUpgrade { persistent { addKeyword(Keyword.TAUNT, 1, HostCreatureScope) } }
        full("May be played as an upgrade: the host gains taunt")
    },
    card("stealthster") {
        asUpgrade { persistent { addKeyword(Keyword.ELUSIVE, 1, HostCreatureScope) } }
        full("May be played as an upgrade: the host gains elusive")
    },
    card("subdue") {
        play(removal("Deal 1D to a creature and stun it", anyCreatureSides) {
            val target = pick("subdue", all) {
                theirs.filter { kills(it, 1) }.maxByOrNull { it.worth }
                    ?: theirs.filter { !it.stun }.maxByOrNull { it.worth }
                    ?: damageTarget(1)
            } ?: return@removal
            damage(target, 1)
            target.stun = true
            log("${target.cardId} is stunned")
        })
        full()
    },
    card("subject-kirby") {
        playFightReap(custom("You may play a non-Star Alliance creature this turn") {
            p.typedNonHousePlays += TypedNonHousePlay(House.STAR_ALLIANCE, setOf(CardType.CREATURE))
        })
        full()
    },
    card("survey") {
        play(custom("Look at the top 2 cards of your deck. Discard 1 of them") {
            val top = p.library.take(2)
            if (top.isEmpty()) return@custom
            val gone = chooseIndex(top) { top.indices.minBy { playValue(top[it]) } }
            p.discard.add(p.library.removeAt(gone))
            log("${p.name} discards ${top[gone]} from their deck")
        })
        full()
    },
    card("techno-alien") {
        fight(xeno())
        reap(techno())
        full()
    },
    card("teleporter-chief-tink") {
        action("Action", custom("Swap with another friendly creature in the battleline. You may use it this turn") {
            val others = mine.filter { it !== c }
            val other: InPlayCard = pick("tink", others) {
                others.filter { !it.exhausted }.maxByOrNull { it.worth } ?: others.maxByOrNull { it.worth }
            } ?: return@custom
            val from = p.creatures.indexOf(c)
            val to = p.creatures.indexOf(other)
            if (from < 0 || to < 0) return@custom
            p.creatures[from] = other
            p.creatures[to] = c
            p.mayUseCardIdsThisTurn.add(other.instanceId)
            log("${c.cardId} swaps places with ${other.cardId}")
        })
        full()
    },
    card("umbra-alien") {
        fight(xeno())
        full()
    },
    card("z-force-agent-14") {
        fight(custom("Gain 1A for each upgrade on Z-Force Agent 14") { gain(c.upgrades.size) })
        full()
    },
    card("z-particle-tracker") {
        grantsHostFight("This creature gains Fight: Search your deck for an upgrade and put it into your hand") {
            val upgrades = p.library.filter { data(it)?.type == CardType.UPGRADE }
            if (upgrades.isNotEmpty()) {
                val found = upgrades[chooseIndex(upgrades) { upgrades.indices.maxBy { playValue(upgrades[it]) } }]
                p.library.remove(found)
                p.hand.add(found)
                log("${p.name} takes $found from their deck into their hand")
            }
            p.library.shuffle(g.rng)
        }
        full()
    },
    card("z-ray-blaster") {
        persistent { modifyPower(3, HostCreatureScope) }
        on("This creature gains \"Before Fight: Deal 3D to each neighbor of the creature it fights\"",
            { _, _, card, e -> e is FightDeclared && e.attackerInstanceId == card.hostId }) {
            val declared = g.currentEvent as? FightDeclared ?: return@on
            val fought = find(declared.defenderInstanceId) ?: return@on
            neighbors(fought).forEach { damage(it, 3) }
        }
        full()
    },
    card("z-wave-emitter") {
        on("At the start of your turn, ward this creature", { g, _, card, e ->
            e is TurnStarted && g.players.any { who ->
                who.index == e.playerIndex && who.creatures.any { it.instanceId == card.hostId }
            }
        }) { host?.let { ward(it) } }
        full()
    }
)
