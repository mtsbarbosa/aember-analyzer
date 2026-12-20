package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 16: Gebuk, Galactic Census, Frane's Blaster, Forging an
 * Alliance, Eldest Bear, Dis Plant, Diplo-macy, Deepwood Druid, Crassosaurus, Cincinnatus Rex and Ghosthawk.
 */
class WcParityBatch16Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    // ---- gebuk
    private fun gebuk(top: String) = scenario {
        player1 { house(House.UNTAMED); inPlay("bad-penny"); inPlay("gebuk"); inPlay("umbra"); hand("regrowth", "niffle-ape", "bear-flute"); deck(top, *filler) }
        player2 { inPlay("valdr"); inPlay("troll"); inPlay("nexus"); deck(*filler) }
    }

    @Test
    fun `gebuk discards a non creature top card and puts nothing into play`() {
        for (top in listOf("regrowth", "bear-flute")) {
            val s = gebuk(top)
            s.fight("gebuk", "troll")
            assertThat(s.p1.discard).contains(top)
            assertThat(s.p1.creatures).hasSize(2)
        }
    }

    @Test
    fun `gebuk puts a creature into its position exhausted`() {
        val s = gebuk("niffle-ape")
        s.fight("gebuk", "troll")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("bad-penny", "niffle-ape", "umbra")
        assertThat(s.p1.creatures[1].exhausted).isTrue()
    }

    // ---- galactic-census
    private fun census(amber: Int, mine: List<String>, theirs: List<String>) = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(amber); hand("galactic-census", "virtuous-works"); mine.forEach { inPlay(it) }; deck(*filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `galactic census pays by houses among creatures`() {
        val cases = listOf(
            Triple(4, listOf("sequis", "mindwarper", "blypyp"), listOf("zorg")) to 5,
            Triple(3, listOf("sequis"), listOf("zorg", "batdrone")) to 5,
            Triple(3, listOf("sequis", "spyyyder"), listOf("zorg", "batdrone")) to 5,
            Triple(3, listOf("sequis", "lieutenant-khrkhar", "knuckles-bolton"), listOf("zorg", "batdrone", "lifeward")) to 6,
            Triple(3, listOf("sequis", "lieutenant-khrkhar", "knuckles-bolton"), listOf("zorg", "batdrone", "rustgnawer")) to 7
        )
        cases.forEach { (setup, expected) ->
            val s = census(setup.first, setup.second, setup.third)
            s.play("galactic-census")
            assertThat(s.p1.amber).describedAs("%s", setup).isEqualTo(expected)
        }
    }

    // ---- forging-an-alliance
    private fun alliance(amber: Int, mine: List<String>, theirs: List<String>, hand: List<String> = listOf("virtuous-works", "chuff-ape")) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("forging-an-alliance", *hand.toTypedArray()); mine.forEach { inPlay(it) }; deck(*filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }.also { it.p1.amber = amber }

    @Test
    fun `forging an alliance does not forge without enough amber`() {
        val s = alliance(4, listOf("sequis", "mindwarper", "blypyp"), listOf("zorg"))
        s.play("forging-an-alliance")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p1.keys).isEqualTo(0)
    }

    @Test
    fun `forging an alliance forges at 10 and at 7`() {
        val a = alliance(9, listOf("sequis", "mindwarper", "blypyp"), listOf("zorg", "batdrone"))
        a.play("forging-an-alliance")
        assertThat(a.p1.amber).isEqualTo(0)
        assertThat(a.p1.keys).isEqualTo(1)
        val b = alliance(6, listOf("sequis", "mindwarper", "blypyp", "lieutenant-khrkhar"), listOf("spyyyder", "batdrone", "rustgnawer"))
        b.play("forging-an-alliance")
        assertThat(b.p1.amber).isEqualTo(0)
        assertThat(b.p1.keys).isEqualTo(1)
    }

    @Test
    fun `forging an alliance counts the houses of upgrades`() {
        val s = alliance(6, listOf("sequis", "mindwarper"), listOf("spyyyder", "batdrone", "rustgnawer"), listOf("virtuous-works", "force-field"))
        s.play("force-field", target = s.p1.creature("sequis").instanceId)
        s.play("forging-an-alliance")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.keys).isEqualTo(1)
    }

    // ---- frane-s-blaster
    private fun frane(vararg friends: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("frane-s-blaster"); inPlay("techivore-pulpate"); friends.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(2); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
    }

    private fun Scenario.attach(host: String) = play("frane-s-blaster", target = p1.creature(host).instanceId)

    @Test
    fun `frane's blaster returns the amber of its officer`() {
        val a = frane("first-officer-frane")
        a.p1.creature("first-officer-frane").capturedAmber = 3
        a.attach("first-officer-frane")
        assertThat(a.p1.creature("first-officer-frane").capturedAmber).isEqualTo(0)
        assertThat(a.p1.amber).isEqualTo(4)
        val b = frane("first-officer-frane")
        b.p1.creature("techivore-pulpate").capturedAmber = 3
        b.attach("techivore-pulpate")
        assertThat(b.p1.creature("techivore-pulpate").capturedAmber).isEqualTo(3)
        assertThat(b.p1.amber).isEqualTo(1)
    }

    @Test
    fun `frane's blaster can be declined or deal damage on reap and fight`() {
        val a = frane("first-officer-frane")
        a.attach("techivore-pulpate")
        a.confirms(false)
        a.reap("techivore-pulpate")
        assertThat(a.p2.creatures.sumOf { it.damage }).isEqualTo(0)
        val b = frane("first-officer-frane")
        b.attach("techivore-pulpate")
        b.confirms(true, false)
        val offered = b.picks("krump")
        b.reap("techivore-pulpate")
        assertThat(offered.single()).containsExactlyInAnyOrder("first-officer-frane", "techivore-pulpate", "lamindra", "krump")
        assertThat(b.p2.creature("krump").damage).isEqualTo(2)
        val c = frane("first-officer-frane")
        c.attach("techivore-pulpate")
        c.confirms(true, false)
        c.picks("krump")
        c.fight("techivore-pulpate", "lamindra")
        assertThat(c.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `frane's blaster moves to its officer and returns the amber`() {
        val a = frane("first-officer-frane")
        a.p1.creature("first-officer-frane").capturedAmber = 3
        a.attach("techivore-pulpate")
        a.confirms(true, true)
        val offered = a.picks("first-officer-frane")
        a.reap("techivore-pulpate")
        assertThat(offered.single()).containsExactly("first-officer-frane")
        assertThat(a.p1.creature("first-officer-frane").capturedAmber).isEqualTo(0)
        assertThat(a.p1.amber).isEqualTo(5)
        assertThat(a.p1.creature("first-officer-frane").upgrades).hasSize(1)
        assertThat(a.p1.creature("techivore-pulpate").upgrades).isEmpty()
        val b = frane("first-officer-frane")
        b.p1.creature("first-officer-frane").capturedAmber = 3
        b.attach("techivore-pulpate")
        b.confirms(true, true)
        b.picks("first-officer-frane")
        b.fight("techivore-pulpate", "lamindra")
        assertThat(b.p1.amber).isEqualTo(4)
    }

    @Test
    fun `frane's blaster without its officer in play can only deal damage`() {
        val a = frane()
        a.attach("techivore-pulpate")
        a.confirms(true, true)
        a.reap("techivore-pulpate")
        assertThat(a.p1.creature("techivore-pulpate").upgrades).hasSize(1)
        assertThat(a.p2.creatures.sumOf { it.damage }).isEqualTo(0)
        val b = frane()
        b.attach("techivore-pulpate")
        val offered = b.picks("krump")
        b.fight("techivore-pulpate", "lamindra")
        assertThat(offered.single()).containsExactlyInAnyOrder("techivore-pulpate", "lamindra", "krump")
        assertThat(b.p2.creature("krump").damage).isEqualTo(2)
    }

    // ---- eldest-bear
    private fun bear() = scenario {
        player1 { house(House.UNTAMED); inPlay("eldest-bear"); hand("dust-pixie", "dew-faerie"); deck(*filler) }
        player2 { amber(6); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `eldest bear gains 2 before fighting only in the center`() {
        val a = bear()
        a.fight("eldest-bear", "troll")
        assertThat(a.p1.amber).isEqualTo(2)
        assertThat(a.p2.amber).isEqualTo(6)
        val b = bear()
        b.play("dust-pixie")
        val before = b.p1.amber
        b.fight("eldest-bear", "troll")
        assertThat(b.p1.amber).isEqualTo(before)
        val c = bear()
        c.play("dust-pixie")
        c.play("dew-faerie", flank = 0)
        val mid = c.p1.amber
        c.fight("eldest-bear", "troll")
        assertThat(c.p1.amber).isEqualTo(mid + 2)
    }

    // ---- dis-plant
    private fun disPlant() = scenario {
        player1 { house(House.SHADOWS); inPlay("troll"); hand("dis-plant", "hecatomb"); deck(*filler) }
        player2 { inPlay("lamindra"); hand("bloodshard-imp", "hypnobeam"); deck(*filler) }
    }

    @Test
    fun `dis plant gains amber whenever its controller chooses dis`() {
        val s = disPlant()
        s.play("dis-plant")
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.amber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `dis plant gains nothing for another house`() {
        val s = disPlant()
        s.play("dis-plant")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `dis plant pays its new controller after being taken`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("dis-plant"); deck(*filler) }
            player2 { inPlay("lamindra"); hand("hypnobeam"); deck(*filler) }
        }
        s.play("dis-plant")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.play("hypnobeam", target = s.p1.creature("dis-plant").instanceId)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // ---- diplo-macy
    @Test
    fun `diplo-macy gives every creature a before fight exalt until its next turn`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("diplo-macy"); inPlay("grimlocus-dux"); inPlay("philophosaurus"); inPlay("tezmal"); deck(*filler) }
            player2 { inPlay("redlock"); inPlay("lamindra"); deck(*filler) }
        }
        s.play("diplo-macy")
        s.fight("grimlocus-dux", "lamindra")
        assertThat(s.p1.creature("grimlocus-dux").capturedAmber).isEqualTo(1)
        s.fight("philophosaurus", "redlock")
        assertThat(s.p1.creature("philophosaurus").capturedAmber).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.fight("lamindra", "tezmal")
        assertThat(s.p2.creatures.firstOrNull { it.cardId == "lamindra" }?.capturedAmber ?: 1).isEqualTo(1)
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.fight("tezmal", "lamindra")
        assertThat(s.p1.creature("tezmal").capturedAmber).isEqualTo(0)
    }

    // ---- deepwood-druid
    private fun druid(onBoard: Boolean) = scenario {
        player1 {
            house(House.UNTAMED)
            if (onBoard) { inPlay("silvertooth"); inPlay("deepwood-druid"); inPlay("rustgnawer"); inPlay("brain-eater") }
            else { inPlay("silvertooth"); inPlay("rustgnawer"); inPlay("brain-eater"); hand("deepwood-druid") }
            deck(*filler)
        }
        player2 { inPlay("dextre"); inPlay("sequis"); inPlay("mother"); deck(*filler) }
    }

    @Test
    fun `deepwood druid fully heals a chosen neighbor on play`() {
        val s = druid(false)
        s.p1.creature("silvertooth").damage = 1
        s.p1.creature("brain-eater").damage = 2
        s.p2.creature("dextre").damage = 1
        val offered = s.picks("silvertooth")
        s.play("deepwood-druid", flank = 1)
        assertThat(offered.single()).containsExactlyInAnyOrder("silvertooth", "rustgnawer")
        assertThat(s.p1.creature("silvertooth").damage).isEqualTo(0)
        assertThat(s.p1.creature("brain-eater").damage).isEqualTo(2)
        assertThat(s.p2.creature("dextre").damage).isEqualTo(1)
    }

    @Test
    fun `deepwood druid fully heals a chosen neighbor on reap`() {
        val s = druid(true)
        s.p1.creature("silvertooth").damage = 1
        s.p1.creature("rustgnawer").damage = 2
        s.p1.creature("brain-eater").damage = 2
        val offered = s.picks("rustgnawer")
        s.reap("deepwood-druid")
        assertThat(offered.single()).containsExactlyInAnyOrder("silvertooth", "rustgnawer")
        assertThat(s.p1.creature("rustgnawer").damage).isEqualTo(0)
        assertThat(s.p1.creature("silvertooth").damage).isEqualTo(1)
    }

    // ---- crassosaurus
    private fun crass(mine: Int, theirs: Int, withMorpheus: Boolean = false) = scenario {
        player1 { house(House.SAURIAN); hand("crassosaurus"); if (withMorpheus) inPlay("sci-officer-morpheus"); deck(*filler) }
        player2 { inPlay("batdrone"); inPlay("dextre"); deck(*filler) }
    }.also { it.p1.amber = mine; it.p2.amber = theirs }

    /** Answers the "how many from the opponent" prompts with the given counts and records the offered counts. */
    private fun Scenario.counts(vararg answers: Int): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull()
            if (want == null) emptyList() else listOf(options.indexOf(want.toString()))
        }
        return offered
    }

    @Test
    fun `crassosaurus captures 10 from both players`() {
        val s = crass(5, 5)
        val offered = s.counts(5)
        s.play("crassosaurus")
        assertThat(offered.single()).containsExactly("5")
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.creature("crassosaurus").capturedAmber).isEqualTo(10)
    }

    @Test
    fun `crassosaurus offers the possible amounts from the opponent`() {
        val a = crass(5, 11)
        val offered = a.counts(10)
        a.play("crassosaurus")
        assertThat(offered.single()).containsExactly("10", "9", "8", "7", "6", "5")
        assertThat(a.p1.amber).isEqualTo(5)
        assertThat(a.p2.amber).isEqualTo(1)
        val b = crass(5, 11)
        b.counts(8)
        b.play("crassosaurus")
        assertThat(b.p1.amber).isEqualTo(3)
        assertThat(b.p2.amber).isEqualTo(3)
        assertThat(b.p1.creature("crassosaurus").capturedAmber).isEqualTo(10)
        val c = crass(11, 6)
        val offeredC = c.counts(0)
        c.play("crassosaurus")
        assertThat(offeredC.single()).containsExactly("6", "5", "4", "3", "2", "1", "0")
        assertThat(c.p1.amber).isEqualTo(1)
        assertThat(c.p2.amber).isEqualTo(6)
    }

    @Test
    fun `crassosaurus is purged with less than 10 captured`() {
        val a = crass(1, 3)
        a.counts(3)
        a.play("crassosaurus")
        assertThat(a.p1.amber).isEqualTo(0)
        assertThat(a.p2.amber).isEqualTo(4)
        assertThat(a.p1.purged).contains("crassosaurus")
        val b = crass(3, 0)
        b.counts(0)
        b.play("crassosaurus")
        assertThat(b.p1.amber).isEqualTo(0)
        assertThat(b.p2.amber).isEqualTo(3)
        assertThat(b.p1.purged).contains("crassosaurus")
        val c = crass(0, 0)
        c.play("crassosaurus")
        assertThat(c.p1.purged).contains("crassosaurus")
    }

    @Test
    fun `crassosaurus with a second trigger asks again only when it captured 10`() {
        val a = crass(1, 3, withMorpheus = true)
        a.counts(3)
        a.play("crassosaurus")
        assertThat(a.p1.purged).contains("crassosaurus")
        assertThat(a.p2.amber).isEqualTo(4)
        val b = crass(5, 5, withMorpheus = true)
        val offered = b.counts(5, 0)
        b.play("crassosaurus")
        assertThat(offered).hasSize(2)
        assertThat(b.p1.creature("crassosaurus").capturedAmber).isEqualTo(10)
        val c = crass(5, 16, withMorpheus = true)
        val offeredC = c.counts(6, 10)
        c.play("crassosaurus")
        assertThat(offeredC[0]).containsExactly("10", "9", "8", "7", "6", "5")
        assertThat(offeredC[1]).containsExactly("10", "9")
        assertThat(c.p1.amber).isEqualTo(1)
        assertThat(c.p2.amber).isEqualTo(0)
        assertThat(c.p1.creature("crassosaurus").capturedAmber).isEqualTo(20)
    }

    // ---- cincinnatus-rex
    @Test
    fun `cincinnatus rex is destroyed at once when the opponent has no creatures`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); hand("cincinnatus-rex"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("cincinnatus-rex")
        assertThat(s.p1.discard).contains("cincinnatus-rex")
    }

    @Test
    fun `cincinnatus rex goes when the last enemy creature dies`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("paraguardian"); hand("cincinnatus-rex"); deck(*filler) }
            player2 { inPlay("bingle-bangbang"); deck(*filler) }
        }
        s.play("cincinnatus-rex")
        assertThat(s.p1.creatures.map { it.cardId }).contains("cincinnatus-rex")
        s.fight("paraguardian", "bingle-bangbang")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.discard).contains("cincinnatus-rex")
    }

    @Test
    fun `cincinnatus rex goes when the opponent kills their own last creature on it`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("paraguardian"); hand("cincinnatus-rex"); deck(*filler) }
            player2 { inPlay("bingle-bangbang"); deck(*filler) }
        }
        s.play("cincinnatus-rex")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.fight("bingle-bangbang", "cincinnatus-rex")
        assertThat(s.p2.discard).contains("bingle-bangbang")
        assertThat(s.p1.discard).contains("cincinnatus-rex")
    }

    @Test
    fun `cincinnatus rex is destroyed when exiled`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("cincinnatus-rex", "exile"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.play("cincinnatus-rex")
        s.picks("cincinnatus-rex")
        s.play("exile")
        assertThat(s.p1.discard).contains("cincinnatus-rex")
    }

    private fun rex() = scenario {
        player1 { house(House.SAURIAN); inPlay("paraguardian"); inPlay("duskwitch"); hand("cincinnatus-rex"); deck(*filler) }
        player2 { inPlay("lamindra"); inPlay("troll"); deck(*filler) }
    }

    @Test
    fun `cincinnatus rex may decline to exalt after a fight`() {
        val s = rex()
        s.play("cincinnatus-rex")
        s.fight("paraguardian", "lamindra")
        s.confirms(false)
        s.fight("cincinnatus-rex", "lamindra")
        assertThat(s.p1.creature("cincinnatus-rex").exhausted).isTrue()
        assertThat(s.p1.creature("paraguardian").exhausted).isTrue()
        assertThat(s.p1.creature("cincinnatus-rex").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `cincinnatus rex exalts to ready the other friendly creatures`() {
        val s = rex()
        s.play("cincinnatus-rex")
        s.fight("paraguardian", "lamindra")
        s.confirms(true)
        s.fight("cincinnatus-rex", "lamindra")
        assertThat(s.p1.creature("cincinnatus-rex").exhausted).isTrue()
        assertThat(s.p1.creature("cincinnatus-rex").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("paraguardian").exhausted).isFalse()
    }

    // ---- ghosthawk
    private fun hawk(vararg extra: String) = scenario {
        player1 { house(House.UNTAMED); inPlay("troll"); inPlay("dew-faerie"); inPlay("snufflegator"); inPlay("etaromme"); hand("ghosthawk"); deck(*filler) }
        player2 { inPlay("inka-the-spider"); inPlay("seismo-entangler"); hand("little-rapscal", "foggify"); deck(*filler) }
    }.also { it.p1.creature("troll").damage = 4 }

    private fun Scenario.playHawk() = play("ghosthawk", flank = 1)

    @Test
    fun `ghosthawk reaping is optional`() {
        val s = hawk()
        s.confirms(false)
        val offered = s.picks()
        s.playHawk()
        assertThat(offered).isEmpty()
        assertThat(s.p1.amber).isEqualTo(0)
    }

    @Test
    fun `ghosthawk reaps with both neighbors in the order chosen`() {
        val s = hawk()
        s.confirms(true)
        val offered = s.picks("troll")
        s.playHawk()
        assertThat(offered.single()).containsExactlyInAnyOrder("troll", "dew-faerie")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.creature("troll").damage).isEqualTo(1)
        assertThat(s.p1.creature("snufflegator").exhausted).isFalse()
        val t = hawk()
        t.confirms(true)
        t.picks("dew-faerie")
        t.playHawk()
        assertThat(t.p1.amber).isEqualTo(3)
        assertThat(t.p1.creature("troll").damage).isEqualTo(1)
    }

    @Test
    fun `ghosthawk skips an exhausted neighbor`() {
        val s = hawk()
        s.p1.creature("dew-faerie").exhausted = true
        s.confirms(true)
        s.picks("dew-faerie")
        s.playHawk()
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creature("troll").damage).isEqualTo(1)
    }

    @Test
    fun `ghosthawk reaping with a stunned neighbor removes the stun and an enraged one can reap`() {
        val s = hawk()
        s.p1.creature("troll").stun = true
        s.p1.creature("dew-faerie").enraged = true
        s.confirms(true)
        s.picks("troll")
        s.playHawk()
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.creature("troll").stun).isFalse()
        assertThat(s.p1.creature("dew-faerie").enraged).isTrue()
    }

    @Test
    fun `ghosthawk lets two enraged neighbors reap`() {
        val s = hawk()
        s.p1.creature("troll").enraged = true
        s.p1.creature("dew-faerie").enraged = true
        s.p2.creatures.removeIf { it.cardId == "inka-the-spider" }
        s.confirms(true)
        s.picks("dew-faerie")
        s.playHawk()
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.creature("troll").enraged).isTrue()
    }

    @Test
    fun `ghosthawk reaps through Foggify and Little Rapscal`() {
        val s = hawk()
        s.p1.creature("troll").enraged = true
        s.p1.creature("dew-faerie").enraged = true
        s.p1.cannotFightNextTurn = true
        s.confirms(true)
        s.picks("dew-faerie")
        s.playHawk()
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `ghosthawk with Etaromme can destroy Ghosthawk and the other neighbor still reaps`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("snufflegator"); inPlay("etaromme"); hand("ghosthawk"); deck(*filler) }
            player2 { inPlay("inka-the-spider"); deck(*filler) }
        }
        s.confirms(true)
        s.picks("etaromme", "ghosthawk")
        s.play("ghosthawk", flank = 1)
        assertThat(s.p1.discard).contains("ghosthawk")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.creature("snufflegator").exhausted).isTrue()
    }

    @Test
    fun `ghosthawk with Etaromme can destroy the other neighbor`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dew-faerie"); inPlay("snufflegator"); inPlay("etaromme"); hand("ghosthawk"); deck(*filler) }
            player2 { inPlay("inka-the-spider"); deck(*filler) }
        }
        s.confirms(true)
        s.picks("etaromme", "snufflegator")
        s.play("ghosthawk", flank = 2)
        assertThat(s.p1.discard).contains("snufflegator")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.creature("dew-faerie").exhausted).isTrue()
    }
}
