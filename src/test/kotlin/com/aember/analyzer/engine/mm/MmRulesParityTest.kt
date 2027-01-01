package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of the Mass Mutation cards that change a rule. */
class MmRulesParityTest {

    // access-denied, detention-coil

    @Test
    fun `access denied stops the creature reaping`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("cxo-taber"); hand("access-denied") }
            player2 { amber(1); inPlay("umbra") }
        }
        s.attach("access-denied", "cxo-taber", House.STAR_ALLIANCE)
        assertThat(s.p1.creature("cxo-taber").upgrades.map { it.cardId }).containsExactly("access-denied")
        assertThat(s.canReap(s.p1.creature("cxo-taber"))).isFalse()
        assertThat(s.canFight(s.p1.creature("cxo-taber"))).isTrue()
    }

    @Test
    fun `detention coil stops the creature fighting`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("explo-rover"); inPlay("medic-ingram"); hand("detention-coil") }
            player2 { inPlay("lamindra") }
        }
        s.attach("detention-coil", "medic-ingram", House.STAR_ALLIANCE)
        assertThat(s.canReap(s.p1.creature("medic-ingram"))).isTrue()
        assertThat(s.canFight(s.p1.creature("medic-ingram"))).isFalse()
    }

    // shoulder-id

    private fun shoulderId() = scenario {
        player1 {
            amber(3); house(House.UNTAMED); inPlay("fuzzy-gruen"); inPlay("tantadlin"); inPlay("ancient-bear")
            hand("way-of-the-porcupine"); deck(*filler)
        }
        player2 { amber(4); inPlay("shoulder-id"); deck(*filler) }
    }

    @Test
    fun `shoulder id cannot fight`() {
        val s = shoulderId()
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.canReap(s.p2.creature("shoulder-id"))).isTrue()
        assertThat(s.canFight(s.p2.creature("shoulder-id"))).isFalse()
    }

    @Test
    fun `shoulder id steals instead of dealing defense damage`() {
        val s = shoulderId()
        s.fight("fuzzy-gruen", "shoulder-id")
        assertThat(s.p1.creature("fuzzy-gruen").damage).isZero()
        assertThat(s.p2.creature("shoulder-id").damage).isEqualTo(5)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `shoulder id steals once for hazardous and once for defense damage`() {
        val s = shoulderId()
        s.attach("way-of-the-porcupine", "shoulder-id", House.UNTAMED)
        s.fight("fuzzy-gruen", "shoulder-id")
        assertThat(s.p1.creature("fuzzy-gruen").damage).isZero()
        assertThat(s.p2.creature("shoulder-id").damage).isEqualTo(5)
        assertThat(s.p1.amber).isEqualTo(1 + 1)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `shoulder id steals nothing when assault kills it`() {
        val s = shoulderId()
        s.p2.creature("shoulder-id").damage = 5
        s.fight("ancient-bear", "shoulder-id")
        assertThat(s.p1.creature("ancient-bear").damage).isZero()
        assertThat(s.p2.discard).contains("shoulder-id")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `shoulder id steals from a warded attacker and leaves the ward`() {
        val s = shoulderId()
        s.p1.creature("fuzzy-gruen").ward = true
        s.fight("fuzzy-gruen", "shoulder-id")
        assertThat(s.p1.creature("fuzzy-gruen").ward).isTrue()
        assertThat(s.p1.creature("fuzzy-gruen").damage).isZero()
        assertThat(s.p2.creature("shoulder-id").damage).isEqualTo(5)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `shoulder id steals once when mindworm attacks it`() {
        val s = scenario {
            player1 { amber(4); house(House.MARS); inPlay("troll"); inPlay("mindworm"); inPlay("eyegor") }
            player2 { amber(2); inPlay("batdrone"); inPlay("shoulder-id"); inPlay("umbra") }
        }
        s.fight("mindworm", "shoulder-id")
        // the neighbors die to Mindworm's damage; the one steal is for the defense damage
        assertThat(s.p2.board()).containsExactly("shoulder-id")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // saurian-egg

    private fun egg(vararg top: String, configure: com.aember.analyzer.engine.support.Scenario.() -> Unit = {}) = scenario {
        player1 {
            house(House.SAURIAN); inPlay("saurian-egg"); inPlay("tantadlin"); inPlay("gargantodon", exhausted = false)
            deck(*top)
        }
        player2 { amber(1); inPlay("tantadlin"); hand("ember-imp") }
    }.also { it.configure() }

    private fun scenarioEgg(vararg top: String) = scenario {
        player1 { house(House.SAURIAN); inPlay("saurian-egg"); deck(*top) }
        player2 { amber(1); inPlay("tantadlin") }
    }

    @Test
    fun `saurian egg can neither reap nor fight`() {
        val s = egg()
        s.chooseHouse(House.SAURIAN)
        assertThat(s.canReap(s.p1.creature("saurian-egg"))).isFalse()
        assertThat(s.canFight(s.p1.creature("saurian-egg"))).isFalse()
    }

    @Test
    fun `saurian egg stays when it discards no saurian creature`() {
        val s = scenarioEgg("tantadlin", "troll")
        s.omni("saurian-egg")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("tantadlin", "troll")
        assertThat(s.p1.board()).containsExactly("saurian-egg")
    }

    @Test
    fun `saurian egg hatches a saurian creature ready with three power counters`() {
        val s = scenarioEgg("gargantodon", "tantadlin")
        s.chooses("left")
        s.omni("saurian-egg")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("tantadlin", "saurian-egg")
        assertThat(s.p1.board()).containsExactly("gargantodon")
        assertThat(s.p1.creature("gargantodon").exhausted).isFalse()
        assertThat(s.p1.creature("gargantodon").power).isEqualTo(19)
    }

    @Test
    fun `saurian egg with an almost empty deck`() {
        val one = scenarioEgg("troll")
        one.omni("saurian-egg")
        assertThat(one.p1.discard).containsExactly("troll")
        assertThat(one.p1.board()).containsExactly("saurian-egg")

        val none = scenarioEgg()
        none.omni("saurian-egg")
        assertThat(none.p1.board()).containsExactly("saurian-egg")

        val creature = scenarioEgg("gargantodon")
        creature.omni("saurian-egg")
        assertThat(creature.p1.board()).containsExactly("gargantodon")
        assertThat(creature.p1.discard).containsExactly("saurian-egg")
    }

    @Test
    fun `saurian egg hatches two creatures`() {
        val s = scenarioEgg("gargantodon", "paraguardian")
        s.omni("saurian-egg")
        assertThat(s.p1.creature("gargantodon").power).isEqualTo(19)
        assertThat(s.p1.creature("paraguardian").power).isEqualTo(9)
        assertThat(s.p1.creatures.map { it.exhausted }).containsOnly(false)
        assertThat(s.p1.discard).containsExactly("saurian-egg")
    }

    @Test
    fun `a warded saurian egg stays`() {
        val s = scenarioEgg("gargantodon", "paraguardian")
        s.p1.creature("saurian-egg").ward = true
        s.omni("saurian-egg")
        assertThat(s.p1.board()).contains("saurian-egg", "gargantodon", "paraguardian")
    }

    @Test
    fun `a lone gigantic half stays in the discard pile and the egg is destroyed`() {
        val s = scenarioEgg("gargantodon", "deusillus")
        s.omni("saurian-egg")
        assertThat(s.p1.board()).containsExactly("gargantodon")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("deusillus", "saurian-egg")

        val other = scenarioEgg("tantadlin", "deusillus")
        other.omni("saurian-egg")
        assertThat(other.p1.board()).isEmpty()
        assertThat(other.p1.discard).containsExactlyInAnyOrder("tantadlin", "deusillus", "saurian-egg")
    }

    // ardent-hero

    private fun ardentHero() = scenario {
        player1 {
            house(House.UNTAMED); amber(1); inPlay("ancient-bear"); inPlay("tantadlin"); inPlay("cephaloist")
            inPlay("pismire"); inPlay("dark-faerie"); inPlay("bramble-lynx")
            hand("sacro-beast", "dino-beast", "lupo-the-scarred"); deck(*filler)
        }
        player2 { amber(4); inPlay("ardent-hero"); deck(*filler) }
    }.also { it.enhance("sacro-beast", "damage") }

    private fun com.aember.analyzer.engine.support.Scenario.hero() = (p2.creatures + p1.creatures).single { it.cardId == "ardent-hero" }

    @Test
    fun `ardent hero takes no damage from creatures with power 5 or more or mutants`() {
        for (attacker in listOf("ancient-bear", "tantadlin")) {
            val s = ardentHero()
            s.fight(attacker, "ardent-hero")
            assertThat(s.p1.creature(attacker).damage).isEqualTo(4)
            assertThat(s.hero().damage).isZero()
        }
        val s = ardentHero()
        s.fight("pismire", "ardent-hero")
        assertThat(s.p1.discard).contains("pismire")
        assertThat(s.hero().damage).isZero()
    }

    @Test
    fun `ardent hero takes damage from small creatures that are not mutants`() {
        val s = ardentHero()
        s.fight("bramble-lynx", "ardent-hero")
        assertThat(s.hero().damage).isEqualTo(3)
    }

    @Test
    fun `ardent hero takes damage from a bonus icon`() {
        val s = ardentHero()
        s.picks("ardent-hero")
        s.play("sacro-beast")
        assertThat(s.hero().damage).isEqualTo(1)
    }

    @Test
    fun `ardent hero takes no damage from the play effect of a big or mutant creature`() {
        val big = ardentHero()
        big.picks("ardent-hero")
        big.play("lupo-the-scarred")
        assertThat(big.hero().damage).isZero()

        val mutant = ardentHero()
        mutant.picks("dino-beast", "ardent-hero")
        mutant.play("dino-beast")
        assertThat(mutant.hero().damage).isZero()
    }

    @Test
    fun `ardent hero attacking is protected the same way`() {
        val big = ardentHero()
        big.endTurn()
        big.fight("ardent-hero", "ancient-bear", House.SANCTUM)
        assertThat(big.p1.creature("ancient-bear").damage).isEqualTo(4)
        assertThat(big.hero().damage).isZero()

        val small = ardentHero()
        small.endTurn()
        small.fight("ardent-hero", "bramble-lynx", House.SANCTUM)
        assertThat(small.p1.discard).contains("bramble-lynx")
        assertThat(small.hero().damage).isEqualTo(3)
    }

    @Test
    fun `ardent hero takes no before fight damage from a big creature`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("cowfyne") }
            player2 { inPlay("ardent-hero"); inPlay("champion-anaphiel"); inPlay("shooler") }
        }
        s.fight("cowfyne", "champion-anaphiel")
        assertThat(s.p2.creature("ardent-hero").damage).isZero()
        assertThat(s.p2.creature("shooler").damage).isEqualTo(2)
    }

    // drecker

    private fun drecker() = scenario {
        player1 { house(House.DIS); inPlay("snarette"); inPlay("drecker"); hand("ortannu-s-binding", "drecker"); deck(*filler) }
        player2 { amber(3); inPlay("troll"); inPlay("bad-penny"); deck(*filler) }
    }

    @Test
    fun `drecker takes the fight damage its neighbor takes`() {
        val s = drecker()
        s.fight("snarette", "bad-penny")
        assertThat(s.p1.creature("snarette").damage).isEqualTo(1)
        assertThat(s.p1.creature("drecker").damage).isEqualTo(1)
    }

    @Test
    fun `drecker takes no damage from effects`() {
        val s = drecker()
        s.picks("snarette")
        s.play("ortannu-s-binding")
        assertThat(s.p1.creature("drecker").damage).isZero()
    }

    @Test
    fun `drecker steals when it reaps`() {
        val s = drecker()
        s.reap("drecker")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `two dreckers copy damage once`() {
        val s = drecker()
        s.play("drecker")
        s.fight("drecker", "bad-penny")
        assertThat(s.p1.creatures.filter { it.cardId == "drecker" }.map { it.damage }).containsExactly(1, 1)
    }

    @Test
    fun `drecker takes what gets past armor, whatever its own armor or ward`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM); inPlay("snarette"); inPlay("drecker"); inPlay("drecker"); inPlay("gub"); inPlay("drecker")
                hand("protect-the-weak"); deck(*filler)
            }
            player2 { amber(3); inPlay("abond-the-armorsmith"); deck(*filler) }
        }
        val warded = s.p1.creatures[4].also { it.ward = true }
        s.endTurn()
        s.fight("abond-the-armorsmith", "gub", House.SANCTUM)
        assertThat(s.p1.creatures.first { it.cardId == "gub" }.damage).isEqualTo(3)
        assertThat(s.p1.creatures[1].damage).isZero()
        assertThat(s.p1.creatures[2].damage).isEqualTo(3)
        assertThat(warded.damage).isEqualTo(3)
        assertThat(warded.ward).isTrue()
    }

    @Test
    fun `a soulkeeper on drecker answers a death by copied damage`() {
        val s = scenario {
            player1 { amber(2); house(House.DIS); inPlay("charette"); inPlay("drecker"); hand("soulkeeper"); deck(*filler) }
            player2 { inPlay("dodger"); deck(*filler) }
        }
        s.attach("soulkeeper", "drecker", House.DIS)
        s.p1.creature("drecker").damage = 0
        s.endTurn()
        s.fight("dodger", "charette", House.SHADOWS)
        assertThat(s.p1.discard).contains("charette", "drecker", "soulkeeper")
        assertThat(s.p2.discard).contains("dodger")
    }

    // lucky-dice

    private fun luckyDice() = scenario {
        player1 {
            house(House.SHADOWS); artifact("lucky-dice"); inPlay("lamindra"); inPlay("dodger"); inPlay("mutant-cutpurse")
            amber(1); deck(*filler)
        }
        player2 {
            amber(1); inPlay("troll"); inPlay("bingle-bangbang"); inPlay("gamgee"); inPlay("charette")
            hand("brammo", "ballcano"); deck(*filler)
        }
    }

    @Test
    fun `lucky dice does nothing on its user's turn`() {
        val s = luckyDice()
        s.omni("lucky-dice")
        assertThat(s.p1.discard).contains("lucky-dice")
        s.fight("dodger", "bingle-bangbang")
        assertThat(s.p1.creature("dodger").damage).isEqualTo(2)
    }

    @Test
    fun `lucky dice protects friendly creatures for the opponent's next turn only`() {
        val s = luckyDice()
        s.omni("lucky-dice")
        s.endTurn()
        s.play("ballcano", house = House.BROBNAR)
        s.play("brammo", house = House.BROBNAR)
        assertThat(s.p2.discard).contains("bingle-bangbang")
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
        assertThat(s.p1.creatures.map { it.damage }).containsExactly(0, 0, 0)
        s.endTurn()
        s.fight("dodger", "troll", House.SHADOWS)
        assertThat(s.p1.discard).contains("dodger")
    }

    // the-pale-star

    @Test
    fun `the pale star leaves every creature with 1 power and no armor until the turn ends`() {
        val s = scenario {
            player1 {
                amber(4); house(House.SANCTUM); artifact("the-pale-star"); inPlay("spyyyder"); inPlay("gub"); inPlay("lion-bautrem")
                inPlay("wrath"); deck(*filler)
            }
            player2 {
                amber(5); artifact("haedroth-s-wall"); inPlay("baldric-the-bold"); inPlay("bulwark"); inPlay("sequis")
                inPlay("gatekeeper"); deck(*filler)
            }
        }
        s.omni("the-pale-star")
        assertThat(s.p1.discard).contains("the-pale-star")
        val all = s.p1.creatures + s.p2.creatures
        assertThat(all.map { it.power }).containsOnly(1)
        assertThat(all.map { it.armor }).containsOnly(0)
        s.endTurn()
        assertThat(s.p1.creature("wrath").power).isGreaterThan(1)
    }

    // etan-s-jar

    private fun jar() = scenario {
        player1 { amber(2); house(House.DIS); hand("etan-s-jar"); inPlay("gamgee"); inPlay("troll"); deck(*filler) }
        player2 { amber(2); inPlay("knuckles-bolton"); hand("bad-penny"); deck(*filler) }
    }

    @Test
    fun `etan's jar stops the named card being played while it is in play`() {
        val s = jar()
        s.chooses("bad-penny")
        s.play("etan-s-jar")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.playableCards()).doesNotContain("bad-penny")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.playableCards()).doesNotContain("bad-penny")
        s.p1.artifacts.clear()
        assertThat(s.playableCards()).contains("bad-penny")
    }

    // cephaloist

    @Test
    fun `cephaloist stops stealing only while its controller has 4 amber`() {
        for ((held, after) in listOf(3 to 2, 4 to 4, 6 to 6)) {
            val s = scenario {
                player1 { house(House.UNTAMED); inPlay("cephaloist"); deck(*filler) }
                player2 { hand("urchin"); deck(*filler) }
            }
            // set after the start of turn, which would forge with 6
            s.p1.amber = held
            s.endTurn()
            s.play("urchin", house = House.SHADOWS)
            assertThat(s.p1.amber).isEqualTo(after)
            assertThat(s.p2.amber).isEqualTo(held - after)
        }
    }

    // purifier-of-souls

    @Test
    fun `purifier of souls stops Destroyed abilities`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("sacro-fiend"); inPlay("purifier-of-souls") }
            player2 { amber(2); inPlay("troll") }
        }
        s.fight("sacro-fiend", "troll")
        assertThat(s.p1.discard).contains("sacro-fiend")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `lucky dice works for whoever takes control of it`() {
        val s = luckyDice()
        s.p2.hand.add("sneklifter")
        s.endTurn()
        s.picks("lucky-dice")
        s.play("sneklifter", house = House.SHADOWS)
        s.omni("lucky-dice")
        assertThat(s.p1.discard).contains("lucky-dice")
        s.fight("gamgee", "mutant-cutpurse")
        assertThat(s.p2.discard).contains("gamgee")
        s.endTurn()
        s.fight("dodger", "troll", House.SHADOWS)
        assertThat(s.p1.discard).contains("dodger")
        assertThat(s.p2.creature("troll").damage).isZero()
        s.endTurn()
        s.play("ballcano", house = House.BROBNAR)
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
    }

    @Test
    fun `the pale star also reduces copies`() {
        val s = scenario {
            player1 {
                amber(4); house(House.LOGOS); inPlay("spyyyder"); inPlay("gub"); inPlay("lion-bautrem"); inPlay("wrath")
                hand("mimic-gel", "cyber-clone"); deck(*filler)
            }
            player2 { amber(5); artifact("the-pale-star"); deck(*filler) }
        }
        s.picks("wrath", "wrath")
        s.play("mimic-gel")
        s.play("cyber-clone")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.omni("the-pale-star")
        assertThat(s.p1.creatures.map { it.power }).containsOnly(1)
        assertThat(s.p1.creatures.map { it.armor }).containsOnly(0)
    }

    @Test
    fun `ardent hero takes damage from an action card`() {
        // the spec divides First Blood's damage by hand; the sim splits it greedily, so another action stands in
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("cxo-taber"); hand("particle-sweep") }
            player2 { inPlay("ardent-hero") }
        }
        s.picks("ardent-hero")
        s.play("particle-sweep")
        assertThat(s.p2.creature("ardent-hero").damage).isEqualTo(2)
    }

    private fun bigAttackers() = scenario {
        player1 {
            house(House.BROBNAR); inPlay("rock-hurling-giant"); inPlay("bingle-bangbang"); inPlay("mogghunter"); hand("first-blood")
        }
        player2 { amber(4); inPlay("ardent-hero"); inPlay("champion-anaphiel"); inPlay("shooler"); inPlay("borr-nit") }
    }

    @Test
    fun `ardent hero takes no damage from the abilities of big creatures`() {
        val discard = bigAttackers()
        discard.chooseHouse(House.BROBNAR)
        discard.confirms(true)
        discard.picks("ardent-hero")
        discard.discard("first-blood")
        assertThat(discard.p2.creature("ardent-hero").damage).isZero()

        val fight = bigAttackers()
        fight.picks("ardent-hero")
        fight.fight("mogghunter", "borr-nit")
        assertThat(fight.p2.discard).contains("borr-nit")
        assertThat(fight.p2.creature("ardent-hero").damage).isZero()
    }

    @Test
    fun `ardent hero takes damage from a small creature's before fight ability`() {
        val s = bigAttackers()
        s.fight("bingle-bangbang", "champion-anaphiel")
        assertThat(s.p2.discard).contains("ardent-hero", "shooler")
    }


    @Test
    fun `lucky dice works through poltergeist`() {
        val s = luckyDice()
        s.p2.hand.add("poltergeist")
        s.endTurn()
        s.picks("lucky-dice")
        s.play("poltergeist", house = House.DIS)
        assertThat(s.p1.discard).contains("lucky-dice")
        s.fight("charette", "mutant-cutpurse")
        assertThat(s.p2.creature("charette").damage).isEqualTo(3)
        s.endTurn()
        s.fight("dodger", "troll", House.SHADOWS)
        assertThat(s.p1.discard).contains("dodger")
        assertThat(s.p2.creature("troll").damage).isZero()
        s.endTurn()
        s.play("ballcano", house = House.BROBNAR)
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
    }

    @Test
    fun `the pale star reduces an auto-legionary on the battleline`() {
        val s = scenario {
            player1 { amber(4); house(House.SAURIAN); artifact("auto-legionary"); deck(*filler) }
            player2 { amber(5); artifact("the-pale-star"); deck(*filler) }
        }
        s.action("auto-legionary")
        assertThat(s.p1.creature("auto-legionary").power).isEqualTo(5)
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.omni("the-pale-star")
        assertThat(s.p1.creature("auto-legionary").power).isEqualTo(1)
        assertThat(s.p1.creature("auto-legionary").armor).isZero()
    }

    @Test
    fun `copied damage goes on to a shadow self`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM); inPlay("snarette"); inPlay("drecker"); inPlay("drecker"); inPlay("gub"); inPlay("drecker")
                inPlay("shadow-self"); deck(*filler)
            }
            player2 { inPlay("abond-the-armorsmith"); deck(*filler) }
        }
        s.endTurn()
        s.fight("abond-the-armorsmith", "gub", House.SANCTUM)
        assertThat(s.p1.creatures.first { it.cardId == "gub" }.damage).isEqualTo(3)
        assertThat(s.p1.creatures[2].damage).isEqualTo(3)
        assertThat(s.p1.creatures[4].damage).isZero()
        assertThat(s.p1.creature("shadow-self").damage).isEqualTo(3)
    }
}
