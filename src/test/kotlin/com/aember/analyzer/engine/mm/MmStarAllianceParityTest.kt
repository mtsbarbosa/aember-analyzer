package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Star Alliance. */
class MmStarAllianceParityTest {

    private val sa = House.STAR_ALLIANCE

    private fun Scenario.refresh() = EffectRegistry.recalculate(CoreCardLibrary.create(), game)

    private fun Scenario.asUpgrade(card: String, host: String) =
        playUpgrade(card, game.activePlayer().creature(host).instanceId, sa)

    // ambassador-liu

    @Test
    fun `ambassador liu rewards the house of the discarded card`() {
        fun setup(card: String) = scenario {
            player1 { house(sa); amber(2); inPlay("ambassador-liu"); hand(card) }
            player2 { amber(6); inPlay("troll") }
        }.also { it.action("ambassador-liu") }
        listOf("shooler", "lamindra").forEach {
            val s = setup(it)
            assertThat(s.p1.discard).containsExactly(it)
            assertThat(s.p1.amber).isEqualTo(3)
            assertThat(s.p2.amber).isEqualTo(5)
        }
        listOf("dextre", "bumblebird").forEach {
            val s = setup(it)
            assertThat(s.p1.amber).isEqualTo(4)
            assertThat(s.p2.amber).isEqualTo(6)
        }
        listOf("gargantodon", "bulwark").forEach {
            val s = setup(it)
            assertThat(s.p1.creature("ambassador-liu").capturedAmber).isEqualTo(3)
            assertThat(s.p1.amber).isEqualTo(2)
            assertThat(s.p2.amber).isEqualTo(3)
        }
        val own = setup("medic-ingram")
        assertThat(own.p1.discard).containsExactly("medic-ingram")
        assertThat(own.p1.amber).isEqualTo(2)
        assertThat(own.p2.amber).isEqualTo(6)
    }

    // ant1-10ny

    @Test
    fun `ant1-10ny captures everything and leaks 1 at the end of its controller's turn`() {
        val s = scenario {
            player1 { house(sa); hand("ant1-10ny"); deck(*filler) }
            player2 { amber(5); deck(*filler) }
        }
        s.play("ant1-10ny")
        val ant = s.p1.creature("ant1-10ny")
        assertThat(ant.capturedAmber).isEqualTo(5)
        assertThat(s.p2.amber).isZero()
        s.endTurn()
        assertThat(ant.capturedAmber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(1)
        ant.capturedAmber = 0
        s.endTurn()
        s.endTurn()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // armory-officer-nel, away-team

    @Test
    fun `armory officer nel draws after any upgrade enters play`() {
        val s = scenario {
            player1 { house(sa); inPlay("armory-officer-nel"); inPlay("stealthster"); hand("z-ray-blaster"); deck(*filler) }
            player2 { inPlay("stealthster"); hand("z-ray-blaster"); deck(*filler) }
        }
        s.attach("z-ray-blaster", "stealthster", sa)
        assertThat(s.p1.hand).containsExactly("dust-pixie")
        s.endTurn()
        val before = s.p1.hand.size
        s.attach("z-ray-blaster", "stealthster", sa)
        assertThat(s.p1.hand).hasSize(before + 1)
    }

    @Test
    fun `away team archives its upgrades when destroyed`() {
        val s = scenario {
            player1 { house(sa); inPlay("away-team"); hand("z-ray-blaster") }
            player2 { inPlay("troll") }
        }
        s.attach("z-ray-blaster", "away-team", sa)
        s.fight("away-team", "troll")
        assertThat(s.p1.discard).containsExactly("away-team")
        assertThat(s.p1.archives).containsExactly("z-ray-blaster")
    }

    // blast-shielding

    @Test
    fun `blast shielding adds 2 armor and may move to a neighbor after use`() {
        fun setup() = scenario {
            player1 {
                house(sa); inPlay("chief-engineer-walls"); inPlay("armsmaster-molina"); inPlay("sci-officer-qincan")
                hand("blast-shielding")
            }
            player2 { amber(1); inPlay("umbra") }
        }.also { it.attach("blast-shielding", "armsmaster-molina", sa) }
        val still = setup()
        still.refresh()
        assertThat(still.p1.creature("armsmaster-molina").armor).isEqualTo(2)
        still.confirms(false)
        still.reap("armsmaster-molina")
        assertThat(still.p1.creature("armsmaster-molina").upgrades).hasSize(1)

        listOf("sci-officer-qincan", "chief-engineer-walls").forEach { next ->
            val s = setup()
            s.confirms(true)
            val offered = s.picks(next)
            s.reap("armsmaster-molina")
            assertThat(offered.last()).containsExactlyInAnyOrder("chief-engineer-walls", "sci-officer-qincan")
            assertThat(s.p1.creature("armsmaster-molina").upgrades).isEmpty()
            assertThat(s.p1.creature(next).upgrades.map { it.cardId }).containsExactly("blast-shielding")
        }

        val fought = setup()
        fought.confirms(true)
        fought.picks("sci-officer-qincan")
        fought.fight("armsmaster-molina", "umbra")
        assertThat(fought.p1.creature("sci-officer-qincan").upgrades).hasSize(1)
    }

    // crewman-jrg

    @Test
    fun `crewman jorg steals only without a star alliance neighbor`() {
        val alone = scenario {
            player1 { house(sa); inPlay("troll"); inPlay("crewman-jrg") }
            player2 { amber(4) }
        }
        alone.action("crewman-jrg")
        assertThat(alone.p1.amber).isEqualTo(1)
        assertThat(alone.p2.amber).isEqualTo(3)

        val crewed = scenario {
            player1 { house(sa); inPlay("medic-ingram"); inPlay("crewman-jrg") }
            player2 { amber(4) }
        }
        crewed.action("crewman-jrg")
        assertThat(crewed.p2.amber).isEqualTo(4)
    }

    // the aliens

    @Test
    fun `dino-alien may exalt for 3 damage`() {
        fun setup() = scenario {
            player1 { house(sa); hand("dino-alien") }
            player2 { inPlay("shooler"); inPlay("troll") }
        }
        val yes = setup()
        yes.confirms(true)
        yes.picks("shooler")
        yes.play("dino-alien")
        assertThat(yes.p1.creature("dino-alien").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("shooler").damage).isEqualTo(3)

        val no = setup()
        no.confirms(false)
        no.play("dino-alien")
        assertThat(no.p1.creature("dino-alien").capturedAmber).isZero()
    }

    @Test
    fun `every alien looks at the top three when it fights`() {
        listOf("dino-alien", "dmo-alien", "lyco-alien", "sacro-alien", "techno-alien", "umbra-alien").forEach { alien ->
            val s = scenario {
                player1 { house(sa); inPlay(alien); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
                player2 { inPlay("lamindra") }
            }
            s.chooses("archimedes", "eyegor")
            s.fight(alien, "lamindra")
            assertThat(s.p1.hand).describedAs(alien).containsExactly("archimedes")
            assertThat(s.p1.library).describedAs(alien).containsExactly("titan-mechanic", "troll", "eyegor")

            val empty = scenario {
                player1 { house(sa); inPlay(alien) }
                player2 { inPlay("lamindra") }
            }
            empty.fight(alien, "lamindra")
            assertThat(empty.p1.hand).describedAs(alien).isEmpty()
        }
    }

    @Test
    fun `dmo-alien steals when destroyed and techno-alien cycles on reap`() {
        val dies = scenario {
            player1 { house(sa); inPlay("dmo-alien"); amber(4) }
            player2 { amber(1); inPlay("troll") }
        }
        dies.fight("dmo-alien", "troll")
        assertThat(dies.p1.amber).isEqualTo(5)
        assertThat(dies.p2.amber).isZero()

        val reap = scenario {
            player1 { house(sa); inPlay("techno-alien"); hand("troll"); deck(*filler) }
            player2 { }
        }
        reap.reap("techno-alien")
        assertThat(reap.p1.discard).containsExactly("troll")
        assertThat(reap.p1.hand).containsExactly("dust-pixie")
    }

    // hadron-collision, hapless-cadet, hayden-oswin, hold-the-line

    @Test
    fun `hadron collision removes a ward and ignores armor`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("explo-rover"); hand("hadron-collision") }
            player2 { inPlay("senator-shrix"); inPlay("commander-remiel") }
        }
        val armored = setup()
        armored.picks("commander-remiel")
        armored.play("hadron-collision")
        assertThat(armored.p2.discard).containsExactly("commander-remiel")

        val warded = setup()
        warded.p2.creature("senator-shrix").ward = true
        warded.picks("senator-shrix")
        warded.play("hadron-collision")
        val shrix = warded.p2.creature("senator-shrix")
        assertThat(shrix.damage).isEqualTo(3)
        assertThat(shrix.ward).isFalse()
    }

    @Test
    fun `hapless cadet costs the opponent 3 when destroyed`() {
        val s = scenario {
            player1 { house(sa); inPlay("hapless-cadet"); amber(3) }
            player2 { amber(7); inPlay("troll") }
        }
        s.fight("hapless-cadet", "troll")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `hayden oswin gains 1 more per upgrade on reap`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("hayden-oswin"); hand("z-ray-blaster", "z-wave-emitter") }
            player2 { }
        }
        val bare = setup()
        bare.reap("hayden-oswin")
        assertThat(bare.p1.amber).isEqualTo(1)

        val dressed = setup()
        dressed.attach("z-ray-blaster", "hayden-oswin", sa)
        dressed.attach("z-wave-emitter", "hayden-oswin", sa)
        assertThat(dressed.p1.amber).isEqualTo(2)
        dressed.reap("hayden-oswin")
        assertThat(dressed.p1.amber).isEqualTo(5)
    }

    @Test
    fun `hold the line draws the difference in creatures`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("kartanoo"); hand("hold-the-line", "calv-1n", "explo-rover"); deck(*filler) }
            player2 { inPlay("troll"); inPlay("alaka"); inPlay("brammo") }
        }
        val behind = setup()
        behind.play("hold-the-line")
        assertThat(behind.p1.hand).hasSize(4)

        val even = setup()
        even.play("calv-1n")
        even.play("explo-rover")
        even.play("hold-the-line")
        assertThat(even.p1.hand).isEmpty()
    }

    // jon-cargo, kartanoo

    @Test
    fun `jon cargo archives the hand cards sharing a house with the discarded card`() {
        fun setup(vararg top: String) = scenario {
            player1 {
                house(sa); inPlay("jon-cargo"); hand("sensor-chief-garcia", "flaxia", "medic-ingram"); deck(*top)
            }
            player2 { }
        }.also { it.reap("jon-cargo") }
        val none = setup()
        assertThat(none.p1.amber).isEqualTo(1)
        assertThat(none.p1.archives).isEmpty()

        val match = setup("stunner", "troll")
        assertThat(match.p1.discard).containsExactly("stunner")
        assertThat(match.p1.archives).containsExactlyInAnyOrder("sensor-chief-garcia", "medic-ingram")
        assertThat(match.p1.hand).containsExactly("flaxia")
    }

    @Test
    fun `kartanoo uses any ready artifact`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("kartanoo"); artifact("hologrammophone"); artifact("transporter-platform", exhausted = true) }
            player2 { inPlay("troll"); artifact("cannon") }
        }
        val own = setup()
        val offered = own.picks("hologrammophone", "kartanoo")
        own.reap("kartanoo")
        assertThat(offered.first()).containsExactlyInAnyOrder("hologrammophone", "cannon")
        assertThat(own.p1.creature("kartanoo").ward).isTrue()

        val theirs = setup()
        theirs.picks("cannon", "troll")
        theirs.reap("kartanoo")
        assertThat(theirs.p2.creature("troll").damage).isEqualTo(2)
    }

    // matter-maker

    @Test
    fun `matter maker lets you play upgrades of any house, and only upgrades`() {
        fun setup() = scenario {
            player1 {
                house(sa); inPlay("troll"); hand("camouflage", "matter-maker", "stunner", "alaka", "ballcano"); deck(*filler)
            }
            player2 { inPlay("umbra"); deck(*filler) }
        }
        val s = setup()
        s.play("matter-maker")
        assertThat(s.playableCards()).contains("camouflage", "stunner").doesNotContain("alaka", "ballcano")
        s.attach("camouflage", "troll", sa)
        s.attach("stunner", "troll", sa)
        assertThat(s.p1.creature("troll").upgrades.map { it.cardId }).containsExactlyInAnyOrder("camouflage", "stunner")

        val later = setup()
        later.play("matter-maker")
        later.endTurn()
        later.endTurn()
        later.chooseHouse(House.UNTAMED)
        assertThat(later.playableCards()).contains("camouflage", "stunner")
    }

    // new-frontiers

    @Test
    fun `new frontiers archives the named house among the top three`() {
        val s = scenario {
            player1 {
                house(sa, House.UNTAMED); hand("new-frontiers"); inPlay("flaxia"); inPlay("medic-ingram")
                deck("ancient-bear", "bumblebird", "medic-ingram", "flaxia")
            }
            player2 { amber(2) }
        }
        s.game.cardChooser = { _, options -> listOf(options.indexOf(House.UNTAMED.name)) }
        s.play("new-frontiers")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("ancient-bear", "bumblebird")
        assertThat(s.p1.discard).contains("medic-ingram")
        assertThat(s.p1.library).containsExactly("flaxia")

        val empty = scenario {
            player1 { house(sa); hand("new-frontiers") }
            player2 { }
        }
        empty.play("new-frontiers")
        assertThat(empty.p1.amber).isEqualTo(1)
        assertThat(empty.p1.archives).isEmpty()
    }

    // observ-u-max, particle-sweep

    @Test
    fun `observ-u-max makes the creature capture on reap and on fight`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("armory-officer-nel"); hand("observ-u-max"); deck(*filler) }
            player2 { amber(3); inPlay("urchin") }
        }.also { it.attach("observ-u-max", "armory-officer-nel", sa) }
        val reap = setup()
        reap.reap("armory-officer-nel")
        assertThat(reap.p1.creature("armory-officer-nel").capturedAmber).isEqualTo(1)
        assertThat(reap.p2.amber).isEqualTo(2)

        val fight = setup()
        fight.fight("armory-officer-nel", "urchin")
        assertThat(fight.p1.creature("armory-officer-nel").capturedAmber).isEqualTo(1)
        assertThat(fight.p2.amber).isEqualTo(2)
    }

    @Test
    fun `particle sweep damages a non-mutant and destroys a mutant`() {
        fun setup(target: String) = scenario {
            player1 { house(sa); hand("particle-sweep") }
            player2 { inPlay("troll"); inPlay("dysania") }
        }.also {
            it.picks(target)
            it.play("particle-sweep")
        }
        assertThat(setup("troll").p2.creature("troll").damage).isEqualTo(2)
        assertThat(setup("dysania").p2.discard).containsExactly("dysania")
    }

    // scout-pete

    @Test
    fun `scout pete looks at the top card and may discard it`() {
        fun setup(discard: Boolean, vararg top: String) = scenario {
            player1 { house(sa); hand("scout-pete"); deck(*top) }
            player2 { }
        }.also {
            it.confirms(discard)
            it.play("scout-pete")
        }
        assertThat(setup(false, "troll").p1.library).containsExactly("troll")
        assertThat(setup(true, "troll").p1.discard).containsExactly("troll")
        assertThat(setup(true).p1.discard).isEmpty()
    }

    // securi-droid, stealthster

    @Test
    fun `securi-droid and stealthster give their keyword as a creature or to a host`() {
        listOf("securi-droid" to Keyword.TAUNT, "stealthster" to Keyword.ELUSIVE).forEach { (card, keyword) ->
            val creature = scenario {
                player1 { house(sa); inPlay(card) }
                player2 { }
            }
            creature.refresh()
            assertThat(creature.p1.creature(card).keywordValue(keyword)).describedAs(card).isEqualTo(1)

            val upgrade = scenario {
                player1 { house(sa); hand(card); inPlay("squire-alys") }
                player2 { }
            }
            upgrade.asUpgrade(card, "squire-alys")
            upgrade.refresh()
            val host = upgrade.p1.creature("squire-alys")
            assertThat(host.upgrades.map { it.cardId }).containsExactly(card)
            assertThat(host.keywordValue(keyword)).describedAs(card).isEqualTo(1)
        }
    }

    // subdue

    @Test
    fun `subdue deals 1 damage and stuns`() {
        fun setup(target: String) = scenario {
            player1 { house(sa); inPlay("helper-bot"); hand("subdue") }
            player2 { inPlay("dodger") }
        }.also {
            it.picks(target)
            it.play("subdue")
        }
        assertThat(setup("helper-bot").p1.discard).contains("helper-bot")
        val s = setup("dodger")
        assertThat(s.p2.creature("dodger").damage).isEqualTo(1)
        assertThat(s.p2.creature("dodger").stun).isTrue()
    }

    // subject-kirby

    @Test
    fun `subject kirby allows one non-star-alliance creature after play, fight or reap`() {
        val hand = arrayOf("wild-wormhole", "shadow-self", "safe-place", "rocket-boots")
        fun check(s: Scenario) {
            assertThat(s.playableCards()).contains("shadow-self")
                .doesNotContain("wild-wormhole", "safe-place", "rocket-boots")
            assertThat(s.canReap(s.p1.creature("urchin"))).isFalse()
        }
        val reap = scenario {
            player1 { house(sa); inPlay("subject-kirby"); inPlay("urchin"); hand(*hand) }
            player2 { inPlay("lamindra") }
        }
        reap.reap("subject-kirby")
        check(reap)

        val played = scenario {
            player1 { house(sa); inPlay("urchin"); hand("subject-kirby", *hand) }
            player2 { inPlay("lamindra") }
        }
        played.play("subject-kirby")
        check(played)

        val fight = scenario {
            player1 { house(sa); inPlay("subject-kirby"); inPlay("urchin"); hand(*hand) }
            player2 { inPlay("lamindra") }
        }
        fight.fight("subject-kirby", "lamindra")
        check(fight)
        fight.play("shadow-self", house = sa)
        assertThat(fight.p1.board()).contains("shadow-self")
    }

    // survey

    @Test
    fun `survey discards one of the top two`() {
        fun setup(chosen: String, vararg top: String) = scenario {
            player1 { house(sa); hand("survey"); deck(*top) }
            player2 { }
        }.also {
            it.chooses(chosen)
            it.play("survey")
        }
        val s = setup("troll", "umbra", "troll", "krump")
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p1.library).containsExactly("umbra", "krump")
        assertThat(setup("krump", "krump").p1.discard).contains("krump")
        assertThat(setup("krump").p1.discard).containsExactly("survey")
    }

    // teleporter-chief-tink

    @Test
    fun `teleporter chief tink swaps places and lets the other creature be used`() {
        val s = scenario {
            player1 { house(sa); inPlay("teleporter-chief-tink"); inPlay("umbra"); inPlay("troll") }
            player2 { inPlay("umbra") }
        }
        val offered = s.picks("troll")
        s.action("teleporter-chief-tink")
        assertThat(offered.single()).containsExactlyInAnyOrder("umbra", "troll")
        assertThat(s.p1.board()).containsExactly("troll", "umbra", "teleporter-chief-tink")
        assertThat(s.canReap(s.p1.creature("troll"))).isTrue()
        assertThat(s.canReap(s.p1.creature("umbra"))).isFalse()
    }

    // z-force-agent-14, z-particle-tracker, z-ray-blaster, z-wave-emitter

    @Test
    fun `z-force agent 14 gains 1 per upgrade after fighting`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("z-force-agent-14"); hand("z-wave-emitter", "force-field", "light-of-the-archons"); amber(3) }
            player2 { amber(2); inPlay("lamindra") }
        }
        val bare = setup()
        bare.fight("z-force-agent-14", "lamindra")
        assertThat(bare.p1.amber).isEqualTo(3)

        val s = setup()
        listOf("z-wave-emitter", "force-field", "light-of-the-archons").forEach { s.attach(it, "z-force-agent-14", sa) }
        s.fight("z-force-agent-14", "lamindra")
        assertThat(s.p1.amber).isEqualTo(9)
    }

    @Test
    fun `z-particle tracker fetches an upgrade after the host fights`() {
        val s = scenario {
            player1 {
                house(sa); inPlay("captain-val-jericho"); hand("z-particle-tracker")
                deck("z-ray-blaster", "light-of-the-archons", "explo-rover")
            }
            player2 { inPlay("nexus") }
        }
        s.attach("z-particle-tracker", "captain-val-jericho", sa)
        val offered = s.chooses("light-of-the-archons")
        s.fight("captain-val-jericho", "nexus")
        assertThat(offered.single()).containsExactlyInAnyOrder("z-ray-blaster", "light-of-the-archons")
        assertThat(s.p1.hand).containsExactly("light-of-the-archons")
    }

    @Test
    fun `z-ray blaster adds 3 power and blasts the neighbors of the creature fought`() {
        val s = scenario {
            player1 { house(sa); inPlay("captain-val-jericho"); hand("z-ray-blaster") }
            player2 { inPlay("valdr"); inPlay("troll"); inPlay("nexus") }
        }
        s.attach("z-ray-blaster", "captain-val-jericho", sa)
        s.refresh()
        assertThat(s.p1.creature("captain-val-jericho").power).isEqualTo(8)
        s.fight("captain-val-jericho", "troll")
        assertThat(s.p2.discard).contains("troll", "nexus")
        assertThat(s.p2.creature("valdr").damage).isEqualTo(3)
        assertThat(s.p1.creature("captain-val-jericho").damage).isEqualTo(7)
    }

    @Test
    fun `z-wave emitter wards its creature at the start of its controller's turns`() {
        fun setup() = scenario {
            player1 { house(sa); inPlay("z-force-agent-14"); hand("z-wave-emitter"); deck(*filler) }
            player2 { inPlay("lamindra"); deck(*filler) }
        }
        val own = setup()
        own.attach("z-wave-emitter", "z-force-agent-14", sa)
        own.endTurn()
        assertThat(own.p1.creature("z-force-agent-14").ward).isFalse()
        own.endTurn()
        assertThat(own.p1.creature("z-force-agent-14").ward).isTrue()

        val enemy = setup()
        enemy.attach("z-wave-emitter", "lamindra", sa)
        enemy.endTurn()
        assertThat(enemy.p2.creature("lamindra").ward).isTrue()
    }

    // edge cases of the specs above

    @Test
    fun `an exiled ant1-10ny leaks to the player who does not control it`() {
        val s = scenario {
            player1 { house(sa, House.SAURIAN); hand("ant1-10ny", "exile"); deck(*filler) }
            player2 { amber(5); deck(*filler) }
        }
        fun state() = listOf(s.p1.amber, s.p2.amber, (s.p1.creatures + s.p2.creatures).single().capturedAmber)
        s.play("ant1-10ny")
        s.endTurn() // leaks 1 to player 2
        assertThat(state()).containsExactly(0, 1, 4)
        s.endTurn()
        s.picks("ant1-10ny")
        s.play("exile", house = House.SAURIAN)
        assertThat(s.p2.board()).containsExactly("ant1-10ny")
        val before = s.p1.amber
        s.endTurn() // player 1's turn: the exiled ant does not move amber
        assertThat(state()).containsExactly(before, 1, 4)
        s.endTurn() // player 2's turn: 1 goes to player 1
        assertThat(state()).containsExactly(before + 1, 1, 3)
    }

    @Test
    fun `an alien with one card in its deck takes it`() {
        listOf("dino-alien", "dmo-alien", "lyco-alien", "sacro-alien", "techno-alien", "umbra-alien").forEach { alien ->
            val s = scenario {
                player1 { house(sa); inPlay(alien); deck("archimedes") }
                player2 { inPlay("lamindra") }
            }
            s.fight(alien, "lamindra")
            assertThat(s.p1.hand).describedAs(alien).containsExactly("archimedes")
        }
    }

    @Test
    fun `jon cargo archives nothing with no card of that house or no hand`() {
        val other = scenario {
            player1 { house(sa); inPlay("jon-cargo"); hand("medic-ingram"); deck("flaxia") }
            player2 { }
        }
        other.reap("jon-cargo")
        assertThat(other.p1.discard).containsExactly("flaxia")
        assertThat(other.p1.archives).isEmpty()

        val bare = scenario {
            player1 { house(sa); inPlay("jon-cargo"); deck("stunner") }
            player2 { }
        }
        bare.reap("jon-cargo")
        assertThat(bare.p1.discard).containsExactly("stunner")
        assertThat(bare.p1.archives).isEmpty()
    }

    @Test
    fun `matter maker lets a creature with an upgrade mode be played out of house`() {
        val s = scenario {
            player1 { house(sa, House.UNTAMED); inPlay("troll"); hand("matter-maker", "securi-droid"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("matter-maker")
        s.endTurn()
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.playUpgrade("securi-droid", s.p1.creature("troll").instanceId, House.UNTAMED)
        assertThat(s.p1.creature("troll").upgrades.map { it.cardId }).containsExactly("securi-droid")
    }

    @Test
    fun `subject kirby's allowance is used up by the creature, tink alone does nothing`() {
        val s = scenario {
            player1 { house(sa, House.SHADOWS); inPlay("subject-kirby"); hand("shadow-self", "dew-faerie") }
            player2 { }
        }
        s.reap("subject-kirby")
        assertThat(s.playableCards()).contains("shadow-self", "dew-faerie")
        s.play("shadow-self", house = sa)
        assertThat(s.playableCards()).doesNotContain("dew-faerie")

        val alone = scenario {
            player1 { house(sa); inPlay("teleporter-chief-tink") }
            player2 { }
        }
        alone.action("teleporter-chief-tink")
        assertThat(alone.p1.board()).containsExactly("teleporter-chief-tink")
    }

    @Test
    fun `z-wave emitter wards again after the ward was used up`() {
        val s = scenario {
            player1 { house(sa); inPlay("z-force-agent-14"); hand("z-wave-emitter"); deck(*filler) }
            player2 { house(House.SHADOWS); inPlay("lamindra"); deck(*filler) }
        }
        s.attach("z-wave-emitter", "z-force-agent-14", sa)
        s.endTurn()
        s.endTurn()
        assertThat(s.p1.creature("z-force-agent-14").ward).isTrue()
        s.endTurn()
        s.fight("lamindra", "z-force-agent-14")
        assertThat(s.p1.creature("z-force-agent-14").ward).isFalse()
        s.endTurn()
        assertThat(s.p1.creature("z-force-agent-14").ward).isTrue()
    }

    @Test
    fun `blast shielding and universal translator both answer a reap`() {
        val s = scenario {
            player1 {
                house(sa); inPlay("chief-engineer-walls"); inPlay("armsmaster-molina"); inPlay("sci-officer-qincan")
                inPlay("gamgee"); inPlay("bad-penny"); hand("blast-shielding", "universal-translator")
            }
            player2 { amber(1); inPlay("umbra") }
        }
        s.attach("blast-shielding", "armsmaster-molina", sa)
        s.attach("universal-translator", "armsmaster-molina", sa)
        s.confirms(true)
        s.picks("chief-engineer-walls")
        s.reap("armsmaster-molina")
        assertThat(s.p1.creature("chief-engineer-walls").upgrades.map { it.cardId }).contains("blast-shielding")
    }

    @Test
    fun `matter maker's allowance does not use up captain val jericho's`() {
        val s = scenario {
            player1 {
                house(House.BROBNAR, sa); artifact("matter-maker"); inPlay("captain-val-jericho")
                hand("camouflage", "stunner", "alaka", "medic-ingram")
            }
            player2 { }
        }
        s.chooseHouse(House.BROBNAR)
        s.attach("camouflage", "captain-val-jericho", House.BROBNAR)
        s.attach("stunner", "captain-val-jericho", House.BROBNAR)
        assertThat(s.playableCards()).contains("medic-ingram")
    }
}
