package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.model.spendWard
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.events.CardDiscarded
import com.aember.analyzer.domain.engine.events.CreatureEnteredPlay
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.model.House

/** Worlds Collide Dis cards, batch B5. */

/** "Destroy a [trait] creature": mandatory when one is in play, an enemy one first. */
private fun destroyTrait(trait: String): Effect = removal("Destroy a $trait creature", anyCreatureSides) {
    val pool = (mine + theirs).filter { it.has(trait) }
    pick("bane", pool) {
        pool.filter { it.controllerIndex != p.index }
            .maxByOrNull { it.worth }
            ?: pool.minByOrNull { it.worth } }
        ?.let { destroy(it) }
}

private fun Ctx.keyCostPlus3() {
    opp.keyCostNextTurnBonus += 3
    log("Keys cost 3 more during ${opp.name}'s next turn")
}

internal val wcDisCards: List<Pair<String, CardDefinition>> = listOf(
    card("the-evil-eye") {
        play(custom("Keys cost +3A during your opponent's next turn") { keyCostPlus3() })
        full()
    },
    card("infurnace") {
        play(custom(
            "Purge up to 2 cards from a discard pile. Your opponent loses A equal to their total Æmber bonus") {
            fun bonus(id: String) = data(id)?.amber ?: 0
            // keyteki asks which pile ("Mine" / "Opponent's"), then up to 2 cards of it.
            val plan = g.infurnaceChooser?.invoke(p)
            val theirsPile =
                plan?.first ?: confirm("infurnace-opponent-pile", opp.discard.size >= p.discard.size)
            val owner = if (theirsPile) opp else p
            val pile = owner.discard
            val options = pile.toList()
            val picks = if (plan != null) {
                val left = pile.toMutableList()
                plan.second.take(2).filter { left.remove(it) }
            } else choose(options) { options.indices.sortedByDescending { bonus(options[it]) }.take(2) }
                .distinct().filter { it in options.indices }.take(2).map { options[it] }
            var lost = 0
            picks.forEach { if (pile.remove(it)) {
                owner.purged.add(it); lost += bonus(it); log("$it is purged from a discard pile") } }
            if (lost > 0) lose(opp, lost)
        })
        full()
    },
    card("festering-touch") {
        play(removal(
            "Choose up to 2 creatures. Deal 1D to each (3D if it was already damaged)", anyCreatureSides) {
            theirs.sortedByDescending { it.worth }
                  .take(2)
                  .forEach { damage(it, if (it.damage > 0) 3 else 1) }
        })
        full()
    },
    card("buzzle") {
        val purgeNeighbor = custom("You may purge one of Buzzle's neighbors. If you do, ready Buzzle") {
            val ours = neighbors(c).filter { it.controllerIndex == p.index }
            val victim =
                ours.filter { it.house != House.DIS || it.worth < c.worth }.minByOrNull { it.worth }
            // "You may": declined, nothing happens.
            val take = victim != null && victim.worth < c.worth
            val purged =
                if (!confirm("buzzle-purge", take)) null
                else pick("buzzle", ours) { victim }
            if (purged != null && purged.ward) {
                // The ward is used up instead of the purge, so there is nothing to ready for.
                purged.spendWard()
                log("${purged.cardId}'s ward prevents it being purged")
            } else if (purged != null) {
                remove(purged, LeaveDestination.PURGED, "is purged")
                c.exhausted = false
                log("${c.cardId} is readied")
            }
        }
        play(purgeNeighbor)
        fight(purgeNeighbor)
        full()
    },
    card("e-e-on-the-fringes") {
        on("After you discard a Dis card from your hand during your turn, " +
                "you may purge a Dis card from a discard pile. If you do, steal 1A", { g, p, _, e ->
            e is CardDiscarded && e.playerIndex == p.index && g.activePlayerIndex == p.index && e.house == House.DIS
        }) {
            // "You may purge a Dis card from a discard pile": options are the Dis cards of both piles, theirs first.
            val options =
                opp.discard
                    .filter { house(it, p) == House.DIS }
                    .map { it to opp } + p.discard.filter { house(it, p) == House.DIS }.map { it to p }
            if (options.isEmpty()) return@on
            val chosen = choose(options.map { it.first }) {
                listOf(0) }.firstOrNull()?.let { options.getOrNull(it) } ?: return@on
            chosen.second.discard.remove(chosen.first); chosen.second.purged.add(chosen.first)
            log("${chosen.first} is purged from a discard pile")
            steal(1)
        }
        full()
    },
    card("impspector") {
        destroyed(custom("Purge a random card from your opponent's hand") {
            if (opp.hand.isNotEmpty()) {
                val id = opp.hand.removeAt(g.rng.nextInt(opp.hand.size))
                opp.purged.add(id)
                log("$id is purged from ${opp.name}'s hand")
            }
        })
        full()
    },
    card("malison") {
        fight(custom("You may move an enemy creature anywhere in its battleline. " +
                "If it is on a flank, it captures 1A from its own side") {
            val target = pick("malison", theirs) {
                theirs.filter { it.capturedAmber == 0 }
                      .maxByOrNull { it.worth }
                      ?: theirs.maxByOrNull { it.worth } }
                ?: return@custom
            moveInLine(target, 0)
            if (isFlank(target)) capture(target, 1, opp)
        })
        full()
    },
    card("obsidian-forge") {
        action("Sacrifice any number of friendly creatures. Then you may forge a key at +6A, " +
                "reduced by 1A for each creature sacrificed",
            custom("Sacrifice friendly creatures to forge a key at +6A. " +
                    "If you do, destroy Obsidian Forge") {
            val cost = com.aember.analyzer.domain.engine.ForgeRules.keyCost(r.library!!, g, p)
            val victims = mine.sortedBy { it.worth }
            // keyteki lets the player pick any number of friendly creatures, then asks whether to forge.
            val options = mine.map { it.cardId }
            val chosen = choose(options) {
                var k = 0
                while (p.amber < cost + 6 - k && k < victims.size) k++
                if (p.amber < cost + 6 - k) emptyList() else victims.take(k).map { v -> mine.indexOf(v) }
            }.distinct().filter { it in options.indices }.map { mine[it] }
            val destroyed = chosen.toList()
            // The creatures are gone (and their Destroyed reactions, Soul Snatcher's amber, have paid) before the forge.
            (g.playBridge ?: r.playBridge)
                ?.destroyNow(g, destroyed)
                ?: destroyed.forEach { destroy(it) }
            if (!confirm("forge", true)) return@custom
            val before = p.keys
            r.resolveInternal(g, p, c,
                ForgeKey(extraCost = 6 - destroyed.size))
            if (p.keys > before) r.destroyArtifact(g, c)
        })
        full()
    },
    card("snag") {
        on("Fight: your opponent must choose the house of " +
                "the creature Snag fights as their active house on their next turn", { _, _, card, e ->
            // keyteki's fight(): only when Snag survives the fight.
            e is FightResolved && e.attackerInstanceId == card.instanceId && !e.attackerDestroyed
        }) {
            val fight = g.currentEvent as? FightResolved ?: return@on
            val houses = fight.defenderHouses.ifEmpty {
                setOfNotNull(house(fight.defenderCardId, g.player(fight.defenderOwner))) }
            if (houses.isEmpty()) return@on
            opp.forcedHousesNextTurn = houses
            log("${opp.name} must choose ${houses.joinToString("/")} next turn")
        }
        full()
    },
    card("etaromme") {
        reap(removal(
            "Destroy a creature of the house with the most creatures in play", anyCreatureSides) {
            val counts = (mine + theirs).groupingBy { it.house }.eachCount()
            val top = counts.values.maxOrNull() ?: return@removal
            val pool = (mine + theirs).filter { counts[it.house] == top }
            pick("etaromme", pool) {
                pool.filter { it.controllerIndex != p.index }
                    .maxByOrNull { it.worth }
                    ?: pool.minByOrNull { it.worth } }
                ?.let { destroy(it) }
        })
        full()
    },
    card("gleeful-mayhem") {
        play(removal("For each house, deal 5D to a creature of that house", anyCreatureSides) {
            (mine + theirs).groupBy { it.house }.values.forEach { group ->
                val enemies = group.filter { it.controllerIndex != p.index }
                val pick = pick("gleeful-mayhem", group) {
                    enemies.filter { kills(it, 5) }
                           .maxByOrNull { it.worth }
                           ?: enemies.maxByOrNull { it.worth }
                           ?: group.minByOrNull { it.worth }
                }
                pick?.let { damage(it, 5) }
            }
        })
        full()
    },
    card("harbinger-of-doom") {
        destroyed(custom("Destroy each creature") {
            (mine + theirs)
                .filter { it !== c }
                .toList()
                .forEach { destroy(it) } })
        full()
    },
    card("rotgrub") {
        play(custom("Your opponent loses 1A") { lose(opp, 1) })
        reap(custom("Archive Rotgrub") {
            remove(c, LeaveDestination.ARCHIVES, "is archived") })
        full()
    },
    card("lilithal") {
        fightReap(custom("Capture 1A") { capture(c, 1) })
        full()
    },
    card("borr-nit") {
        reap(custom("Reveal the top 5 cards of a player's deck. " +
                "Purge a card revealed this way. Shuffle the other revealed cards into that deck") { borrNit() })
        full()
    },
    card("borr-nit-s-touch") {
        play(custom("Reveal the top 5 cards of a player's deck. " +
                "Purge a card revealed this way. Shuffle the other revealed cards into that deck") { borrNit() })
        full()
    },
    card("dendrix") {
        fight(custom("Your opponent discards a random card from their hand") {
            if (opp.hand.isNotEmpty())
                discardFromHand(opp.hand[g.rng.nextInt(opp.hand.size)], opp)
        })
        full()
    },
    card("lesser-oxtet") {
        play(custom("Purge each card in your hand") {
            p.hand
                .toList()
                .forEach {
                    p.hand.remove(it); p.purged.add(it) }; log("${p.name} purges their hand") })
        reap(custom("Keys cost +3A during your opponent's next turn") { keyCostPlus3() })
        full()
    },
    card("lord-invidius") {
        reap(custom(
            "While in the center: take control of an enemy flank creature and exhaust it; " +
                    "it is a Dis creature under your control") {
            if (!inCenter()) return@custom
            val flanks = theirs.filter { isFlank(it) }
            val flank = pick("lord-invidius", flanks) {
                flanks.maxByOrNull { it.worth } } ?: return@custom
            opp.creatures.remove(flank)
            flank.controllerIndex = p.index
            if (confirm("flank-right", true))
                p.creatures.add(flank)
            else
                p.creatures.add(0, flank)
            log("${p.name} takes control of ${flank.cardId} with ${c.cardId}")
            flank.exhausted = true
            // While under this player's control it belongs to Dis; the house goes back
            // when control does (keyteki lasting effect).
            flank.houseWhileControlled = House.DIS
            flank.houseControllerIndex = p.index
            flank.house = House.DIS
            log("${flank.cardId} is exhausted and is a Dis creature")
        })
        full("The creature that is taken is the best enemy flank creature; it stays a Dis creature")
    },
    card("harvest-time") {
        play(custom("Choose a trait. Purge each card with that trait. " +
                "Each player gains 1A per card they controlled that was purged") {
            val inPlay = (p.cardsInPlay() + opp.cardsInPlay())
            val traits = inPlay.flatMap { it.traits }.toSet()
            fun score(t: String) =
                inPlay
                    .filter { t in it.traits }
                    .sumOf { if (it.controllerIndex == p.index) -1 - it.worth
                             else 1 + it.worth }
            val greedy = traits.maxByOrNull { score(it) } ?: return@custom
            val named = traits.toList()
            val best =
                choose(named) { listOf(named.indexOf(greedy)) }
                    .firstOrNull()
                    ?.let { named.getOrNull(it) } ?: greedy
            val purge = inPlay.filter { best in it.traits }
            purge.forEach {
                if (it.type == com.aember.analyzer.domain.model.CardType.CREATURE)
                    remove(it, LeaveDestination.PURGED, "is purged")
                else {
                    g.player(it.controllerIndex)
                     .artifacts
                     .remove(it)
                    g.player(it.ownerIndex)
                     .purged
                     .add(it.cardId)
                    log("${it.cardId} is purged")
                }
            }
            // a warded card stays (the ward is spent) and pays nothing
            val gone = purge.filter { card ->
                g.players.none { card in it.creatures || card in it.artifacts } }
            gain(gone.count { it.controllerIndex == p.index }, p)
            gain(gone.count { it.controllerIndex != p.index }, opp)
        })
        full()
    },
    card("noname") {
        persistent { modifyPower(SelfScope) { g, _ -> g.players.sumOf { it.purged.size } } }
        playFightReap(custom("Purge a card in a discard pile") {
            // either discard pile; by default the opponent's best card
            val options = opp.discard.map { opp to it } + p.discard.map { p to it }
            if (options.isEmpty()) return@custom
            val (owner, id) = choose(options.map { it.second }) {
                val best =
                    (if (opp.discard.isNotEmpty()) opp else p).discard.maxByOrNull { playValue(it) }
                listOf(options.indexOfFirst { it.second == best })
            }.firstOrNull()?.let { options.getOrNull(it) } ?: return@custom
            owner.discard.remove(id); owner.purged.add(id)
            log("$id is purged from a discard pile")
        })
        full()
    },
    card("beasts--bane") { play(destroyTrait("beast")); full() },
    card("demons--bane") { play(destroyTrait("demon")); full() },
    card("dinosaurs--bane") { play(destroyTrait("dinosaur")); full() },
    card("scientists--bane") { play(destroyTrait("scientist")); full() },
    card("thieves--bane") { play(destroyTrait("thief")); full() },
    card("dexus") {
        on("After your opponent plays a creature on their right flank, they lose 1A", { g, p, _, e ->
            e is CreatureEnteredPlay
                    && e.played
                    && e.playerIndex != p.index
                    && g.player(e.playerIndex).creatures.lastOrNull()?.instanceId == e.instanceId
        }) { lose(opp, 1) }
        full()
    },
    card("sinestra") {
        on("After your opponent plays a creature on their left flank, they lose 1A", { g, p, _, e ->
            e is CreatureEnteredPlay
                    && e.played
                    && e.playerIndex != p.index
                    && g.player(e.playerIndex).creatures.firstOrNull()?.instanceId == e.instanceId
        }) { lose(opp, 1) }
        full()
    },
    card("snag-s-mirror") {
        on("After a player chooses an active house, " +
                "their opponent cannot choose the same house on their next turn", {
                    _, _, _, e -> e is HouseChosen }) {
            val chosen = g.currentEvent as? HouseChosen ?: return@on
            val other = g.player(1 - chosen.playerIndex)
            other.deniedHousesNextTurn += chosen.house
            log("${other.name} cannot choose ${chosen.house} on their next turn")
        }
        full()
    },
    card("snaglet") {
        action("Choose a house. " +
                "If your opponent chooses that house as their active house on their next turn, steal 2A",
            custom("Choose a house; if the opponent chooses it next turn, steal 2A") {
            val guess =
                (opp.hand.mapNotNull { house(it, opp) } + opp.deck.houses)
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key
                    ?: return@custom
            val named =
                choose(House.entries.map { it.name }) {
                    listOf(guess.ordinal) }
                    .firstOrNull()
                    ?.let { House.entries.getOrNull(it) }
                    ?: guess
            log("${c.cardId} names $named")
            // a lasting effect: it stays when Snaglet leaves play (keyteki duringOpponentNextTurn)
            val thief = p.index
            val ctx = this
            g.turnScopedReactions += TurnScopedReaction(
                ownerIndex = thief,
                activeThroughTurn = g.turn + 1,
                check = { e -> e is HouseChosen && e.playerIndex != thief && e.house == named },
                fire = { _, player -> ctx.steal(2, player) }
            )
        })
        full()
    }
)

private fun Ctx.borrNit() {
    val mineDeck = p.library
    val defaultOpp = opp.library.size >= 5 || mineDeck.size < 5
    val deck = if (confirm("borr-nit-opponent", defaultOpp)) opp.library else mineDeck
    val owner = if (deck === opp.library) opp else p
    val top = deck.take(5)
    if (top.isEmpty()) return
    val at = choose(top) {
        listOf(top.indexOf(
            if (owner === opp)
                top.maxByOrNull { playValue(it) }
            else
                top.minByOrNull { playValue(it) }))
    }.firstOrNull()?.takeIf { it in top.indices } ?: 0
    val pick = top[at]
    deck.removeAt(at)
    owner.purged.add(pick)
    log("$pick is purged from the top of ${owner.name}'s deck")
    deck.shuffle(g.rng)
}
