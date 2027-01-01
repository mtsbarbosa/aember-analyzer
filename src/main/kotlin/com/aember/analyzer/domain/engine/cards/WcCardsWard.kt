package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.model.spendWard
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.events.ActionCardPlaying
import com.aember.analyzer.domain.engine.events.CreatureReaped
import com.aember.analyzer.domain.engine.events.FightResolved
import com.aember.analyzer.domain.engine.model.PlayerState

/** Worlds Collide cards that ward or enrage a creature (batch B1). */
internal val wcWardEnrageCards: List<Pair<String, CardDefinition>> = listOf(
    card("imperium") {
        play(custom("Ward 2 friendly creatures") {
            mine.filter { !it.ward }
                .sortedByDescending { it.worth + it.damage }
                .take(2)
                .forEach { ward(it) }
        })
        full()
    },
    card("ancient-power") {
        play(custom("Ward each friendly creature with amber on it") {
            mine.filter { it.capturedAmber > 0 }
                .forEach { ward(it) }
        })
        full()
    },
    card("axiom-of-grisk") {
        play(removal("Ward a creature, destroy each creature with no amber on it, gain 2 chains",
            anyCreatureSides, victims = { g, p -> axiomVictims(g, p) }) {
            // The ward goes on first, so the warded creature survives the wipe.
            val saved = axiomWarded(p)
            if (saved != null) ward(saved)
            all.filter { it.capturedAmber == 0 }
               .forEach { destroy(it) }
            p.chains += 2
            log("${p.name} gains 2 chains (${p.chains})")
        })
        full()
    },
    card("tricerian-legionary") {
        play(custom("Ward a friendly creature") {
            wardCandidate()?.let { ward(it) } })
        full()
    },
    card("medic-ingram") {
        playFightReap(custom("You may heal 3 damage from a creature and ward it") {
            val chosen = pick("medic-ingram", all) {
                healTarget() ?: wardCandidate() } ?: return@custom
            heal(chosen, 3)
            ward(chosen)
        })
        full()
    },
    card("the-feathered-shaman") {
        fightReap(custom("Ward each neighbor") { neighbors(c).forEach { ward(it) } })
        full()
    },
    card("hapsis") {
        on("After an enemy creature is destroyed fighting Hapsis, ward it and draw", {
            _, _, card, e ->
            e is FightResolved &&
                ((e.attackerInstanceId == card.instanceId && e.defenderDestroyed && !e.attackerDestroyed) ||
                    (e.defenderInstanceId == card.instanceId && e.attackerDestroyed && !e.defenderDestroyed))
        }) {
            ward(c)
            draw(1)
        }
        full()
    },
    card("hologrammophone") {
        action("Ward a creature", custom("Ward a creature") {
            (wardCandidate() ?: wardCandidate(theirs))?.let { ward(it) } })
        full()
    },
    card("hunter-or-hunted") {
        play(custom("Ward a creature, or move a ward from a creature to another creature") {
            val from = theirs.filter { it.ward }.maxByOrNull { it.worth }
            val to = wardCandidate()
            val modes = listOf("Ward a creature", "Move a ward")
            val moving = choose(modes) {
                listOf(if (from != null && to != null) 1 else 0) }.firstOrNull() == 1
            if (moving) {
                // keyteki: any creature may be picked; only a warded one has a token to move to another creature.
                val source = pick("hunter-or-hunted-from", mine + theirs) { from } ?: return@custom
                val others = (mine + theirs).filter { it !== source }
                val target = pick("hunter-or-hunted-to", others) { to } ?: return@custom
                if (!source.ward) return@custom
                source.spendWard()
                log("${source.cardId}'s ward moves to ${target.cardId}")
                if (target.ward) target.extraWards++ else ward(target)
            } else {
                pick("hunter-or-hunted", mine + theirs) {
                    to ?: wardCandidate(theirs) }?.let { ward(it) }
            }
        })
        full()
    },
    card("force-field") {
        grantsReap = true
        on("The host gains 'Reap: Ward this creature'", { _, _, card, e ->
            e is CreatureReaped && card.hostId == e.instanceId
        }) { host?.let { ward(it) } }
        full()
    },
    card("encounter-suit") {
        on("Before an action card resolves, ward the host", {
            _, _, _, e -> e is ActionCardPlaying }) {
            host?.let { ward(it) }
        }
        full()
    },
    card("shorty") {
        reap(custom("Enrage Shorty") { enrage(c) })
        full()
    },
    card("mega-shorty") {
        reap(custom("Enrage Mega Shorty") { enrage(c) })
        full()
    },
    card("irestaff") {
        action("Enrage a creature and give it a +1 power counter",
            custom("Enrage a creature, give it a +1 power counter") {
            val chosen = enrageCandidate() ?: return@custom
            enrage(chosen)
            addPower(chosen, 1)
        })
        full()
    },
    card("soul-fiddle") {
        action("Enrage a creature", aimed("Enrage a creature",
            targets = { _, g, _ -> standing(g).filter { !it.enraged } }) {
            enrageCandidate()?.let { enrage(it) } })
        full()
    },
    card("pestering-blow") {
        play(custom("Deal 1D to a creature and enrage it") {
            val chosen = enrageCandidate() ?: return@custom
            damage(chosen, 1)
            enrage(chosen)
        })
        full()
    },
    card("prescriptive-grammarbot") {
        reap(custom("Enrage a creature") { enrageCandidate()?.let { enrage(it) } })
        full()
    },
    card("slimy-jark") {
        on("Fight: enrage the creature Slimy Jark fights", { _, _, card, e ->
            e is FightResolved && e.attackerInstanceId == card.instanceId && !e.attackerDestroyed
        }) {
            val fight = g.currentEvent as? FightResolved ?: return@on
            find(fight.defenderInstanceId)?.let { enrage(it) }
        }
        full()
    }
)

/** The creature Axiom of Grisk wards: our best one that would otherwise die, else our best unwarded one. */
private fun axiomWarded(p: PlayerState): InPlayCard? =
    p.creatures.filter { it.capturedAmber == 0 && !it.ward }.maxByOrNull { it.worth }
        ?: p.creatures.filter { !it.ward }.maxByOrNull { it.worth }

/** The creatures Axiom of Grisk would destroy if it resolved now (the AI reads this). */
private fun axiomVictims(g: com.aember.analyzer.domain.engine.model.GameState, p: PlayerState): List<InPlayCard> {
    val saved = axiomWarded(p)
    return g.players.flatMap { it.creatures }.filter { it.capturedAmber == 0 && it !== saved && !it.ward }
}
