package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.effects.AmberToSupplyOnFriendlyDestroyed
import com.aember.analyzer.domain.engine.effects.AmberToSupplyOnHostDestroyed
import com.aember.analyzer.domain.engine.effects.FriendlyCreaturesScope
import com.aember.analyzer.domain.engine.effects.HostCreatureScope
import com.aember.analyzer.domain.engine.effects.NoStealWhileHoldingAmber
import com.aember.analyzer.domain.engine.effects.SelfScope
import com.aember.analyzer.domain.engine.effects.SpendFriendlyCreatureAmberOnKeys
import com.aember.analyzer.domain.engine.effects.SpendHostAmberOnKeys
import com.aember.analyzer.domain.engine.effects.SpendOwnAmberOnKeys
import com.aember.analyzer.domain.engine.events.CreatureDestroyed
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

/** Worlds Collide Saurian cards (batch B2): exalt, amber on creatures, and the rest of the house. */
internal val wcSaurianCards: List<Pair<String, CardDefinition>> = listOf(
    card("brutodon-auxiliary") { full() },
    card("grimlocus-dux") {
        play(custom("Exalt Grimlocus Dux twice") { exalt(c, 2) })
        full()
    },
    card("centurion-stenopius") {
        persistent { modifyPower(SelfScope) { _, self -> 3 * self.capturedAmber } }
        playFightReap(custom("You may exalt Centurion Stenopius") {
            if (confirm("exalt", true)) exalt(c) })
        full()
    },
    card("primus-unguis") {
        persistent { modifyPower(FriendlyCreaturesScope) { _, self -> 2 * self.capturedAmber } }
        reap(custom("Exalt Primus Unguis") { exalt(c) })
        full()
    },
    card("tribune-pompitus") {
        persistent { modifyPowerPerTarget(FriendlyCreaturesScope) { _, _, target -> 2 * target.capturedAmber } }
        beforeFight(custom("You may exalt Tribune Pompitus") {
            if (confirm("exalt", true)) exalt(c) })
        full()
    },
    card("senator-shrix") {
        hooks { staticBehaviors = listOf(SpendOwnAmberOnKeys) }
        playReap(custom("You may exalt Senator Shrix") {
            if (confirm("exalt", true)) exalt(c) })
        full()
    },
    card("senator-bracchus") {
        hooks { staticBehaviors = listOf(SpendFriendlyCreatureAmberOnKeys) }
        fightReap(custom("Exalt Senator Bracchus") { exalt(c) })
        full()
    },
    card("the-callipygian-ideal") {
        hooks { staticBehaviors = listOf(SpendHostAmberOnKeys) }
        play(custom("Exalt this creature") { host?.let { exalt(it) } })
        full()
    },
    card("praefectus-ludo") {
        hooks { staticBehaviors = listOf(AmberToSupplyOnFriendlyDestroyed) }
        full()
    },
    card("imperial-scutum") {
        persistent { modifyArmor(2, HostCreatureScope) }
        hooks { staticBehaviors = listOf(AmberToSupplyOnHostDestroyed) }
        full()
    },
    card("odoac-the-patrician") {
        hooks { staticBehaviors = listOf(NoStealWhileHoldingAmber) }
        play(custom("Capture 1A") { capture(c, 1) })
        full()
    },
    card("questor-jarta") {
        reap(custom("You may exalt Questor Jarta. If you do, gain 1A") {
            if (confirm("exalt", true)) { exalt(c); gain(1) } })
        full()
    },
    card("rhetor-gallim") {
        play(custom("Your opponent's keys cost +3A during their next turn") { raiseOpponentKeys() })
        reap(custom("You may exalt Rhetor Gallim. If you do, your opponent's keys cost +3A") {
            if (!confirm("exalt", true)) return@custom
            exalt(c)
            raiseOpponentKeys()
        })
        full()
    },
    card("paraguardian") {
        reap(custom("You may exalt Paraguardian. If you do, ward each of its neighbors") {
            if (!confirm("exalt", true)) return@custom
            exalt(c)
            neighbors(c).forEach { ward(it) }
        })
        full()
    },
    card("legatus-raptor") {
        fight(custom("You may exalt Legatus Raptor. " +
                "If you do, ready and use another friendly creature") {
            if (!confirm("exalt", true)) return@custom
            exalt(c)
            readyAndUse(mine.filter { it !== c })
        })
        full()
    },
    card("cincinnatus-rex") {
        restrictions { selfDestructIf { game, player, _ -> game.opponent(player).creatures.isEmpty() } }
        fight(custom("You may exalt Cincinnatus Rex. " +
                "If you do, ready each other friendly card") {
            if (!confirm("exalt", true)) return@custom
            exalt(c)
            p.cardsInPlay().filter { it !== c }.forEach { it.exhausted = false }
            log("${p.name} readies each other friendly card")
        })
        full()
    },
    card("thero-centurion") {
        play(custom("Capture 1A") { capture(c, 1) })
        fight(custom("Capture 1A") { capture(c, 1) })
        full()
    },
    card("city-gates") {
        action("A friendly creature captures 1A, 2A if it is a Dinosaur", custom(
            "A friendly creature captures 1A (2A for a Dinosaur)") {
            val chosen =
                pick("city-gates", mine) {
                    mine.maxByOrNull { (if (it.has("dinosaur")) 100 else 0) + it.worth } } ?: return@custom
            capture(chosen, if (chosen.has("dinosaur")) 2 else 1)
        })
        full()
    },
    card("city-state-interest") {
        play(custom("Each friendly creature captures 1A") {
            // keyteki: with less opponent amber than creatures, the player chooses which ones capture
            val line = mine.toList()
            if (opp.amber >= line.size) line.forEach { capture(it, 1) }
            else choose(line.map { it.cardId }) { line.indices.toList() }
                .filter { it in line.indices }
                .distinct()
                .take(opp.amber)
                .forEach { capture(line[it], 1) }
        })
        full()
    },
    card("crassosaurus") {
        play(custom(
            "Capture 10A from any combination of players, then purge it with less than 10A on it") {
            if (c !in p.creatures) return@custom // a second trigger (Sci. Officer Morpheus) after it was purged
            // keyteki: the player chooses how many come from the opponent;
            // the rest of the 10 (or all there is) comes from their own pool
            val total = minOf(10, p.amber + opp.amber)
            val most = minOf(opp.amber, total)
            val least = maxOf(0, total - p.amber)
            val options = (most downTo least).toList()
            val at = choose(options.map { it.toString() }) { listOf(0) }.firstOrNull { it in options.indices } ?: 0
            val fromOpp = options[at]
            val fromOwn = total - fromOpp
            capture(c, fromOpp)
            capture(c, fromOwn, from = p)
            if (c.capturedAmber < 10) remove(c, LeaveDestination.PURGED, "is purged")
        })
        full()
    },
    card("chant-of-hubris") {
        play(custom("Move 1A from a creature to another creature") {
            // keyteki: needs 2 creatures in play; the source is any creature, the receiver another one.
            if (all.size < 2) return@custom
            val from = pick("chant-of-hubris-from", all) {
                theirs.filter { it.capturedAmber > 0 }.maxByOrNull { it.capturedAmber }
                    ?: mine.filter { it.capturedAmber > 0 }.minByOrNull { it.worth }
            } ?: return@custom
            if (from.capturedAmber <= 0) return@custom
            val to = pick("chant-of-hubris-to", all.filter { it !== from }) {
                (if (from.controllerIndex == opp.index) mine else theirs).maxByOrNull { it.worth }
                    ?: all.filter { it !== from }.maxByOrNull { it.worth }
            } ?: return@custom
            from.capturedAmber -= 1
            to.capturedAmber += 1
            log("1 amber moves from ${from.cardId} to ${to.cardId}")
        })
        full()
    },
    card("library-of-polliasaurus") {
        action("Move 1A from a friendly creature to your pool", custom(
            "Move 1A from a friendly creature to your pool") {
            val holders = mine.filter { it.capturedAmber > 0 }
            val from = pick("library-of-polliasaurus", holders) {
                holders.minByOrNull { it.power } } ?: return@custom
            from.capturedAmber -= 1
            gain(1)
        })
        full()
    },
    card("the-golden-spiral") {
        action("Exalt a friendly creature, then ready and use it",
            custom("Exalt, ready and use a friendly creature") {
            val chosen = pick("golden-spiral", mine) {
                mine.maxByOrNull { it.worth } } ?: return@custom
            exalt(chosen)
            chosen.exhausted = false
            val bridge = g.playBridge ?: r.playBridge
            bridge?.useByEffect(g, p, chosen.instanceId, false)
        })
        full()
    },
    card("tribute") {
        play(custom("The most powerful friendly creature captures 2A. You may exalt it to repeat") {
            fun strongest() = mine.filter { m -> m.power == mine.maxOf { it.power } }
            val chosen = pick("tribute", strongest()) { strongest().firstOrNull() } ?: return@custom
            capture(chosen, 2)
            if (!confirm("exalt", true)) return@custom
            exalt(chosen)
            val again = pick("tribute", strongest()) { chosen } ?: chosen
            capture(again, 2)
        })
        full()
    },
    card("triumph") {
        play(custom("With no enemy creatures, " +
                "exalt each friendly creature, and with 6 or more forge a key") {
            if (opp.creatures.isNotEmpty()) return@custom
            mine.forEach { exalt(it) }
            if (p.creatures.size >= 6)
                r.resolveInternal(g, p, c, ForgeKey(free = true))
        })
        full()
    },
    card("imperial-forge") {
        play(custom("Forge a key at +8A, reduced by 1A for each A on friendly creatures") {
            r.resolveInternal(g, p, c,
                ForgeKey(extraCost = 8 - p.creatures.sumOf { it.capturedAmber }))
        })
        full()
    },
    card("exile") {
        play(custom("Give control of a friendly creature to your opponent") {
            val victim = pick("exile", mine) {
                mine.filter { it !== c }
                    .minByOrNull { it.worth }
                    ?: mine.minByOrNull { it.worth } } ?: return@custom
            p.creatures.remove(victim)
            victim.controllerIndex = opp.index
            if (confirm("flank-right", true))
                opp.creatures.add(victim)
            else opp.creatures.add(0, victim)
            log("${p.name} gives control of ${victim.cardId} to ${opp.name}")
        })
        full()
    },
    card("good-of-the-many") {
        val loners = { g: GameState, _: PlayerState ->
            // keyteki: the controller's whole battleline counts, artifacts too;
            // a warded loner is still destroyed (the ward is spent)
            g.players.flatMap { it.creatures }.filter { creature ->
                val line = g.player(creature.controllerIndex)
                (line.creatures + line.artifacts).none {
                    other -> other !== creature && other.traits.any { it in creature.traits } }
            }
        }
        play(wipe(
            "Destroy each creature that shares no trait with another creature in its battleline",
            loners))
        full()
    },
    card("regrettable-meteor") {
        play(wipe("Destroy each Dinosaur creature and each creature with power 6 or higher") { g, _ ->
            g.players
                .flatMap { it.creatures }
                .filter { it.damage < it.power && (it.power > 5 || it.has("dinosaur")) }
        })
        full()
    },
    card("tertiate") {
        play(removal(
            "Destroy one third of all enemy creatures and of all friendly creatures", anyCreatureSides) {
            // the player chooses both sets (keyteki), a third rounded up of each side
            fun chosen(side: List<InPlayCard>, purpose: String): List<InPlayCard> {
                val n = (side.size + 2) / 3
                val picked = mutableListOf<InPlayCard>()
                val left = side.toMutableList()
                repeat(n) {
                    val next = pick(purpose, left.toList()) { left.firstOrNull() } ?: return@repeat
                    picked += next; left -= next
                }
                return picked
            }
            val enemies = chosen(theirs.sortedByDescending { it.worth }, "tertiate-enemy")
            val own = chosen(mine.sortedBy { it.worth }, "tertiate-friend")
            (enemies + own).forEach { destroy(it) }
        })
        full()
    },
    card("saury-about-that") {
        play(removal("Destroy a creature. Its controller gains 1A", anyCreatureSides) {
            val target = pick("saury-about-that", all) { target() } ?: return@removal
            val controller = g.player(target.controllerIndex)
            destroy(target)
            gain(1, controller)
        })
        full()
    },
    card("sic-semper-tyrannosaurus") {
        play(removal(
            "Move each A from the most powerful creature to your pool and destroy it", anyCreatureSides) {
            // keyteki "mostStat": every creature tied for the highest power can be chosen.
            val top = all.maxOfOrNull { it.power } ?: return@removal
            val tied = all.filter { it.power == top }
            val best = pick("sic-semper-tyrannosaurus", tied) {
                tied.maxWithOrNull(compareBy<InPlayCard> {
                    it.controllerIndex == opp.index }.thenBy { it.capturedAmber })
            } ?: return@removal
            val amber = best.capturedAmber
            best.capturedAmber = 0
            gain(amber)
            destroy(best)
        })
        full()
    },
    card("stomp") {
        play(removal(
            "Deal 5D to a creature. If this destroys it, exalt a friendly creature", anyCreatureSides) {
            val target = pick("stomp", all) { damageTarget(5) } ?: return@removal
            if (damageDestroys(target, 5))
                pick("stomp-exalt", mine) {
                    mine.maxByOrNull { it.worth } }
                ?.let { exalt(it) }
        })
        full()
    },
    card("phalanx-strike") {
        play(removal(
            "Deal 1D per friendly creature to a creature. " +
                    "You may exalt a friendly creature to repeat", anyCreatureSides) {
            val strike = mine.size
            pick("phalanx-strike", all) {
                damageTarget(strike) }?.let { damage(it, strike) }
            if (confirm("exalt", theirs.any { kills(it, strike) })) {
                val chosen =
                    pick("phalanx-exalt", mine) { mine.maxByOrNull { it.worth } } ?: return@removal
                exalt(chosen)
                pick("phalanx-strike", all) {
                    damageTarget(strike) }?.let { damage(it, strike) }
            }
        })
        full()
    },
    card("spartasaur") {
        on("After a friendly creature is destroyed, destroy each non-Dinosaur creature", {
            _, p, _, e ->
            e is CreatureDestroyed && e.controllerIndex == p.index
        }) { all.filter { !it.has("dinosaur") }.forEach { destroy(it) } }
        fight(custom("Gain 2A") { gain(2) })
        full()
    },
    card("terrordactyl") {
        entersPlayStunned()
        hooks { fightDamage = { _, base, _, _ -> minOf(base, 4) } }
        beforeFight(DealDamageToFightsNeighbors(4))
        full()
    },
    card("orator-hissaro") {
        play(custom("Ready and exalt each neighbor; they belong to house Saurian for the turn") {
            neighbors(c).forEach {
                it.exhausted = false
                exalt(it)
                it.house = House.SAURIAN
            }
        })
        full()
    },
    card("philophosaurus") {
        reap(custom("Look at the top 3 cards: archive 1, add 1 to your hand, discard 1") {
            val top = p.library.take(3).toMutableList()
            if (top.isEmpty() || !confirm("philophosaurus", true)) return@custom
            // keyteki: first the card to archive (of 3),
            // then the card for the hand (of the 2 left), the last one is discarded
            val byValue = top.sortedByDescending { playValue(it) }
            val defaultHand = byValue.first()
            val defaultArchive = byValue.drop(1).firstOrNull()
            val archiveAt = choose(top) { listOfNotNull(defaultArchive?.let { top.indexOf(it) }) }
                .firstOrNull { it in top.indices } ?: top.indexOf(defaultArchive).takeIf { it >= 0 } ?: 0
            val toArchive = top.removeAt(archiveAt)
            val handAt =
                if (top.isEmpty()) -1
                else choose(top) { listOf(top.indexOf(defaultHand).coerceAtLeast(0)) }
                .firstOrNull { it in top.indices } ?: 0
            val toHand = if (handAt >= 0) top.removeAt(handAt) else null
            listOfNotNull(toArchive, toHand).plus(top).forEach { p.library.remove(it) }
            p.archives.add(toArchive)
            log("${p.name} archives a card from the top of their deck")
            toHand?.let { p.hand.add(it) }
            top.forEach { p.discard.add(it); log("${p.name} discards $it from the top of their deck") }
        })
        full()
    },
    card("saurus-rex") {
        fightReap(custom("In the center: you may exalt it, then search your deck for a Saurian card") {
            if (!inCenter() || !confirm("saurus-rex", true)) return@custom
            exalt(c)
            val saurians = p.library.filter { house(it) == House.SAURIAN }
            val found = choose(saurians) {
                    listOfNotNull(saurians.maxByOrNull { playValue(it) }?.let {
                        saurians.indexOf(it) }) }
                .firstOrNull()
                ?.let { saurians.getOrNull(it) }
            if (found != null) {
                p.library.remove(found)
                p.hand.add(found)
                log("${p.name} adds $found to their hand from their deck")
            }
            p.library.shuffle(g.rng)
        })
        full()
    }
)

private fun Ctx.raiseOpponentKeys() {
    opp.keyCostNextTurnBonus += 3
    log("${opp.name}'s keys cost 3 more during their next turn")
}
