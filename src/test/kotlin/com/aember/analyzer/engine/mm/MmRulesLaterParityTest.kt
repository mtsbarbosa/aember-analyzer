package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of more Mass Mutation cards that change a rule (see also [MmRulesParityTest]). */
class MmRulesLaterParityTest {

    private val library by lazy { CoreCardLibrary.create() }

    private fun Scenario.creature(id: String): InPlayCard = (p1.creatures + p2.creatures).single { it.cardId == id }
    private fun Scenario.keyword(id: String, name: String) = creature(id).keywords[name] ?: 0
    private fun Scenario.mutant(id: String) = "mutant" in creature(id).traits

    // johnny-longfingers

    @Test
    fun `johnny longfingers steals for each friendly mutant destroyed`() {
        val s = scenario {
            player1 {
                house(House.SHADOWS); inPlay("bad-penny"); inPlay("johnny-longfingers"); inPlay("rad-penny"); inPlay("the-shadowsmith")
            }
            player2 { amber(5); inPlay("troll"); inPlay("alaka"); inPlay("groke"); inPlay("ogopogo") }
        }
        s.fight("the-shadowsmith", "troll")
        assertThat(s.p1.discard).contains("the-shadowsmith")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // curia-saurus

    @Test
    fun `curia saurus moves an amber to the most powerful enemy as a creature dies`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("curia-saurus"); inPlay("bad-penny", capturedAmber = 2) }
            player2 { amber(2); inPlay("troll"); inPlay("dextre") }
        }
        s.picks("troll")
        s.fight("bad-penny", "troll")
        assertThat(s.creature("troll").capturedAmber).isEqualTo(1)
    }

    // mutations

    private fun mutation(card: String) = scenario {
        player1 { house(House.UNTAMED); inPlay("flaxia"); hand(card); deck(*filler) }
        player2 { amber(1); inPlay("troll"); inPlay("umbra"); deck(*filler) }
    }

    @Test
    fun `each mutation gives the mutant trait until the start of its player's next turn`() {
        for ((card, keyword, value) in listOf(
            Triple("mutation-of-cunning", "elusive", 1), Triple("mutation-of-fury", "assault", 3),
            Triple("mutation-of-instinct", "skirmish", 1)
        )) {
            val s = mutation(card)
            assertThat(s.mutant("flaxia")).isFalse()
            s.picks("flaxia")
            s.play(card)
            assertThat(s.mutant("flaxia")).isTrue()
            assertThat(s.keyword("flaxia", keyword)).isEqualTo(value)
            s.endTurn()
            s.chooseHouse(House.BROBNAR)
            assertThat(s.mutant("flaxia")).isTrue()
            assertThat(s.keyword("flaxia", keyword)).isEqualTo(value)
            s.endTurn()
            assertThat(s.mutant("flaxia")).isFalse()
            assertThat(s.keyword("flaxia", keyword)).isZero()
        }
    }

    @Test
    fun `mutation of cunning makes an enemy elusive`() {
        val s = mutation("mutation-of-cunning")
        s.picks("troll")
        s.play("mutation-of-cunning")
        s.fight("flaxia", "troll")
        assertThat(s.creature("flaxia").damage).isZero()
        assertThat(s.creature("troll").damage).isZero()
    }

    @Test
    fun `mutation of fury gives assault`() {
        val s = mutation("mutation-of-fury")
        s.picks("flaxia")
        s.play("mutation-of-fury")
        s.fight("flaxia", "troll")
        assertThat(s.p1.discard).contains("flaxia")
        assertThat(s.creature("troll").damage).isEqualTo(7)
    }

    @Test
    fun `mutation of instinct gives skirmish`() {
        val s = mutation("mutation-of-instinct")
        s.picks("flaxia")
        s.play("mutation-of-instinct")
        s.fight("flaxia", "troll")
        assertThat(s.creature("flaxia").damage).isZero()
        assertThat(s.creature("troll").damage).isEqualTo(4)
    }

    // sloth

    private fun sloth() = scenario {
        player1 {
            house(House.SHADOWS); inPlay("sloth"); inPlay("gub"); inPlay("desire"); inPlay("envy"); inPlay("pride")
            inPlay("bad-penny"); artifact("subtle-maul"); hand("lamindra"); amber(1); deck(*filler)
        }
        player2 { amber(2); inPlay("wrath"); deck(*filler) }
    }

    @Test
    fun `sloth gains nothing after a creature was used`() {
        val s = sloth()
        s.reap("bad-penny")
        assertThat(s.p1.amber).isEqualTo(2)
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `sloth gains per sin when only cards were played and artifacts used`() {
        val s = sloth()
        s.play("lamindra")
        s.action("subtle-maul")
        assertThat(s.p1.amber).isEqualTo(1)
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(5)
        s.chooseHouse(House.DIS)
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(5)
    }

    // commander-dhrxgar

    private fun dhrxgar() = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("securi-droid"); inPlay("commander-dhrxgar"); inPlay("medic-ingram")
            inPlay("sensor-chief-garcia"); hand("stunner", "calv-1n"); deck(*filler)
        }
        player2 { amber(1); hand("detention-coil", "disruption-field"); deck(*filler) }
    }

    @Test
    fun `commander dhrxgar gains amber for an upgrade on it or beside it`() {
        val own = dhrxgar()
        own.attach("stunner", "commander-dhrxgar", House.STAR_ALLIANCE)
        // Stunner has an amber pip of its own
        assertThat(own.p1.amber).isEqualTo(2)

        val neighbors = dhrxgar()
        neighbors.attach("stunner", "medic-ingram", House.STAR_ALLIANCE)
        neighbors.playUpgrade("calv-1n", neighbors.creature("securi-droid").instanceId, House.STAR_ALLIANCE)
        assertThat(neighbors.p1.amber).isEqualTo(3)

        val far = dhrxgar()
        far.attach("stunner", "sensor-chief-garcia", House.STAR_ALLIANCE)
        assertThat(far.p1.amber).isEqualTo(1)
    }

    @Test
    fun `commander dhrxgar's controller gains when the opponent attaches an upgrade`() {
        val s = dhrxgar()
        s.endTurn()
        s.attach("detention-coil", "commander-dhrxgar", House.STAR_ALLIANCE)
        s.attach("disruption-field", "medic-ingram", House.STAR_ALLIANCE)
        assertThat(s.p2.amber).isEqualTo(3)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // relentless-creeper

    @Test
    fun `relentless creeper returns when dis is chosen`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("gebuk"); discard("relentless-creeper"); deck(*filler) }
            player2 { amber(2); inPlay("troll"); deck(*filler) }
        }
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.hand).contains("relentless-creeper")
        assertThat(s.p1.discard).doesNotContain("relentless-creeper")
    }

    @Test
    fun `relentless creeper may stay in the discard pile`() {
        val s = scenario {
            player1 { house(House.DIS); discard("relentless-creeper") }
            player2 {}
        }
        s.confirms(false)
        s.chooseHouse(House.DIS)
        assertThat(s.p1.discard).contains("relentless-creeper")
    }

    // waking-nightmare

    private fun nightmare() = scenario {
        player1 { house(House.DIS); hand("waking-nightmare"); inPlay("sinder"); inPlay("bot-bookton"); inPlay("ember-imp"); deck(*filler) }
        player2 { inPlay("shooler"); inPlay("dust-imp"); deck(*filler) }
    }.also { it.p2.amber = 6 }

    private fun Scenario.cost() =
        ForgeRules.keyCost(library, game, game.activePlayer()) + ForgeRules.nightmareCost(game)

    @Test
    fun `waking nightmare raises key costs for the opponent's next turn only`() {
        val s = nightmare()
        s.play("waking-nightmare")
        assertThat(s.cost()).isEqualTo(6)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p2.amber).isEqualTo(6)
        s.endTurn()
        assertThat(s.p2.amber).isEqualTo(6)
        s.chooseHouse(House.DIS)
        s.endTurn()
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `waking nightmare counts the dis creatures as they stand`() {
        val s = nightmare()
        s.play("waking-nightmare")
        s.endTurn()
        // sinder, ember imp, shooler and dust imp
        assertThat(s.cost()).isEqualTo(10)
        s.chooseHouse(House.DIS)
        s.fight("dust-imp", "ember-imp")
        assertThat(s.cost()).isEqualTo(8)
    }

    // fandangle

    private fun fandangle(amber: Int) = scenario {
        player1 { house(House.LOGOS); inPlay("fandangle"); hand("phase-shift", "hunting-witch", "dextre", "anomaly-exploiter") }
        player2 { amber(2) }
    }.also { it.p1.amber = amber }

    @Test
    fun `fandangle readies non-untamed creatures at 4 amber`() {
        for ((amber, ready) in listOf(2 to false, 4 to true, 5 to true)) {
            val s = fandangle(amber)
            s.play("dextre")
            s.play("phase-shift")
            s.play("hunting-witch")
            assertThat(s.creature("dextre").exhausted).isEqualTo(!ready)
            assertThat(s.creature("hunting-witch").exhausted).isTrue()
        }
    }

    @Test
    fun `fandangle readies no artifact and no enemy creature`() {
        val s = fandangle(5)
        s.play("anomaly-exploiter", house = House.LOGOS)
        assertThat(s.p1.artifacts.single().exhausted).isTrue()

        val enemy = scenario {
            player1 { house(House.UNTAMED); inPlay("fandangle"); hand("duskwitch"); deck(*filler) }
            player2 { hand("dextre"); deck(*filler) }
        }.also { it.p1.amber = 5 }
        enemy.endTurn()
        enemy.play("dextre", house = House.LOGOS)
        assertThat(enemy.p2.creatures.single().exhausted).isTrue()
    }

    // blossom-drake

    @Test
    fun `blossom drake gets a power per artifact and blanks them`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("blossom-drake"); inPlay("bad-penny"); artifact("seeker-needle") }
            player2 { inPlay("angwish"); artifact("orb-of-invidius") }
        }
        s.fight("bad-penny", "angwish")
        // creatures keep their text
        assertThat(s.p1.hand).contains("bad-penny")
        assertThat(s.creature("blossom-drake").power).isEqualTo(6)
        val generator = ActionGenerator(library)
        assertThat(generator.generate(s.game).filterIsInstance<com.aember.analyzer.domain.engine.action.UseArtifactAction>()).isEmpty()
    }

    @Test
    fun `blossom drake blanks the stun of orb of invidius`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("blossom-drake"); inPlay("bad-penny") }
            player2 { inPlay("angwish"); artifact("orb-of-invidius") }
        }
        s.reap("bad-penny")
        assertThat(s.creature("bad-penny").stun).isFalse()
    }

    // animator

    private fun animator() = scenario {
        player1 {
            house(House.LOGOS); inPlay("legatus-raptor"); artifact("animator"); artifact("city-gates"); inPlay("hapsis")
            hand("discombobulator"); deck(*filler)
        }
        player2 { inPlay("troll"); artifact("lash-of-broken-dreams"); deck(*filler) }
    }

    private fun Scenario.animate(id: String, left: Boolean = true) {
        picks(id)
        confirms(!left)
        action("animator")
    }

    private fun Scenario.card(id: String): InPlayCard = (p1.cardsInPlay() + p2.cardsInPlay()).single { it.cardId == id }

    @Test
    fun `animator makes an artifact a 3-power creature of the active house until the turn ends`() {
        val s = animator()
        s.animate("city-gates")
        assertThat(s.p1.creatures.first().cardId).isEqualTo("city-gates")
        assertThat(s.card("city-gates").type).isEqualTo(CardType.CREATURE)
        assertThat(s.card("city-gates").power).isEqualTo(3)
        assertThat(s.card("city-gates").house).isEqualTo(House.LOGOS)
        s.endTurn()
        assertThat(s.card("city-gates").type).isEqualTo(CardType.ARTIFACT)
        assertThat(s.card("city-gates").house).isNotEqualTo(House.LOGOS)
        assertThat(s.p1.artifacts.map { it.cardId }).contains("city-gates")
    }

    @Test
    fun `animator may animate itself and stays exhausted`() {
        val s = animator()
        s.animate("animator")
        assertThat(s.card("animator").type).isEqualTo(CardType.CREATURE)
        assertThat(s.card("animator").power).isEqualTo(3)
        assertThat(s.card("animator").exhausted).isTrue()
        s.endTurn()
        assertThat(s.card("animator").type).isEqualTo(CardType.ARTIFACT)
        assertThat(s.card("animator").house).isEqualTo(House.LOGOS)
    }

    @Test
    fun `an animated enemy artifact can be fought and destroyed with its upgrades`() {
        val plain = animator()
        plain.animate("lash-of-broken-dreams")
        plain.fight("hapsis", "lash-of-broken-dreams")
        assertThat(plain.creature("hapsis").damage).isEqualTo(3)
        assertThat(plain.p2.discard).contains("lash-of-broken-dreams")

        val upgraded = animator()
        upgraded.animate("lash-of-broken-dreams")
        upgraded.attach("discombobulator", "lash-of-broken-dreams", House.LOGOS)
        upgraded.fight("hapsis", "lash-of-broken-dreams")
        assertThat(upgraded.p2.discard).contains("lash-of-broken-dreams")
        assertThat(upgraded.p1.discard).contains("discombobulator")
    }

    @Test
    fun `an upgrade stays on the artifact when it stops being a creature`() {
        val s = animator()
        s.animate("lash-of-broken-dreams")
        s.attach("discombobulator", "lash-of-broken-dreams", House.LOGOS)
        s.endTurn()
        assertThat(s.card("lash-of-broken-dreams").upgrades.map { it.cardId }).containsExactly("discombobulator")
        assertThat(s.card("lash-of-broken-dreams").type).isEqualTo(CardType.ARTIFACT)
    }

    // mole

    @Test
    fun `mole lets the opponent spend the amber on the creature`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("senator-shrix", capturedAmber = 4); hand("mole"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }.also { it.p1.amber = 5; it.p2.amber = 4 }
        s.attach("mole", "senator-shrix", House.SHADOWS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.creature("senator-shrix").capturedAmber).isZero()
    }

    // the-archivist

    private fun archivist() = scenario {
        player1 {
            house(House.LOGOS); inPlay("blypyp"); hand("archimedes")
            archives("the-archivist", "causal-loop", "dextre", "lamindra", "experimental-therapy", "borrow"); deck(*filler)
        }
        player2 { amber(1); inPlay("shooler"); archives("gub") }
    }

    @Test
    fun `the archivist in the archives lets some of them be picked up`() {
        val s = archivist()
        s.game.cardChooser = { _, options -> listOf("the-archivist", "causal-loop", "dextre", "experimental-therapy").map(options::indexOf) }
        assertThat(TurnPhases.takeSomeArchives(s.game, library, s.p1)).isTrue()
        assertThat(s.p1.hand).contains("the-archivist", "causal-loop", "dextre", "experimental-therapy", "archimedes")
        assertThat(s.p1.archives).containsExactly("lamindra", "borrow")
    }

    @Test
    fun `the archivist's player may take nothing or everything`() {
        val none = archivist()
        assertThat(TurnPhases.takeSomeArchives(none.game, library, none.p1)).isFalse()
        assertThat(none.p1.archives).hasSize(6)

        val all = archivist()
        TurnPhases.takeArchives(all.game, all.p1)
        assertThat(all.p1.archives).isEmpty()
        assertThat(all.p1.hand).hasSize(7)
    }

    @Test
    fun `there is no partial pickup without the archivist in the archives`() {
        val s = scenario {
            player1 { house(House.LOGOS); archives("dextre", "lamindra") }
            player2 {}
        }
        s.game.cardChooser = { _, _ -> listOf(0) }
        assertThat(TurnPhases.takeSomeArchives(s.game, library, s.p1)).isFalse()
    }

    @Test
    fun `fandangle does not ready itself while untamed`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("explo-rover"); hand("fandangle") }
            player2 {}
        }.also { it.p1.amber = 5 }
        s.play("fandangle")
        assertThat(s.creature("fandangle").exhausted).isTrue()
    }

    @Test
    fun `etan's jar keeps working after blossom drake blanks it`() {
        val s = scenario {
            player1 { house(House.DIS); hand("etan-s-jar"); deck(*filler) }
            player2 { hand("bad-penny", "blossom-drake"); deck(*filler) }
        }
        s.game.cardChooser = { _, options -> listOf(options.indexOf("bad-penny")) }
        s.play("etan-s-jar")
        s.endTurn()
        s.play("blossom-drake", house = House.UNTAMED)
        s.endTurn()
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        assertThat(s.playableCards()).doesNotContain("bad-penny")
    }
}
