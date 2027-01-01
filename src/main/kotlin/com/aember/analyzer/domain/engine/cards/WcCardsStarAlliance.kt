package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.ai.RemovalSides
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.HostAndNeighborsScope
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.NeighborsOfSelfScope
import com.aember.analyzer.domain.engine.effects.PayerScope
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.events.FightUsed
import com.aember.analyzer.domain.engine.events.HouseChosen
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.TypedNonHousePlay
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Worlds Collide Star Alliance cards, batch B3 (the blasters, the "may play as an upgrade" cards and a few odd ones come later). */

private fun hostOf(g: GameState, upgrade: InPlayCard): InPlayCard? =
    g.players
        .asSequence()
        .flatMap { it.creatures.asSequence() }
        .find { it.instanceId == upgrade.hostId }

/** "This creature gains, 'Fight/Reap: ...'": the host's reap and a fight it survives run [run]. */
private fun CardDefinition.hostFightReap(notes: String, run: Ctx.() -> Unit) {
    grantsReap = true
    on("$notes (reap)", { _, _, card, e -> e is CreatureReaped && card.hostId == e.instanceId }, run)
    on("$notes (fight)", { _, _, card, e ->
        e is FightResolved && card.hostId == e.attackerInstanceId && !e.attackerDestroyed
    }, run)
}

private fun Ctx.housesInPlay(creaturesOnly: Boolean): Int =
    // keyteki `getHousesInPlay(cards, upgrade)`: Forging an Alliance counts the houses of upgrades too,
    // Galactic Census does not.
    g.players.flatMap {
        if (creaturesOnly) it.creatures
        else it.cardsInPlay().flatMap { card -> listOf(card) + card.upgrades } }
        .map { it.house }.toSet().size

internal val wcStarAllianceCards: List<Pair<String, CardDefinition>> = listOf(
    card("com-officer-kirby") {
        playFightReap(custom(
            "You may play a non-Star Alliance artifact, upgrade or action card this turn") {
            p.typedNonHousePlays += TypedNonHousePlay(
                House.STAR_ALLIANCE,
                setOf(CardType.ARTIFACT,
                    CardType.UPGRADE,
                    CardType.ACTION))
            log("${p.name} may play a non-Star Alliance artifact, upgrade or action card this turn")
        })
        full()
    },
    card("red-alert") {
        play(removal(
            "Deal damage to each enemy creature equal to the difference in creature counts", {
                g, p -> RemovalSides(g.opponent(p).creatures.isNotEmpty()
                    && g.opponent(p).creatures.size > p.creatures.size, false) }) {
            val diff = opp.creatures.size - p.creatures.size
            if (diff > 0) theirs.toList().forEach { damage(it, diff) }
        })
        full()
    },
    card("quintrino-flux") {
        play(wipe(
            "Destroy a friendly and an enemy creature and each creature with the same power") { g, p ->
            quintrinoVictims(g, p)
        })
        full()
    },
    card("sci-officer-qincan") {
        on("After a player chooses a house that matches no card in play, steal 1A", { g, _, _, e ->
            e is HouseChosen
                    && g.players.flatMap { pl -> pl.cardsInPlay().flatMap { listOf(it) + it.upgrades } }
                        .none { it.house == e.house }
        }) { steal(1) }
        full()
    },
    card("sensor-chief-garcia") {
        playFightReap(custom("Keys cost +2A during your opponent's next turn") {
            opp.keyCostNextTurnBonus += 2
            log("Keys cost 2 more during ${opp.name}'s next turn")
        })
        full()
    },
    card("armsmaster-molina") {
        persistent { addKeyword(Keyword.HAZARDOUS, 3, NeighborsOfSelfScope) }
        full()
    },
    card("chief-engineer-walls") {
        playFightReap(custom(
            "You may return an upgrade or Robot card from your discard pile to your hand") {
            val options = p.discard.filter { id ->
                val d = data(id)
                d != null && (d.type == CardType.UPGRADE || d.traits.any {
                    it.equals("robot", true) })
            }
            if (options.isEmpty()) return@custom
            val pick = choose(options) { listOf(options.indices.maxByOrNull { playValue(options[it]) } ?: 0) }
                .firstOrNull()?.let { options.getOrNull(it) } ?: return@custom
            p.discard.remove(pick)
            p.hand.add(pick)
            log("${p.name} returns $pick from their discard pile to their hand")
        })
        full()
    },
    card("lieutenant-khrkhar") { full() },
    card("transporter-platform") {
        action("Return a friendly creature and each upgrade attached to it to your hand",
            returning("Return a friendly creature and its upgrades to hand", { _, p -> p.creatures.toList() }) {
            val target = pick("transporter-platform", mine) {
                mine.maxByOrNull { it.damage * 10 + it.upgrades.size } } ?: return@returning
            // keyteki returns the upgrades with the creature, each to its owner's hand, and a ward only saves the creature.
            val upgrades = target.upgrades.toList()
            target.upgrades.clear()
            upgrades.forEach {
                g.player(it.ownerIndex).hand.add(it.key)
                log("${it.cardId} returns to ${g.player(it.ownerIndex).name}'s hand") }
            bounce(target)
        })
        full()
    },
    card("cloaking-dongle") {
        persistent { addKeyword(Keyword.ELUSIVE, 1, HostAndNeighborsScope) }
        full()
    },
    card("lay-of-the-land") {
        play(custom(
            "Look at the top 3 cards of your deck and put them back in any order. Draw a card") {
            arrangeTop(3)
            draw(1)
        })
        full()
    },
    card("light-of-the-archons") {
        persistent {
            modifyPower(HostCreatureScope) { g, self -> hostOf(g, self)?.upgrades?.size ?: 0 }
            modifyArmor(HostCreatureScope) { g, self -> hostOf(g, self)?.upgrades?.size ?: 0 }
        }
        full()
    },
    card("nurse-soto") {
        playFightReap(custom("Heal 3 damage from each of Nurse Soto's neighbors") {
            neighbors(c).forEach { heal(it, 3) }
        })
        full()
    },
    card("quadracorder") {
        persistent {
            modifyKeyCostDynamic(PayerScope.OPPONENT_OF_OWNER) { g, self ->
                minOf(3, g.player(self.controllerIndex).creatures.map { it.house }.toSet().size)
            }
        }
        full()
    },
    card("stealth-mode") {
        play(DenyActionCardsNextTurn)
        full()
    },
    card("zap") {
        play(removal(
            "Deal 1D to a creature for each house represented among creatures in play", anyCreatureSides) {
            val houses = housesInPlay(creaturesOnly = true)
            if (g.creaturePicker == null) divide(houses)
            else {
                val everyone = all
                repeat(houses) {
                    pick("zap", everyone) { null }
                        ?.let { damage(it, 1) } }
            }
        })
        full()
    },
    card("calv-1n") {
        fightReap(custom("Draw a card") { draw(1) })
        asUpgrade { hostFightReap("Draw a card") { draw(1) } }
        full("May be played as an upgrade: the host gains Fight/Reap: Draw a card")
    },
    card("explo-rover") {
        asUpgrade { persistent { addKeyword(Keyword.SKIRMISH, 1, HostCreatureScope) } }
        full("May be played as an upgrade: the host gains skirmish")
    },
    card("commander-chan") {
        fightReap(custom("Use another friendly creature") {
            useReady(mine.filter { it !== c }) })
        full()
    },
    card("first-officer-frane") {
        playFightReap(custom("A friendly creature captures 1A") {
            pick("frane", mine) {
                mine.maxByOrNull { it.power - it.damage + it.armorLeft } }
            ?.let { capture(it, 1) }
        })
        full()
    },
    card("stunner") {
        hostFightReap("You may stun a creature") {
            if (!confirm("stunner-use", true)) return@hostFightReap
            pick("stunner", mine + theirs) {
                theirs.filter { !it.stun }.maxByOrNull { it.worth } }
            ?.let { it.stun = true; log("${it.cardId} is stunned") }
        }
        full()
    },
    card("xenotraining") {
        play(custom(
            "For each house represented among friendly creatures, a friendly creature captures 1A") {
            val n = minOf(opp.amber, housesAmong(p.creatures).size)
            val best = mine.maxByOrNull { it.power - it.damage + it.armorLeft } ?: return@custom
            repeat(n) {
                pick("xenotraining", mine) { best }
                    ?.let { capture(it, 1) } }
        })
        full()
    },
    card("helmsman-spears") {
        fightReap(custom("Discard any number of cards from your hand, then draw that many") {
            val hand = p.hand.toList()
            val toss =
                handByLeastWanted()
                    .filter { playValue(it) <= 0 }
                    .take(3)
            // keyteki `discardAnyNumber`: the player picks any number of cards from the hand
            val chosen = choose(hand) { toss.map { hand.indexOf(it) } }
                .filter { it in hand.indices }
                .distinct()
                .map { hand[it] }
            chosen.forEach { discardFromHand(it) }
            if (chosen.isNotEmpty())
                draw(chosen.size)
        })
        full()
    },
    card("universal-translator") {
        hostFightReap("Use a friendly non-Star Alliance creature") {
            useReady(mine.filter { it.house != House.STAR_ALLIANCE })
        }
        full()
    },
    card("forging-an-alliance") {
        play(custom(
            "Forge a key at +7A, reduced by 1A for each house represented " +
                    "among cards in play (to a maximum of 6)") {
            r.resolveInternal(g, p, c,
                ForgeKey(extraCost = 7 - minOf(6, housesInPlay(creaturesOnly = false))))
        })
        full()
    },
    card("galactic-census") {
        play(custom("Gain 1A for 3 or 4 houses among creatures, 2A for 5, 3A for 6 or more") {
            gain(when (val n = housesInPlay(creaturesOnly = true)) {
                3, 4 -> 1; 5 -> 2; else -> if (n >= 6) 3 else 0 })
        })
        full()
    },
    card("information-officer-gray") {
        playFightReap(custom("You may reveal a non-Star Alliance card from your hand and archive it") {
            val options = p.hand.filter { house(it) != House.STAR_ALLIANCE }
            if (options.isEmpty()) return@custom
            // keyteki: up to 1 card; the player may pick none
            val best = options.maxByOrNull { playValue(it) }!!
            val picked =
                choose(options) { listOf(options.indexOf(best)) }
                    .firstOrNull { it in options.indices }
                    ?: return@custom
            archiveFromHand(options[picked])
        })
        full()
    },
    card("navigator-ali") {
        playFightReap(custom("Look at the top 3 cards of your deck and put them back in any order") {
            arrangeTop(3) })
        full()
    },
    card("peace-accord") {
        play(custom("Each player gains 2A") {
            gain(2, p); gain(2, opp) })
        on("After a creature is used to fight, " +
                "its controller loses 4A and Peace Accord is destroyed", {
                    _, _, _, e -> e is FightUsed }) {
            val fight = g.currentEvent as? FightUsed ?: return@on
            lose(g.player(fight.attackerController), 4)
            r.destroyArtifact(g, c)
        }
        full()
    },
    card("psionic-officer-lang") {
        on("After an enemy creature reaps, archive the top card of your deck", {
            _, p, _, e -> e is CreatureReaped && e.playerIndex != p.index }) {
            if (p.library.isNotEmpty()) {
                val top = p.library.removeAt(0)
                p.archives.add(top)
                log("${p.name} archives the top card of their deck")
            }
        }
        full()
    },
    card("quixxle-stone") {
        restrictions { cannotPlayCreaturesWhenAhead() }
        full()
    },
    card("tactical-officer-moon") {
        // Assault 2 is a printed keyword.
        play(custom("You may rearrange the creatures in a player's battleline") {
            val side = if (confirm("moon-opponent", false)) opp else p
            val line = side.creatures
            repeat(30) {
                // keyteki: swaps of two creatures until the player stops (up to 2 selected, fewer ends it).
                val first = pick("moon-swap", line.toList()) { null } ?: return@custom
                val second = pick("moon-swap",
                    line.filter { it !== first }) { null } ?: return@custom
                val a = line.indexOf(first)
                val b = line.indexOf(second)
                if (a >= 0 && b >= 0) {
                    line[a] = second
                    line[b] = first
                    log("${first.cardId} and ${second.cardId} swap places") }
            }
        })
        full()
    },
    card("uncharted-lands") {
        play(custom("Place 6A from the supply on Uncharted Lands") {
            c.capturedAmber += 6; log("6 amber is placed on ${c.cardId}") })
        on("Each Star Alliance creature gains 'Reap: Move 1A from Uncharted Lands to your pool'", {
            g, _, card, e ->
            e is CreatureReaped && card.capturedAmber > 0 &&
                g.player(e.playerIndex).creatures.any {
                    it.instanceId == e.instanceId && it.house == House.STAR_ALLIANCE }
        }) {
            val reaped = g.currentEvent as? CreatureReaped ?: return@on
            c.capturedAmber -= 1
            gain(1, g.player(reaped.playerIndex))
        }
        full()
    },
    card("crash-muldoon") {
        hooks { entersReady = true }
        action("Use a neighboring non-Star Alliance creature",
            custom("Use a neighboring non-Star Alliance creature") {
            useReady(neighbors(c).filter { it.house != House.STAR_ALLIANCE })
        })
        full()
    },
    card("doctor-driscoll") {
        action("Heal 2 damage from a creature. Gain 1A for each damage healed this way",
            custom("Heal 2 damage from a creature and gain that much amber") {
            val options = mine + theirs
            val target = pick("doctor-driscoll", options) {
                options.filter { it.damage > 0 }
                    .maxByOrNull {
                        minOf(2, it.damage) * 10 +
                                if (it.controllerIndex == p.index) 1 else 0 }
            } ?: return@custom
            val healed = minOf(2, target.damage)
            heal(target, 2)
            gain(healed)
        })
        full()
    }
)

/** Quintrino Flux: the pair of creatures (ours, theirs) that costs the opponent the most, with each creature of the same powers. */
private fun quintrinoVictims(g: GameState, p: PlayerState): List<InPlayCard> {
    val own = p.creatures
    val enemy = g.opponent(p).creatures
    val picker = g.creaturePicker
    if (picker != null) {
        val a = if (own.isEmpty()) null else picker("quintrino-flux", "friendly", own)
        val b = if (enemy.isEmpty()) null else picker("quintrino-flux", "enemy", enemy)
        val powers = listOfNotNull(a?.power, b?.power)
        return (own + enemy).filter { it === a || it === b || it.power in powers }.distinct()
    }
    fun victims(a: InPlayCard?, b: InPlayCard?): List<InPlayCard> {
        val powers = listOfNotNull(a?.power, b?.power)
        return (own + enemy).filter { it === a || it === b || it.power in powers }.distinct()
    }
    fun net(v: List<InPlayCard>) =
        v.filter { it.controllerIndex != p.index }
            .sumOf { it.worth } - v.filter { it.controllerIndex == p.index }.sumOf { it.worth }
    val pairs =
        (if (own.isEmpty()) listOf(null) else own)
            .flatMap { a ->
                (if (enemy.isEmpty()) listOf(null) else enemy).map { b -> a to b } }
    return pairs
        .map { (a, b) -> victims(a, b) }
        .maxByOrNull { net(it) }
        ?: emptyList()
}
