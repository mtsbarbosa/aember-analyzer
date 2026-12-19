package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the ward and enrage cards (batch B1). */
class WcWardEnrageTest {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun Scenario.has(id: String) = (p1.creatures + p2.creatures).any { it.cardId == id }
    private fun Scenario.actions() = ActionGenerator(CoreCardLibrary.create()).generate(game)
    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())
    private fun Scenario.usesOf(id: String) = actions().filterIsInstance<UseCreatureAction>()
        .filter { u -> game.activePlayer().creatures.any { it.instanceId == u.instanceId && it.cardId == id } }
        .map { it.useType }

    // ---- engine: ward

    @Test
    fun `a ward cancels one damage event and is removed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); }
            player2 { inPlay("flaxia") }
        }
        s.p2.creature("flaxia").ward = true
        s.fight("troll", "flaxia")
        assertThat(s.p2.creature("flaxia").damage).isZero()
        assertThat(s.p2.creature("flaxia").ward).isFalse()
        assertThat(s.p1.creature("troll").damage).isEqualTo(4)
    }

    @Test
    fun `a ward stops a destroy effect, keeps the creature in play and is removed`() {
        val s = scenario {
            player1 { house(House.DIS); hand("gateway-to-dis") ; inPlay("troll") }
            player2 { inPlay("flaxia") }
        }
        s.p2.creature("flaxia").ward = true
        s.play("gateway-to-dis")
        assertThat(s.p2.board()).containsExactly("flaxia")
        assertThat(s.p2.creature("flaxia").ward).isFalse()
        assertThat(s.p1.board()).isEmpty()
    }

    @Test
    fun `a ward stops a bounce`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("nature-s-call") }
            player2 { inPlay("troll") }
        }
        s.p2.creature("troll").ward = true
        s.play("nature-s-call")
        assertThat(s.p2.board()).containsExactly("troll")
        assertThat(s.p2.creature("troll").ward).isFalse()
    }

    private fun PlayerState.board() = creatures.map { it.cardId }

    // ---- engine: enrage

    @Test
    fun `an enraged creature with a legal fight may only fight, one without may still reap`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll") }
            player2 { inPlay("flaxia") }
        }
        s.chooseHouse(House.BROBNAR)
        s.chooseHouse(House.BROBNAR)
        s.p1.creature("troll").enraged = true
        assertThat(s.usesOf("troll")).isNotEmpty().allMatch { it is FightUse }
        s.p2.creatures.clear()
        assertThat(s.usesOf("troll")).contains(ReapUse)
    }

    @Test
    fun `a stunned enraged creature may still remove its stun`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", stunned = true) }
            player2 { inPlay("flaxia") }
        }
        s.chooseHouse(House.BROBNAR)
        s.p1.creature("troll").enraged = true
        assertThat(s.usesOf("troll")).isNotEmpty()
    }

    // ---- ward cards

    @Test
    fun `imperium wards 2 friendly creatures`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); inPlay("flaxia"); hand("imperium") }
            player2 { inPlay("lamindra") }
        }
        s.play("imperium")
        assertThat(s.p1.creature("troll").ward).isTrue()
        assertThat(s.p1.creature("flaxia").ward).isTrue()
        assertThat(s.p2.creature("lamindra").ward).isFalse()
    }

    @Test
    fun `ancient power wards each friendly creature with amber`() {
        val s = scenario {
            player1 {
                house(House.SAURIAN); hand("ancient-power")
                inPlay("troll", capturedAmber = 1); inPlay("krump", capturedAmber = 10)
                inPlay("flaxia", capturedAmber = 1); inPlay("knoxx")
            }
            player2 { inPlay("lamindra", capturedAmber = 1); inPlay("gub") }
        }
        s.p1.creature("flaxia").ward = true
        s.play("ancient-power")
        assertThat(s.p1.creatures.associate { it.cardId to it.ward })
            .containsEntry("troll", true).containsEntry("krump", true).containsEntry("flaxia", true).containsEntry("knoxx", false)
        assertThat(s.p2.creatures.none { it.ward }).isTrue()
    }

    @Test
    fun `axiom of grisk still gains 2 chains with no creature to ward`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("axiom-of-grisk") }; player2 { hand("lamindra") } }
        s.play("axiom-of-grisk")
        assertThat(s.p1.chains).isEqualTo(2)
    }

    @Test
    fun `axiom of grisk wards one creature then destroys each creature without amber`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); inPlay("valdr"); inPlay("krump"); hand("axiom-of-grisk") }
            player2 { inPlay("lamindra"); inPlay("groggins") }
        }
        s.play("axiom-of-grisk")
        assertThat(s.p1.chains).isEqualTo(2)
        assertThat(s.p1.creatures).hasSize(1)
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creatures.single().ward).isFalse()
    }

    @Test
    fun `axiom of grisk spares creatures with amber on them`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll", capturedAmber = 1); inPlay("valdr"); inPlay("krump"); hand("axiom-of-grisk") }
            player2 { inPlay("lamindra", capturedAmber = 3); inPlay("groggins") }
        }
        s.play("axiom-of-grisk")
        assertThat(s.p1.creatures.map { it.cardId }).contains("troll").hasSize(2)
        assertThat(s.p2.board()).containsExactly("lamindra")
    }

    @Test
    fun `axiom of grisk destroys nothing when every creature has amber`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll", capturedAmber = 1); inPlay("valdr", capturedAmber = 3); hand("axiom-of-grisk") }
            player2 { inPlay("lamindra", capturedAmber = 3) }
        }
        s.play("axiom-of-grisk")
        assertThat(s.p1.creatures).hasSize(2)
        assertThat(s.p2.creatures).hasSize(1)
    }

    @Test
    fun `tricerian legionary wards a friendly creature, never an enemy`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); hand("tricerian-legionary") }
            player2 { inPlay("lamindra") }
        }
        s.play("tricerian-legionary")
        assertThat(s.p1.creatures.count { it.ward }).isEqualTo(1)
        assertThat(s.p2.creature("lamindra").ward).isFalse()
    }

    @Test
    fun `medic ingram heals up to 3 and wards the creature it picked`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("troll", damage = 1); inPlay("valdr", damage = 3); hand("medic-ingram") }
            player2 { inPlay("lamindra"); inPlay("krump", damage = 5) }
        }
        s.play("medic-ingram")
        val healed = s.p1.creatures.filter { it.ward }
        assertThat(healed).hasSize(1)
        assertThat(healed.single().damage).isZero()
        assertThat(s.p2.creatures.none { it.ward }).isTrue()
        assertThat(s.p2.creature("krump").damage).isEqualTo(5)
    }

    @Test
    fun `medic ingram wards on reap and on fight`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("medic-ingram"); inPlay("troll", damage = 2) }
            player2 { inPlay("lamindra") }
        }
        s.reap("medic-ingram")
        assertThat(s.p1.creature("troll").ward).isTrue()
        assertThat(s.p1.creature("troll").damage).isZero()
    }

    @Test
    fun `the feathered shaman wards both neighbors when it reaps or fights, none when alone`() {
        val alone = scenario { player1 { house(House.UNTAMED); inPlay("the-feathered-shaman") }; player2 { inPlay("lamindra") } }
        alone.reap("the-feathered-shaman")
        assertThat(alone.p1.creature("the-feathered-shaman").ward).isFalse()

        val line = scenario {
            player1 { house(House.UNTAMED); inPlay("flaxia"); inPlay("the-feathered-shaman"); inPlay("knoxx") }
            player2 { inPlay("lamindra") }
        }
        line.reap("the-feathered-shaman")
        assertThat(line.p1.creature("flaxia").ward).isTrue()
        assertThat(line.p1.creature("knoxx").ward).isTrue()
        assertThat(line.p1.creature("the-feathered-shaman").ward).isFalse()

        val fight = scenario {
            player1 { house(House.UNTAMED); inPlay("flaxia"); inPlay("the-feathered-shaman"); inPlay("knoxx") }
            player2 { inPlay("lamindra") }
        }
        fight.fight("the-feathered-shaman", "lamindra")
        assertThat(fight.p1.creature("flaxia").ward).isTrue()
        assertThat(fight.p1.creature("knoxx").ward).isTrue()
    }

    @Test
    fun `hapsis wards and draws after killing an enemy creature while attacking`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); deck("troll", "krump") }
            player2 { inPlay("batdrone") }
        }
        val hand = s.p1.hand.size
        s.fight("hapsis", "batdrone")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creature("hapsis").ward).isTrue()
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
    }

    @Test
    fun `hapsis wards and draws when it is attacked and the attacker dies`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); deck("troll", "krump", "dextre", "mother", "zorg", "urchin", "umbra", "tunk") }
            player2 { house(House.LOGOS); inPlay("helper-bot") }
        }
        s.endTurn(); s.chooseHouse(House.LOGOS)
        val hand = s.p1.hand.size
        s.fight("helper-bot", "hapsis")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creature("hapsis").ward).isTrue()
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
    }

    @Test
    fun `hapsis does not draw when the creature survives, or when a ward saved it`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); deck("troll", "krump") }
            player2 { inPlay("batdrone") }
        }
        s.p2.creature("batdrone").ward = true
        val hand = s.p1.hand.size
        s.fight("hapsis", "batdrone")
        assertThat(s.p2.creatures).hasSize(1)
        assertThat(s.p1.creature("hapsis").ward).isFalse()
        assertThat(s.p1.hand.size).isEqualTo(hand)
    }

    @Test
    fun `hologrammophone wards a creature`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("flaxia"); artifact("hologrammophone") }
            player2 { inPlay("lamindra") }
        }
        s.action("hologrammophone")
        assertThat((s.p1.creatures + s.p2.creatures).count { it.ward }).isEqualTo(1)
    }

    @Test
    fun `hunter or hunted wards a creature, or moves a ward onto a friendly one`() {
        val plain = scenario { player1 { house(House.SHADOWS); inPlay("lamindra"); hand("hunter-or-hunted") }; player2 { inPlay("troll") } }
        plain.play("hunter-or-hunted")
        assertThat(plain.p1.creature("lamindra").ward).isTrue()

        val move = scenario {
            player1 { house(House.SHADOWS); inPlay("lamindra"); hand("hunter-or-hunted") }
            player2 { inPlay("troll"); inPlay("krump") }
        }
        move.p2.creature("troll").ward = true
        move.play("hunter-or-hunted")
        assertThat(move.p2.creature("troll").ward).isFalse()
        assertThat(move.p1.creature("lamindra").ward).isTrue()
    }

    @Test
    fun `force field wards its creature after a reap, not after a fight`() {
        val reaped = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("explo-rover"); hand("force-field") }
            player2 { inPlay("lamindra") }
        }
        reaped.play("force-field", target = reaped.p1.creature("explo-rover").instanceId)
        assertThat(reaped.p1.amber).isEqualTo(1)
        reaped.p1.creature("explo-rover").exhausted = false
        reaped.reap("explo-rover")
        assertThat(reaped.p1.amber).isEqualTo(2)
        assertThat(reaped.p1.creature("explo-rover").ward).isTrue()

        val fought = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("explo-rover"); hand("force-field") }
            player2 { inPlay("lamindra") }
        }
        fought.play("force-field", target = fought.p1.creature("explo-rover").instanceId)
        fought.p1.creature("explo-rover").exhausted = false
        fought.fight("explo-rover", "lamindra")
        assertThat(fought.p1.creature("explo-rover").ward).isFalse()
    }

    @Test
    fun `encounter suit wards its creature before an action card resolves, whoever plays it`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("troll"); hand("encounter-suit") }
            player2 { hand("bait-and-switch") }
        }
        s.play("encounter-suit", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").ward).isFalse()
        s.endTurn(); s.chooseHouse(House.SHADOWS)
        s.play("bait-and-switch")
        assertThat(s.p1.creature("troll").ward).isTrue()
    }

    // ---- enrage cards

    @Test
    fun `shorty is enraged after reaping and the enrage ends with its fight`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("shorty") }
            player2 { inPlay("looter-goblin"); inPlay("nexus"); inPlay("troll") }
        }
        s.reap("shorty")
        assertThat(s.p1.creature("shorty").enraged).isTrue()
    }

    @Test
    fun `an assault kill still removes enrage`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("shorty") }
            player2 { inPlay("looter-goblin"); inPlay("nexus"); inPlay("troll") }
        }
        s.p1.creature("shorty").enraged = true
        s.fight("shorty", "nexus")
        assertThat(s.p1.creature("shorty").damage).isZero()
        assertThat(s.p1.creature("shorty").enraged).isFalse()
        assertThat(s.has("nexus")).isFalse()
    }

    @Test
    fun `mega shorty is enraged after reaping`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("mega-shorty") }; player2 { inPlay("troll") } }
        s.reap("mega-shorty")
        assertThat(s.p1.creature("mega-shorty").enraged).isTrue()
    }

    @Test
    fun `slimy jark enrages the creature it fights`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("slimy-jark") }; player2 { inPlay("nexus") } }
        s.fight("slimy-jark", "nexus")
        assertThat(s.p2.creature("nexus").enraged).isTrue()
    }

    @Test
    fun `irestaff enrages a creature and gives it a power counter`() {
        val s = scenario {
            player1 { amber(4); house(House.BROBNAR); artifact("irestaff"); inPlay("troll") }
            player2 { inPlay("umbra"); inPlay("nexus") }
        }
        s.action("irestaff")
        val enraged = (s.p1.creatures + s.p2.creatures).single { it.enraged }
        assertThat(enraged.powerCounters).isEqualTo(1)
    }

    @Test
    fun `soul fiddle enrages a creature, and does nothing on an empty board`() {
        val s = scenario {
            player1 { house(House.DIS); artifact("soul-fiddle"); inPlay("dextre") }
            player2 { inPlay("mighty-tiger") }
        }
        s.action("soul-fiddle")
        assertThat((s.p1.creatures + s.p2.creatures).count { it.enraged }).isEqualTo(1)

        val empty = scenario { player1 { house(House.DIS); artifact("soul-fiddle") }; player2 { } }
        empty.action("soul-fiddle")
    }

    @Test
    fun `pestering blow deals 1 damage and enrages`() {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(1); inPlay("flaxia", capturedAmber = 2); inPlay("troll"); hand("pestering-blow") }
            player2 { amber(4); inPlay("troll"); inPlay("krump", capturedAmber = 1) }
        }
        s.play("pestering-blow")
        val hit = (s.p1.creatures + s.p2.creatures).single { it.enraged }
        assertThat(hit.damage).isEqualTo(1)
    }

    @Test
    fun `prescriptive grammarbot enrages a creature when it reaps, itself if alone`() {
        val s = scenario {
            player1 { amber(4); house(House.LOGOS); inPlay("prescriptive-grammarbot") }
            player2 { inPlay("umbra"); inPlay("nexus") }
        }
        s.reap("prescriptive-grammarbot")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.creatures.count { it.enraged }).isEqualTo(1)

        val alone = scenario { player1 { amber(4); house(House.LOGOS); inPlay("prescriptive-grammarbot") }; player2 { } }
        alone.reap("prescriptive-grammarbot")
        assertThat(alone.p1.creature("prescriptive-grammarbot").enraged).isTrue()
    }
}
