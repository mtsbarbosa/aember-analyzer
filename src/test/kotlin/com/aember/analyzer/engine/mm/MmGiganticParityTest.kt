package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of the gigantic creatures and It's Coming. */
class MmGiganticParityTest {

    private val filler = Array(8) { "dextre" }

    private fun ids(zone: List<String>) = zone.map { CardKey.id(it) }

    /** Untaps a creature that has just entered, as keyteki's `ready()`. */
    private fun Scenario.readyUp(id: String) {
        p1.creature(id).exhausted = false
    }

    private fun deusillus(vararg enemies: String = arrayOf("troll", "narp", "zorg")) = scenario {
        player1 { house(House.SAURIAN); inPlay("senator-shrix"); hand("deusillus", "deusillus2"); deck(*filler) }
        player2 { enemies.forEach { inPlay(it) }; deck(*filler) }
    }.also { it.p2.amber = 5; it.p1.amber = 2 }

    // playing the two halves

    @Test
    fun `one half alone cannot be played`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("deusillus"); discard("deusillus2"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.SAURIAN)
        assertThat(ids(s.playableCards())).isEmpty()
        val other = scenario {
            player1 { house(House.SAURIAN); hand("deusillus2"); discard("deusillus"); deck(*filler) }
            player2 { deck(*filler) }
        }
        other.chooseHouse(House.SAURIAN)
        assertThat(ids(other.playableCards())).isEmpty()
    }

    @Test
    fun `both halves are played as one creature`() {
        val s = deusillus()
        s.chooseHouse(House.SAURIAN)
        assertThat(ids(s.playableCards())).containsExactly("deusillus")
        s.picks("narp")
        s.play("deusillus")
        val it = s.p1.creature("deusillus")
        assertThat(it.power).isEqualTo(20)
        assertThat(it.capturedAmber).isEqualTo(5)
        assertThat(s.p2.amber).isZero()
        assertThat(s.p2.creature("narp").damage).isEqualTo(4) // 5 less one armor, as in keyteki
        assertThat(s.p1.hand).isEmpty()
        assertThat(CardKey.parts(it.key)).containsExactly("deusillus", "deusillus2")
    }

    @Test
    fun `deusillus moves its amber to the supply and damages every enemy when it reaps`() {
        val s = deusillus()
        s.picks("narp")
        s.play("deusillus")
        s.readyUp("deusillus")
        s.reap("deusillus")
        assertThat(s.p1.creature("deusillus").capturedAmber).isEqualTo(4)
        assertThat(s.p2.creature("narp").damage).isEqualTo(6)
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("zorg").damage).isEqualTo(2)
    }

    @Test
    fun `deusillus does the same when it fights`() {
        val s = deusillus()
        s.picks("narp")
        s.play("deusillus")
        s.readyUp("deusillus")
        s.fight("deusillus", "zorg")
        assertThat(s.p1.creature("deusillus").damage).isEqualTo(7)
        assertThat(ids(s.p2.discard)).contains("zorg")
        assertThat(s.p1.creature("deusillus").capturedAmber).isEqualTo(4)
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    @Test
    fun `a destroyed gigantic creature is two cards in the discard pile`() {
        val s = deusillus("narp", "overlord-greking")
        s.picks("narp")
        s.play("deusillus")
        s.p1.creature("deusillus").damage = 19
        s.p2.creature("overlord-greking").ward = true
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.fight("overlord-greking", "deusillus")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("deusillus", "deusillus2")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("senator-shrix")
        assertThat(ids(s.p2.creatures.map { it.cardId })).doesNotContain("deusillus")
    }

    @Test
    fun `a returned gigantic creature is two cards in hand and can be played again`() {
        val s = deusillus()
        s.picks("narp")
        s.play("deusillus")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.p2.hand.add("nature-s-call")
        s.picks("senator-shrix", "deusillus", "narp")
        s.play("nature-s-call")
        assertThat(ids(s.p1.hand)).contains("deusillus", "deusillus2", "senator-shrix")
        s.endTurn()
        s.picks("troll")
        s.play("deusillus")
        assertThat(s.p2.creature("troll").damage).isEqualTo(5)
    }

    @Test
    fun `a gigantic creature goes to the deck as two cards`() {
        val s = deusillus()
        s.picks("narp")
        s.play("deusillus")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.p2.hand.add("lost-in-the-woods")
        s.picks("narp", "zorg")
        s.play("lost-in-the-woods")
        assertThat(ids(s.p1.library)).contains("deusillus", "deusillus2")
        assertThat(s.p1.library).noneMatch { CardKey.isComposed(it) }
    }

    @Test
    fun `an effect cannot play one half from the deck`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("wild-wormhole"); deck("deusillus", "deusillus2") }
            player2 { deck(*filler) }
        }
        s.play("wild-wormhole")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.library).containsExactly("deusillus", "deusillus2")
    }

    @Test
    fun `the icons of the chosen top half resolve`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("deusillus", "deusillus2"); deck(*filler) }
            player2 { inPlay("narp"); deck(*filler) }
        }
        s.enhance("deusillus2", "amber", "amber")
        s.play("deusillus")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.creature("deusillus").power).isEqualTo(20)
    }

    // ultra-gravitron

    private fun gravitron() = scenario {
        player1 { house(House.LOGOS); inPlay("fuzzy-gruen"); hand("ultra-gravitron", "ultra-gravitron2"); deck(*filler) }
        player2 { inPlay("troll"); inPlay("narp"); inPlay("zorg"); artifact("the-warchest"); deck(*filler) }
    }.also { it.p2.amber = 5 }

    @Test
    fun `ultra gravitron has its armor and archives five cards`() {
        val s = gravitron()
        s.play("ultra-gravitron")
        val it = s.p1.creature("ultra-gravitron")
        assertThat(it.power).isEqualTo(10)
        assertThat(it.armor).isEqualTo(3)
        assertThat(s.p1.archives).hasSize(5)
    }

    @Test
    fun `ultra gravitron discards an archived card to purge a creature and resolve its icons`() {
        val s = gravitron()
        s.play("ultra-gravitron")
        s.readyUp("ultra-gravitron")
        s.picks("fuzzy-gruen")
        s.reap("ultra-gravitron")
        assertThat(s.p1.archives).hasSize(4)
        assertThat(s.p1.purged).containsExactly("fuzzy-gruen")
        assertThat(s.p1.amber).isEqualTo(3) // the reap and Fuzzy Gruen's two
    }

    @Test
    fun `ultra gravitron does nothing with empty archives`() {
        val s = gravitron()
        s.play("ultra-gravitron")
        s.readyUp("ultra-gravitron")
        s.p1.archives.clear()
        s.reap("ultra-gravitron")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.creatures).hasSize(3)
    }

    // niffle-kong

    private fun kong(vararg discard: String) = scenario {
        player1 {
            house(House.UNTAMED); inPlay("fuzzy-gruen"); inPlay("niffle-ape")
            hand("niffle-kong", "niffle-kong2"); discard(*discard); deck("niffle-queen", *filler)
        }
        player2 { inPlay("mothergun"); inPlay("zorg"); artifact("the-warchest"); deck(*filler) }
    }.also { it.p2.amber = 5 }

    @Test
    fun `niffle kong fetches niffle creatures from deck and discard pile`() {
        val s = kong("niffle-ape")
        s.play("niffle-kong")
        assertThat(s.p1.hand).containsExactlyInAnyOrder("niffle-ape", "niffle-queen")
        assertThat(s.p1.creature("niffle-kong").power).isEqualTo(12 + s.p1.creature("niffle-kong").powerCounters)
        assertThat(s.p1.creature("niffle-kong").armor).isEqualTo(2)
    }

    @Test
    fun `niffle kong destroys a niffle to deal damage, destroy an artifact and steal`() {
        val s = kong()
        s.play("niffle-kong")
        s.readyUp("niffle-kong")
        s.picks("niffle-ape", "zorg", "the-warchest")
        s.reap("niffle-kong")
        assertThat(ids(s.p1.discard)).contains("niffle-ape")
        assertThat(s.p2.creature("zorg").damage).isEqualTo(3)
        assertThat(s.p2.discard).contains("the-warchest")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // it-s-coming

    @Test
    fun `it's coming fetches either half from deck or discard pile`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("it-s-coming", "deusillus2"); discard("deusillus"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("it-s-coming", house = House.UNTAMED)
        assertThat(s.p1.hand).containsExactlyInAnyOrder("deusillus", "deusillus2")
    }

    // saurian-egg

    @Test
    fun `saurian egg hatches both discarded halves as one creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("saurian-egg"); deck("deusillus", "deusillus2") }
            player2 { deck(*filler) }
        }
        s.chooses("left")
        s.omni("saurian-egg")
        val it = s.p1.creature("deusillus")
        assertThat(it.power).isEqualTo(23)
        assertThat(it.exhausted).isFalse()
        assertThat(s.p1.discard).containsExactly("saurian-egg")
    }

    // taken, archived and purged together

    @Test
    fun `the chosen top half is the one played`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("deusillus", "deusillus2", "deusillus2"); deck(*filler) }
            player2 { inPlay("narp"); deck(*filler) }
        }
        val enhanced = CardKey.of("deusillus2", listOf("amber", "amber"))
        val plain = "deusillus2"
        s.p1.hand[s.p1.hand.indexOf(plain)] = enhanced
        s.game.cardChooser = { _, options -> listOf(options.indexOf(plain)) }
        s.play("deusillus")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p1.hand).containsExactly(enhanced)
    }

    @Test
    fun `an abducting creature takes both halves, which return to their owner's hand`() {
        val s = deusillus("collector-worm")
        s.play("deusillus")
        s.p2.creature("collector-worm").ward = true
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.fight("collector-worm", "deusillus")
        assertThat(ids(s.p2.archives)).containsExactlyInAnyOrder("deusillus", "deusillus2")
        assertThat(ids(s.p2.abductedCardIds)).containsExactlyInAnyOrder("deusillus", "deusillus2")
        assertThat(s.p1.discard).isEmpty()
    }

    @Test
    fun `a trait purge takes both halves`() {
        val s = deusillus()
        s.picks("narp")
        s.play("deusillus")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.p2.hand.add("harvest-time")
        s.chooses("mutant")
        s.play("harvest-time")
        assertThat(ids(s.p1.purged)).containsExactlyInAnyOrder("deusillus", "deusillus2")
    }

    @Test
    fun `fission bloom waits for a card play, not for the icons ultra gravitron resolves`() {
        val s = scenario {
            player1 {
                house(House.LOGOS); inPlay("fuzzy-gruen"); artifact("fission-bloom")
                hand("ultra-gravitron", "ultra-gravitron2"); deck(*filler)
            }
            player2 { inPlay("narp"); deck(*filler) }
        }
        s.play("ultra-gravitron")
        s.readyUp("ultra-gravitron")
        s.action("fission-bloom")
        s.picks("fuzzy-gruen")
        s.reap("ultra-gravitron")
        assertThat(s.p1.purged).containsExactly("fuzzy-gruen")
        assertThat(s.p1.amber).isEqualTo(3) // the reap and Fuzzy Gruen's two, once
    }

    @Test
    fun `niffle kong keeps its niffles when there is nothing to gain`() {
        val s = kong()
        s.play("niffle-kong")
        s.readyUp("niffle-kong")
        s.p2.creatures.clear()
        s.p2.artifacts.clear()
        s.p2.amber = 0
        s.reap("niffle-kong")
        assertThat(s.p1.creatures.map { it.cardId }).contains("niffle-ape")
    }

    @Test
    fun `a gigantic creature taken by hypnobeam can be used, and is archived to its owner`() {
        val s = deusillus("ulyq-megamouth", "vezyma-thinkdrone")
        s.play("deusillus")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.p2.hand.add("hypnobeam")
        s.picks("deusillus")
        s.play("hypnobeam")
        assertThat(s.p2.creatures.map { it.cardId }).contains("deusillus")
        s.p2.creature("deusillus").exhausted = false
        s.picks("deusillus")
        s.reap("vezyma-thinkdrone")
        assertThat(ids(s.p1.archives)).containsExactlyInAnyOrder("deusillus", "deusillus2")
    }

    @Test
    fun `mass abduction takes both halves, and taking the archive returns them to their owner`() {
        val s = deusillus("narp", "zorg")
        s.play("deusillus")
        s.p1.creature("deusillus").damage = 1
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.p2.hand.add("mass-abduction")
        s.picks("deusillus")
        s.play("mass-abduction")
        assertThat(ids(s.p2.archives)).containsExactlyInAnyOrder("deusillus", "deusillus2")
        s.endTurn()
        s.chooseHouse(House.SAURIAN)
        s.endTurn()
        s.chooseHouse(House.MARS)
        TurnPhases.takeArchives(s.game, s.p2)
        assertThat(ids(s.p1.hand)).contains("deusillus", "deusillus2")
    }

    // cases of other cards that waited for gigantic creatures

    @Test
    fun `aemberlution puts one gigantic creature together from the halves in hand`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("ultra-gravitron", "ultra-gravitron2", "dextre"); deck(*filler) }
            player2 {
                hand("deusillus", "deusillus", "deusillus2", "mberlution", "niffle-kong",
                    "senator-shrix", "gebuk")
                deck(*filler)
            }
        }
        s.play("ultra-gravitron")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.play("mberlution")
        assertThat(s.p1.discard).contains("ultra-gravitron", "ultra-gravitron2")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactlyInAnyOrder("senator-shrix", "gebuk", "deusillus")
        assertThat(ids(s.p2.hand)).containsExactlyInAnyOrder("deusillus", "niffle-kong")
    }

    @Test
    fun `fission bloom's extra icon is spent on the card it was for, not on the one ultra gravitron purges`() {
        val s = scenario {
            player1 {
                house(House.LOGOS); artifact("fission-bloom"); archives("helper-bot")
                hand("timetraveller", "ultra-gravitron", "ultra-gravitron2"); deck(*filler)
            }
            player2 { inPlay("batdrone"); deck(*filler) }
        }
        s.play("ultra-gravitron")
        s.readyUp("ultra-gravitron")
        s.action("fission-bloom")
        s.play("timetraveller")
        assertThat(s.p1.amber).isEqualTo(2)
        s.chooses("helper-bot")
        s.picks("timetraveller")
        s.reap("ultra-gravitron")
        assertThat(ids(s.p1.purged)).containsExactly("timetraveller")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `cyber-clone takes the bottom half's power, armor and traits, and purges both halves`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("niffle-kong", "niffle-kong2"); deck(*filler) }
            player2 { hand("cyber-clone"); deck(*filler) }
        }
        s.play("niffle-kong")
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("niffle-kong")
        s.play("cyber-clone")
        val clone = s.p2.creature("cyber-clone")
        assertThat(clone.power).isEqualTo(12)
        assertThat(clone.armor).isEqualTo(2)
        assertThat(clone.traits).contains("mutant", "niffle")
        assertThat(ids(s.p1.purged)).containsExactlyInAnyOrder("niffle-kong", "niffle-kong2")
    }

    @Test
    fun `beware the ides damages a gigantic creature in the center`() {
        val s = scenario {
            player1 {
                house(House.SAURIAN); hand("beware-the-ides", "deusillus", "deusillus2")
                inPlay("galeatops"); inPlay("terrordactyl"); deck(*filler)
            }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.play("deusillus", flank = 1)
        s.p1.creature("deusillus").powerCounters = 4
        s.p1.creature("deusillus").basePower += 4
        s.p1.creature("deusillus").power += 4
        val offered = s.picks("deusillus")
        s.play("beware-the-ides")
        assertThat(offered.single()).containsExactlyInAnyOrder("deusillus", "troll")
        assertThat(s.p1.creature("deusillus").damage).isEqualTo(23)
    }

    @Test
    fun `gebuk does not put half of a gigantic creature into play`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("gebuk"); deck("niffle-kong", *filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.fight("gebuk", "troll")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.discard).containsExactlyInAnyOrder("gebuk", "niffle-kong")
    }
}
