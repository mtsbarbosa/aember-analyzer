package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.SelfRestriction
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

private fun InPlayCard.dying() = damage == Int.MAX_VALUE

/** Cards from the anomaly-deck audits whose generated/placeholder effects ignored most of their text. */
private val REBUILDING_CARDS = setOf("reassembling-automaton", "self-bolstering-automata")

val dslCardOverridesAnomaly: List<Pair<String, CardDefinition>> = listOf(
    card("anger") {
        play(ReadyAndFight(FriendlyCreature()))
        fidelity(FidelityLevel.FULL,
            "Play: ready and fight with a friendly creature (real fight resolution)")
    },
    card("longfused-mines") {
        omni(Sequence(listOf(
            SacrificeSelf,
            CustomEffect("3 damage to each enemy creature not on a flank") { r, g, p, _ ->
                val line = g.opponent(p).creatures.toList()
                line.forEachIndexed { i, c ->
                    if (i > 0 && i < line.size - 1) r.applyDamage(g, c, 3) }
            }
        )))
        fidelity(FidelityLevel.FULL, "Omni: sacrifice; deal 3D to each enemy creature not on a flank")
    },
    card("custom-virus") {
        omni(Sequence(listOf(
            SacrificeSelf,
            CustomEffect("purge a creature from hand, destroy each creature sharing a trait") { r, g, p, _ ->
                val lib = r.library ?: return@CustomEffect
                data class Option(val id: String, val victims: List<InPlayCard>, val score: Int)
                val options = p.hand.distinct().mapNotNull { id ->
                    val data =
                        lib.cardData(id)?.takeIf { it.type == CardType.CREATURE } ?: return@mapNotNull null
                    val traits = data.traits.map { it.lowercase() }.toSet()
                    if (traits.isEmpty()) return@mapNotNull null
                    val victims = g.players.flatMap { it.creatures }.filter { c -> c.traits.any { it in traits } }
                    val score = victims.sumOf { if (it.controllerIndex == p.index) -it.power - 1 else it.power + 1 }
                    Option(id, victims, score)
                }
                val best = options.maxByOrNull { it.score }?.takeIf { it.score > 0 } ?: run {
                    g.log("${p.name} purges no creature with Custom Virus")
                    return@CustomEffect
                }
                p.hand.remove(best.id)
                p.purged.add(best.id)
                g.log("${p.name} purges ${best.id} from hand; Custom Virus destroys ${best.victims.size} creature(s)")
                best.victims.forEach { markDestroyed(g, p, it) }
            }
        )))
        fidelity(FidelityLevel.FULL, "Omni: destroy Custom Virus; " +
                "may purge a creature from hand, destroy each creature sharing a trait with it")
    },
    card("neutron-shark") {
        // keyteki NeutronShark: the enemy and the friendly victim are destroyed together; the discard
        // always happens, but the effect repeats only while Shark is still in play.
        val shark = CustomEffect("destroy enemy and friendly creature/artifact; discard top, " +
                "repeat while Shark lives and it is not Logos") { r, g, p, s ->
            var rounds = 0
            do {
                val enemy = g.opponent(p)
                // "An enemy creature or artifact": the player chooses; by default the biggest creature.
                val standing = enemy.creatures.filter { !it.dying() }
                val choices = standing + enemy.artifacts
                val picked =
                    g.enemyTargetChooser?.invoke(p, choices, "destroy")
                        ?.takeIf { it in choices }
                        ?: standing.maxByOrNull { it.power } ?: enemy.artifacts.firstOrNull()
                val enemyCreature = picked?.takeIf { it.type == CardType.CREATURE }
                val enemyArtifact = picked?.takeIf { it.type == CardType.ARTIFACT }
                // cost of losing each friendly card: what survives or comes back is nearly free
                val friendly: List<Pair<InPlayCard, Double>> =
                    p.creatures.filter { !it.dying() }.map { c ->
                        val survives =
                            c.cardId in REBUILDING_CARDS && p.creatures.any { it !== c && !it.dying() }
                        val cost = when {
                            survives -> 0.1
                            c.cardId == "bad-penny" -> 0.3
                            c === s -> 2.5
                            else -> 0.5 + 0.3 * c.power + 0.5 * c.capturedAmber
                        }
                        c to cost
                    } + p.artifacts.map { it to 1.2 }
                val victim = friendly.minByOrNull { it.second }?.first
                val creatures =
                    listOfNotNull(enemyCreature, victim?.takeIf { it.type == CardType.CREATURE })
                if (creatures.isNotEmpty()) {
                    creatures.forEach { g.log("${p.name} destroys ${it.cardId}") }
                    (g.playBridge ?: r.playBridge)?.destroyNow(g, creatures)
                        ?: creatures.forEach { markDestroyed(g, p, it) }
                }
                enemyArtifact?.let { r.destroyArtifact(g, it) }
                victim?.takeIf { it.type == CardType.ARTIFACT }?.let { r.destroyArtifact(g, it) }
                val before = p.discard.size
                r.discardTopDeck(g, p)
                val top = if (p.discard.size > before) p.discard.last() else null
                val logos = top != null && r.library?.cardData(top, p.deck)?.house == House.LOGOS
                val alive = s in p.creatures && !s.dying()
                val again = top != null && !logos && alive
            } while (again && ++rounds < 12)
        }
        play(shark); reap(shark); fight(shark)
        fidelity(FidelityLevel.FULL, "Play/Fight/Reap: destroy an enemy creature or artifact and " +
                "a friendly one; discard the top card; repeat while Shark is in play and the card is not Logos")
    },
    card("giant-sloth") {
        action("Gain 3A", GainAmber(3))
        selfRestrictions = listOf(SelfRestriction.RequiresDiscardedHouse(House.UNTAMED))
        fidelity(FidelityLevel.FULL,
            "Cannot be used unless an Untamed card was discarded from hand this turn; Action: gain 3A")
    },
    card("chuff-ape") {
        val heal = CustomEffect("sacrifice another friendly creature to fully heal") { r, g, p, s ->
            val victim = p.creatures.filter { it !== s && !it.dying() }.minByOrNull { it.power } ?: return@CustomEffect
            if (s.damage >= 5 && victim.power <= 4) {
                if (r.sacrificeCreature(g, victim)) {
                    s.damage = 0
                    g.log("${s.cardId} is fully healed")
                }
            }
        }
        reap(heal); fight(heal)
        entersPlayStunned()
        fidelity(FidelityLevel.FULL, "Taunt; enters play stunned; " +
                "Fight/Reap: may sacrifice another friendly creature to fully heal (AI does it when badly damaged)")
    },
    card("spectral-tunneler") {
        action(
            "Choose a creature: it gains Reap: draw a card this turn",
            CustomEffect("grant reap-draw") { _, g, p, _ ->
            val pick = p.creatures.filter { !it.exhausted }.maxByOrNull { it.power }
                ?: p.creatures.firstOrNull() ?: return@CustomEffect
            p.reapDrawCreatureIds.add(pick.instanceId)
            g.log("${pick.cardId} gains 'Reap: draw a card' for the turn")
        })
        fidelity(FidelityLevel.PARTIAL, "Grants the reap draw; " +
                "the 'considered a flank creature' part is not modelled")
    },
    card("ozmo-martianologist") {
        val fx = CustomEffect("heal 3 from a Mars creature or stun a Mars creature") { _, g, p, _ ->
            val hurt = p.creatures.filter { it.house == House.MARS && it.damage > 0 }.maxByOrNull { it.damage }
            val foe = g.opponent(p).creatures.filter { it.house == House.MARS && !it.stun }.maxByOrNull { it.power }
            when {
                hurt != null && (foe == null || hurt.damage >= 3) -> {
                    hurt.damage =
                        (hurt.damage - 3).coerceAtLeast(0); g.log("${hurt.cardId} is healed for up to 3")
                }
                foe != null -> { foe.stun = true; g.log("${foe.cardId} is stunned") }
            }
        }
        reap(fx); fight(fx)
        fidelity(FidelityLevel.FULL,
            "Fight/Reap: heal 3 damage from a Mars creature or stun a Mars creature")
    },
    card("gongoozle") {
        play(CustomEffect(
            "3 damage to a creature; if it survives its owner discards at random") { r, g, p, s ->
            val enemies = g.opponent(p).creatures.filter { !it.dying() }
            val target = enemies.filter { it.power - it.damage <= 3 - it.armorLeft }.maxByOrNull { it.power }
                ?: enemies.maxByOrNull { it.power }
                ?: p.creatures.minByOrNull { it.power } ?: return@CustomEffect
            r.applyDamage(g, target, 3)
            g.log("${s.cardId} deals 3 damage to ${target.cardId}")
            if (target.damage < target.power) {
                r.resolveInternal(g, g.player(target.ownerIndex), s, DiscardRandom(1, SelfPlayer))
            }
        })
        fidelity(FidelityLevel.FULL, "Play: deal 3D to a creature; " +
                "if it is not destroyed its owner discards a random card")
    },
    card("duma-the-martyr") {
        destroyed(CustomEffect("fully heal each other friendly creature, draw 2") { _, g, p, s ->
            p.creatures.filter { it !== s && !it.dying() }.forEach { it.damage = 0 }
            drawCards(g, p, 2)
        })
        fidelity(FidelityLevel.FULL,
            "Destroyed: fully heal each other friendly creature and draw 2 cards")
    },
    card("master-of-1") {
        reap(CustomEffect("destroy a creature with 1 power") { _, g, p, _ ->
            val victim = g.opponent(p).creatures.firstOrNull { !it.dying() && it.power == 1 } ?: return@CustomEffect
            markDestroyed(g, p, victim)
        })
        fidelity(FidelityLevel.FULL, "Reap: may destroy a creature with 1 power (enemy only for the AI)")
    },
    card("vespilon-theorist") {
        reap(CustomEffect("name a house, reveal the top card") { r, g, p, _ ->
            val lib = r.library ?: return@CustomEffect
            if (p.library.isEmpty()) return@CustomEffect
            val named =
                p.library
                    .mapNotNull { lib.cardData(it, p.deck)?.house }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }?.key
            val top = p.library.removeFirst()
            if (lib.cardData(top, p.deck)?.house == named) {
                p.archives.add(top)
                g.log("${p.name} reveals and archives ${r.cardName(top)} (${named}) and gains 1 amber")
                g.gainAmber(p, 1, "${p.name} gains 1 amber")
            } else {
                p.discard.add(top)
                g.log("${p.name} reveals and discards ${r.cardName(top)}")
            }
        })
        fidelity(FidelityLevel.FULL,
            "Reap: name a house (the AI picks its most common remaining house), reveal the top card; " +
                    "archive it and gain 1A on a match, else discard it")
    },
    card("finishing-blow") {
        play(CustomEffect("destroy a damaged creature; if you do, steal 1A") { r, g, p, _ ->
            val victim =
                g.opponent(p).creatures
                    .filter { !it.dying() && it.damage > 0 }
                    .maxByOrNull { it.power }
                ?: p.creatures.filter { !it.dying() && it.damage > 0 }.minByOrNull { it.power }
                ?: return@CustomEffect
            markDestroyed(g, p, victim)
            r.stealAmber(g, p, 1)
        })
        fidelity(FidelityLevel.FULL, "Play: destroy a damaged creature; if you do, steal 1A")
    },
    card("spangler-box") {
        action(
            "Purge a creature in play; the opponent gains control of Spangler Box",
            CustomEffect("purge and hand over the box") { r, g, p, s ->
            val target = g.opponent(p).creatures.filter { !it.dying() }.maxByOrNull { it.power } ?: return@CustomEffect
            s.beneathCardIds.add("${target.ownerIndex}:${target.key}")
            r.leavePlay(g, target, LeaveDestination.PURGED, "${target.cardId} is purged by ${s.cardId}")
            val foe = g.opponent(p)
            if (p.artifacts.remove(s)) {
                s.controllerIndex = foe.index
                foe.artifacts.add(s)
                g.log("${foe.name} gains control of ${s.cardId}")
            }
        })
        reaction(
            "leaves play: purged creatures come back",
            effect = CustomEffect("return purged cards") { _, g, _, s ->
                s.beneathCardIds.toList().forEach { entry ->
                    val owner = g.player(entry.substringBefore(':').toInt())
                    val id = entry.substringAfter(':')
                    owner.purged.remove(id)
                    owner.hand.add(id)
                    g.log("$id returns to ${owner.name}'s hand from Spangler Box")
                }
                s.beneathCardIds.clear()
            },
            matches = { _, _, card,
                        event -> event is com.aember.analyzer.domain.engine.events.CardLeftPlay
                                  && event.instanceId == card.instanceId }
        )
        fidelity(FidelityLevel.PARTIAL, "Purge + control swap done; " +
                "when the box leaves play the purged creatures return to their owner's hand instead of into play")
    },
    card("glorious-few") {
        play(RepeatCount({ g, p ->
            (g.opponent(p).creatures.size - p.creatures.size).coerceAtLeast(0) },
            GainAmber(1)))
        fidelity(FidelityLevel.FULL,
            "Play: gain 1A for each creature your opponent controls in excess of you")
    },
    card("knowledge-is-power") {
        play(CustomEffect("archive a card, or gain 1A per archived card") { r, g, p, _ ->
            if (p.archives.size >= 2 || p.hand.isEmpty()) {
                if (p.archives.isNotEmpty())
                    g.gainAmber(p, p.archives.size,
                        "${p.name} gains ${p.archives.size} amber from archived cards")
            } else r.archiveFromHand(g, p, 1)
        })
        fidelity(FidelityLevel.FULL,
            "Play: choose one: archive a card, or gain 1A per archived card (AI gains when 2+ are archived)")
    },
    card("experimental-therapy") {
        play(StunAndExhaust(SelfCreature))
        restrictions { selfUsableAsActiveHouse() }
        fidelity(FidelityLevel.FULL,
            "Upgrade: the host belongs to all houses (usable in any house); Play: stun and exhaust the host")
    },
    card("oath-of-poverty") {
        play(CustomEffect("destroy own artifacts, gain 2A each") { r, g, p, _ ->
            val mine = p.artifacts.toList()
            mine.forEach { r.destroyArtifact(g, it) }
            if (mine.isNotEmpty())
                g.gainAmber(p, mine.size * 2,
                    "${p.name} gains ${mine.size * 2} amber from Oath of Poverty")
        })
        fidelity(FidelityLevel.FULL, "Play: destroy each of your artifacts, gain 2A for each")
    },
    card("troop-call") {
        play(CustomEffect("return Niffle creatures from discard and play") { r, g, p, _ ->
            val lib = r.library ?: return@CustomEffect
            fun niffle(id: String) =
                lib.cardData(id)
                    ?.let {
                        it.type == CardType.CREATURE
                                && it.traits.any { t -> t.equals("niffle", true) } } == true
            p.discard
                .filter(::niffle)
                .forEach { p.discard.remove(it); p.hand.add(it); g.log("$it returns to hand from discard") }
            p.creatures
                .filter { c -> c.traits.any { it.equals("niffle", true) } }
                .toList()
                .forEach {
                    r.leavePlay(g, it, LeaveDestination.HAND,
                        "${it.cardId} returns to hand") }
        })
        fidelity(FidelityLevel.FULL,
            "Play: return each friendly Niffle creature from your discard and from play to your hand")
    },
    card("martians-make-bad-allies") {
        play(CustomEffect("purge non-Mars creatures from hand, gain 1A each") { r, g, p, _ ->
            val lib = r.library ?: return@CustomEffect
            val purged = p.hand.filter { lib.cardData(it, p.deck)?.let { d -> d.type == CardType.CREATURE && d.house != House.MARS } == true }
            purged.forEach { p.hand.remove(it); p.purged.add(it) }
            if (purged.isNotEmpty())
                g.gainAmber(p, purged.size,
                    "${p.name} purges ${purged.size} card(s) and gains ${purged.size} amber")
        })
        fidelity(FidelityLevel.FULL, "Play: reveal your hand, " +
                "purge each non-Mars creature, gain 1A per card purged")
    },
    card("total-recall") {
        play(Sequence(listOf(
            RepeatCount({ _, p -> p.creatures.count { !it.exhausted } }, GainAmber(1)),
            ReturnToHand(FriendlyCreature(Scope.ALL))
        )))
        fidelity(FidelityLevel.FULL, "Play: gain 1A per friendly ready creature, " +
                "then return each friendly creature to hand")
    },
    card("clear-mind") {
        play(Unstun(FriendlyCreature(Scope.ALL)))
        fidelity(FidelityLevel.FULL, "Play: unstun each friendly creature")
    },
    card("one-stood-against-many") {
        play(CustomEffect("ready and fight three different enemy creatures") { r, g, p, _ ->
            val bridge = g.playBridge ?: r.playBridge ?: return@CustomEffect
            val attacker =
                p.creatures
                    .filter { !it.dying() }
                    .maxByOrNull { it.power + it.armorLeft } ?: return@CustomEffect
            val fought = mutableSetOf<String>()
            repeat(3) {
                if (attacker !in p.creatures || attacker.damage >= attacker.power) return@repeat
                // Readied first; a stunned creature spends the fight on the stun, and that counts against no enemy.
                attacker.exhausted = false
                if (attacker.stun) {
                    g.opponent(p).creatures.firstOrNull()?.let { bridge.fightWith(g, p, attacker.instanceId, it.instanceId) }
                    return@repeat
                }
                val options = bridge.fightTargets(g, p, attacker.instanceId)
                    .filter { it.instanceId !in fought && !it.dying() }
                val target = options.filter {
                    it.power - it.damage <= attacker.power
                            && it.power < attacker.power - attacker.damage + attacker.armorLeft }
                    .maxByOrNull { it.power } ?: options.minByOrNull { it.power } ?: return@repeat
                fought.add(target.instanceId)
                bridge.fightWith(
                    g,
                    p,
                    attacker.instanceId,
                    target.instanceId)
            }
        })
        fidelity(FidelityLevel.FULL,
            "Play: ready and fight with a friendly creature 3 times, each against a different enemy creature")
    },
    card("key-hammer") {
        playableIf(OpponentForgedKeyLastTurn)
        play(Sequence(listOf(
            Conditional(OpponentForgedKeyLastTurn, CustomEffect("unforge a key") { _, g, p, _ ->
                val foe = g.opponent(p)
                if (foe.keys > 0) {
                    foe.keys--
                    foe.forgedColors.removeLastOrNull()
                    g.log("${foe.name}'s most recent key is unforged (keys: ${foe.keys})") }
            }),
            GainAmberOpponent(6)
        )))
        fidelity(FidelityLevel.FULL,
            "Play: unforge the key the opponent forged last turn; " +
                    "the opponent gains 6A (the AI only plays it after they forged)")
    },
)
