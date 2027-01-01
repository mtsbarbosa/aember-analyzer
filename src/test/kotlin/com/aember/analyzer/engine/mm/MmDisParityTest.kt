package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Dis. */
class MmDisParityTest {

    @Test
    fun `bonesaw enters ready only if a friendly creature was destroyed this turn`() {
        fun setup() = scenario {
            player1 { house(House.DIS); inPlay("dust-imp"); inPlay("charette"); hand("bonesaw") }
            player2 { inPlay("batdrone") }
        }
        val died = setup()
        died.fight("dust-imp", "batdrone")
        died.play("bonesaw")
        assertThat(died.p1.creature("bonesaw").exhausted).isFalse()

        val lived = setup()
        lived.fight("charette", "batdrone")
        lived.play("bonesaw")
        assertThat(lived.p1.creature("bonesaw").exhausted).isTrue()
    }

    @Test
    fun `brabble costs the opponent 1 on your turn and 3 on theirs`() {
        fun setup() = scenario {
            player1 { house(House.DIS); inPlay("brabble"); amber(1) }
            player2 { inPlay("troll"); amber(5) }
        }
        val own = setup()
        own.fight("brabble", "troll")
        assertThat(own.p2.amber).isEqualTo(4)

        val theirs = setup()
        theirs.endTurn()
        theirs.fight("troll", "brabble")
        assertThat(theirs.p2.amber).isEqualTo(2)
    }

    @Test
    fun `break-key unforges only when the opponent is ahead on keys and gives them 6`() {
        fun setup(mine: Int, theirs: Int) = scenario {
            player1 { house(House.DIS); hand("break-key"); keys(mine) }
            player2 { amber(4); keys(theirs) }
        }
        val level = setup(1, 1)
        level.play("break-key")
        assertThat(level.p2.keys).isEqualTo(1)
        assertThat(level.p2.amber).isEqualTo(4)

        val behind = setup(1, 2)
        behind.play("break-key")
        assertThat(behind.p2.keys).isEqualTo(1)
        assertThat(behind.p2.amber).isEqualTo(10)
    }

    @Test
    fun `dark minion deals 1 damage to each enemy creature when destroyed`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("dark-minion") }
            player2 { inPlay("dodger"); inPlay("urchin"); inPlay("nexus") }
        }
        s.fight("dark-minion", "dodger")
        assertThat(s.p1.discard).containsExactly("dark-minion")
        assertThat(s.p2.creature("dodger").damage).isEqualTo(2)
        assertThat(s.p2.creature("nexus").damage).isEqualTo(1)
        assertThat(s.p2.discard).containsExactly("urchin")
    }

    @Test
    fun `desire discounts its own forge by the friendly sins and raises every other key by 4`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("desire"); inPlay("envy"); inPlay("pride"); inPlay("wrath"); amber(9) }
            player2 { amber(11) }
        }
        s.reap("desire")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(4)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `dino-fiend may exalt for 3 damage and steals when destroyed`() {
        fun setup() = scenario {
            player1 { house(House.DIS); hand("dino-fiend") }
            player2 { inPlay("troll") }
        }
        val no = setup()
        no.confirms(false)
        no.play("dino-fiend")
        assertThat(no.p2.creature("troll").damage).isZero()

        val yes = setup()
        yes.confirms(true)
        yes.picks("troll")
        yes.play("dino-fiend")
        assertThat(yes.p1.creature("dino-fiend").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("troll").damage).isEqualTo(3)

        val dies = scenario {
            player1 { house(House.DIS); inPlay("dino-fiend") }
            player2 { amber(1); inPlay("troll") }
        }
        dies.fight("dino-fiend", "troll")
        assertThat(dies.p1.amber).isEqualTo(1)
        assertThat(dies.p2.amber).isZero()
    }

    @Test
    fun `double doom bounces an enemy creature and discards a random card`() {
        val s = scenario {
            player1 { house(House.DIS); hand("double-doom"); inPlay("snag") }
            player2 { inPlay("troll"); hand("bad-penny") }
        }
        val offered = s.picks("troll")
        s.play("double-doom")
        assertThat(offered.single()).containsExactly("troll")
        assertThat(s.p2.hand).hasSize(1)
        assertThat(s.p2.discard).hasSize(1)

        val none = scenario {
            player1 { house(House.DIS); hand("double-doom") }
            player2 { hand("bad-penny") }
        }
        none.play("double-doom")
        assertThat(none.p2.discard).containsExactly("bad-penny")
    }

    @Test
    fun `envy captures everything only with 2 or more sins`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("envy"); inPlay("pride"); inPlay("wrath") }
            player2 { amber(10) }
        }
        s.reap("envy")
        assertThat(s.p1.creature("envy").capturedAmber).isEqualTo(10)

        val alone = scenario {
            player1 { house(House.DIS); inPlay("envy"); inPlay("gub") }
            player2 { amber(10) }
        }
        alone.reap("envy")
        assertThat(alone.p1.creature("envy").capturedAmber).isZero()
    }

    @Test
    fun `essence scale destroys a friend and uses one of the same house`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("dodger"); inPlay("umbra"); inPlay("troll"); artifact("essence-scale") }
            player2 { inPlay("helper-bot") }
        }
        val offered = s.picks("dodger", "umbra")
        s.action("essence-scale")
        assertThat(offered.first()).containsExactlyInAnyOrder("dodger", "umbra", "troll")
        assertThat(s.p1.discard).containsExactly("dodger")
        assertThat(s.p1.creature("umbra").exhausted).isTrue()

        val lone = scenario {
            player1 { house(House.DIS); inPlay("dodger"); inPlay("umbra"); inPlay("troll"); artifact("essence-scale") }
            player2 { }
        }
        lone.picks("troll")
        lone.action("essence-scale")
        assertThat(lone.p1.discard).containsExactly("troll")
        assertThat(lone.p1.creature("umbra").exhausted).isFalse()
    }

    @Test
    fun `gluttony exalts once per sin and later moves all friendly amber to the pool`() {
        val s = scenario {
            player1 {
                house(House.DIS); amber(1); hand("gluttony")
                inPlay("sloth"); inPlay("gub", capturedAmber = 2); inPlay("desire"); inPlay("envy"); inPlay("pride", capturedAmber = 1)
            }
            player2 { amber(2); inPlay("wrath") }
        }
        s.play("gluttony")
        assertThat(s.p1.creature("gluttony").capturedAmber).isEqualTo(5)
        s.p1.creature("gluttony").exhausted = false
        s.reap("gluttony")
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isZero()
        assertThat(s.p1.amber).isEqualTo(10)
    }

    @Test
    fun `greed refills one extra card per friendly sin`() {
        val s = scenario {
            player1 {
                house(House.DIS); amber(1); inPlay("greed"); inPlay("gub"); inPlay("desire"); inPlay("envy"); inPlay("pride")
                hand("shooler"); deck(*Array(20) { "dust-pixie" })
            }
            player2 { inPlay("wrath") }
        }
        s.endTurn()
        assertThat(s.p1.hand).hasSize(10)
    }

    @Test
    fun `grim reminder archives the named house's creatures and chains`() {
        val s = scenario {
            player1 {
                house(House.DIS); hand("grim-reminder"); inPlay("shooler")
                discard("spyyyder", "gub", "lamindra", "troll")
            }
            player2 { }
        }
        s.play("grim-reminder")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("spyyyder", "gub")
        assertThat(s.p1.discard).contains("lamindra", "troll")
        assertThat(s.p1.chains).isEqualTo(1)
    }

    @Test
    fun `hystricog destroys only a damaged creature`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("hystricog", damage = 1) }
            player2 { inPlay("bot-bookton") }
        }
        s.action("hystricog")
        assertThat(s.p1.discard).containsExactly("hystricog")

        val healthy = scenario {
            player1 { house(House.DIS); inPlay("hystricog") }
            player2 { inPlay("bot-bookton") }
        }
        healthy.action("hystricog")
        assertThat(healthy.p1.creatures).hasSize(1)
        assertThat(healthy.p2.creatures).hasSize(1)
    }

    @Test
    fun `imp-losion destroys one friendly and one enemy creature`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("envy"); inPlay("gub"); hand("imp-losion") }
            player2 { inPlay("desire"); inPlay("troll") }
        }
        s.picks("gub", "troll")
        s.play("imp-losion")
        assertThat(s.p1.discard).contains("gub")
        assertThat(s.p2.discard).containsExactly("troll")
    }

    @Test
    fun `lyco-fiend and sacro-fiend steal when destroyed`() {
        listOf("lyco-fiend", "sacro-fiend").forEach { id ->
            // attacked on the other turn: lyco-fiend has skirmish
            val s = scenario {
                player1 { house(House.DIS); inPlay(id); deck(*filler) }
                player2 { amber(2); inPlay("troll") }
            }
            s.endTurn()
            s.fight("troll", id)
            assertThat(s.p1.discard).containsExactly(id)
            assertThat(s.p1.amber).describedAs(id).isEqualTo(1)
            assertThat(s.p2.amber).describedAs(id).isEqualTo(1)
        }
    }

    @Test
    fun `umbra-fiend steals when destroyed`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("umbra-fiend") }
            player2 { amber(1); inPlay("umbra") }
        }
        s.fight("umbra-fiend", "umbra")
        assertThat(s.p1.discard).containsExactly("umbra-fiend")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `mark of dis forces the survivor's house on its controller`() {
        fun setup() = scenario {
            player1 { house(House.DIS); inPlay("dodger"); inPlay("silvertooth"); hand("mark-of-dis") }
            player2 { inPlay("sneklifter"); inPlay("urchin") }
        }
        val dies = setup()
        dies.picks("urchin")
        dies.play("mark-of-dis")
        assertThat(dies.p2.forcedHouseNextTurn).isNull()

        val mine = setup()
        mine.picks("dodger")
        mine.play("mark-of-dis")
        assertThat(mine.p1.creature("dodger").damage).isEqualTo(2)
        assertThat(mine.p1.forcedHouseNextTurn).isEqualTo(mine.p1.creature("dodger").house)

        val warded = setup()
        warded.p2.creature("urchin").ward = true
        warded.picks("urchin")
        warded.play("mark-of-dis")
        assertThat(warded.p2.creature("urchin").ward).isFalse()
        assertThat(warded.p2.forcedHouseNextTurn).isEqualTo(House.SHADOWS)
    }

    @Test
    fun `painmail is archived and destroys its creature when anyone chooses dis`() {
        fun setup(on: String) = scenario {
            player1 { house(House.DIS); inPlay("shooler"); hand("painmail") }
            player2 { inPlay("troll"); inPlay("gub") }
        }.also { it.attach("painmail", on, House.DIS) }

        val own = setup("shooler")
        own.endTurn()
        own.chooseHouse(House.DIS)
        assertThat(own.p1.archives).containsExactly("painmail")
        assertThat(own.p1.discard).containsExactly("shooler")

        val enemy = setup("gub")
        enemy.endTurn()
        enemy.chooseHouse(House.BROBNAR)
        assertThat(enemy.p2.creature("gub").upgrades).hasSize(1)
        enemy.endTurn()
        enemy.chooseHouse(House.DIS)
        assertThat(enemy.p1.archives).containsExactly("painmail")
        assertThat(enemy.p2.discard).containsExactly("gub")

        val warded = setup("shooler")
        warded.p1.creature("shooler").ward = true
        warded.endTurn()
        warded.chooseHouse(House.DIS)
        assertThat(warded.p1.archives).containsExactly("painmail")
        assertThat(warded.p1.creature("shooler").ward).isFalse()
    }

    @Test
    fun `picaroon adds the power of its non-changeling neighbors`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("bad-penny"); inPlay("picaroon"); inPlay("drumble") }
            player2 { }
        }
        s.chooseHouse(House.DIS)
        s.reap("picaroon")
        val printed = s.p1.creature("bad-penny").power + s.p1.creature("drumble").power
        assertThat(s.p1.creature("picaroon").power).isEqualTo(printed)
    }

    @Test
    fun `pride wards each friendly sin`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("envy"); inPlay("pride"); inPlay("wrath"); inPlay("gub") }
            player2 { inPlay("desire") }
        }
        s.reap("pride")
        assertThat(s.p1.creatures.filter { it.ward }.map { it.cardId })
            .containsExactlyInAnyOrder("envy", "pride", "wrath")
        assertThat(s.p2.creature("desire").ward).isFalse()
    }

    @Test
    fun `ritual of tognath destroys two friendly creatures`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("ember-imp"); inPlay("shooler"); inPlay("gub"); hand("ritual-of-tognath") }
            player2 { inPlay("troll") }
        }
        val offered = s.picks("shooler", "gub")
        s.play("ritual-of-tognath")
        assertThat(offered.first()).containsExactlyInAnyOrder("ember-imp", "shooler", "gub")
        assertThat(s.p1.discard).contains("shooler", "gub")
        assertThat(s.p1.board()).containsExactly("ember-imp")
    }

    @Test
    fun `sinder destroys a friendly creature of your choice, itself if alone`() {
        val alone = scenario {
            player1 { house(House.DIS); inPlay("sinder") }
            player2 { inPlay("batdrone") }
        }
        alone.reap("sinder")
        assertThat(alone.p1.discard).containsExactly("sinder")

        val s = scenario {
            player1 { house(House.DIS); inPlay("sinder"); inPlay("dust-imp") }
            player2 { }
        }
        s.picks("dust-imp")
        s.reap("sinder")
        assertThat(s.p1.board()).containsExactly("sinder")
    }

    @Test
    fun `skixuno destroys each other creature, counts them and ends the turn`() {
        fun setup() = scenario {
            player1 { house(House.DIS); hand("skixuno"); inPlay("rotgrub"); inPlay("ember-imp") }
            player2 { inPlay("bloodshard-imp") }
        }
        val s = setup()
        s.play("skixuno")
        assertThat(s.p1.creature("skixuno").powerCounters).isEqualTo(3)
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.game.endPhaseRightNow).isTrue()

        val warded = setup()
        warded.p1.creature("rotgrub").ward = true
        warded.play("skixuno")
        assertThat(warded.p1.creature("skixuno").powerCounters).isEqualTo(2)
        assertThat(warded.p1.board()).contains("rotgrub")
    }

    @Test
    fun `snarette captures at the end of your turn and can empty itself`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("snarette"); deck(*filler) }
            player2 { amber(3) }
        }
        s.endTurn()
        assertThat(s.p1.creature("snarette").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
        s.endTurn()
        s.action("snarette")
        assertThat(s.p1.creature("snarette").capturedAmber).isZero()
    }

    @Test
    fun `stirring grave archives a creature from the discard pile`() {
        val s = scenario {
            player1 {
                house(House.DIS); hand("stirring-grave"); inPlay("buzzle")
                discard("dextre", "way-of-the-bear", "soul-snatcher")
            }
            player2 { }
        }
        val offered = s.chooses("dextre")
        s.play("stirring-grave")
        assertThat(offered.flatten()).containsOnly("dextre")
        assertThat(s.p1.archives).containsExactly("dextre")
    }

    @Test
    fun `techno-fiend cycles on reap and steals when destroyed`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("techno-fiend"); hand("troll"); deck(*filler) }
            player2 { }
        }
        s.reap("techno-fiend")
        assertThat(s.p1.discard).containsExactly("troll")
        assertThat(s.p1.hand).containsExactly("dust-pixie")

        val dies = scenario {
            player1 { house(House.DIS); inPlay("techno-fiend") }
            player2 { amber(2); inPlay("troll") }
        }
        dies.fight("techno-fiend", "troll")
        assertThat(dies.p1.amber).isEqualTo(1)
        assertThat(dies.p2.amber).isEqualTo(1)
    }

    @Test
    fun `turnkey unforges a key and gives it back free when it leaves play`() {
        fun setup(theirKeys: Int) = scenario {
            player1 { house(House.DIS); hand("turnkey", "the-evil-eye") }
            player2 { keys(theirKeys); inPlay("troll"); inPlay("bumpsy") }
        }
        val none = setup(0)
        none.play("turnkey")
        assertThat(none.p2.keys).isZero()

        val two = setup(2)
        two.play("turnkey")
        assertThat(two.p2.keys).isEqualTo(1)
        two.endTurn()
        two.fight("troll", "turnkey")
        assertThat(two.p1.discard).contains("turnkey")
        assertThat(two.p2.keys).isEqualTo(2)
        assertThat(two.p2.amber).isZero()
    }

    @Test
    fun `wrath enrages one enemy creature per friendly sin`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("envy"); inPlay("pride"); inPlay("wrath"); inPlay("gub") }
            player2 { inPlay("desire"); inPlay("dust-imp"); inPlay("troll"); inPlay("culf-the-quiet") }
        }
        s.picks("desire", "troll", "culf-the-quiet")
        s.fight("wrath", "culf-the-quiet")
        assertThat(s.p2.creatures.filter { it.enraged }.map { it.cardId })
            .containsExactlyInAnyOrder("desire", "troll", "culf-the-quiet")
    }

    @Test
    fun `xeno-fiend looks at three on fight and steals when destroyed`() {
        val dies = scenario {
            player1 { house(House.DIS); inPlay("xeno-fiend"); amber(4) }
            player2 { amber(1); inPlay("troll") }
        }
        dies.fight("xeno-fiend", "troll")
        assertThat(dies.p1.amber).isEqualTo(5)
        assertThat(dies.p2.amber).isZero()

        val s = scenario {
            player1 { house(House.DIS); inPlay("xeno-fiend"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        s.chooses("archimedes", "eyegor")
        s.fight("xeno-fiend", "lamindra")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    // edge cases of the specs above

    @Test
    fun `break-key does nothing while you have more keys, xeno-fiend nothing with an empty deck`() {
        val ahead = scenario {
            player1 { house(House.DIS); hand("break-key"); keys(2) }
            player2 { amber(4); keys(1) }
        }
        ahead.play("break-key")
        assertThat(ahead.p2.keys).isEqualTo(1)
        assertThat(ahead.p2.amber).isEqualTo(4)

        listOf(emptyArray<String>(), arrayOf("archimedes")).forEach { pile ->
            val s = scenario {
                player1 { house(House.DIS); inPlay("xeno-fiend"); deck(*pile) }
                player2 { inPlay("lamindra") }
            }
            s.fight("xeno-fiend", "lamindra")
            assertThat(s.p1.hand).isEqualTo(pile.toList())
        }
    }

    @Test
    fun `essence scale can destroy a creature taken by lord invidius and ready invidius`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("lord-invidius"); artifact("essence-scale") }
            player2 { inPlay("silvertooth"); inPlay("umbra") }
        }
        s.picks("silvertooth")
        s.reap("lord-invidius")
        assertThat(s.p1.board()).contains("silvertooth")
        val offered = s.picks("silvertooth", "lord-invidius")
        s.action("essence-scale")
        assertThat(offered.first()).contains("silvertooth")
        assertThat(s.p2.discard).containsExactly("silvertooth")
        // readied and used again: it takes the other creature
        assertThat(s.p1.board()).containsExactlyInAnyOrder("lord-invidius", "umbra")
        assertThat(s.p1.creature("lord-invidius").exhausted).isTrue()
    }

    @Test
    fun `essence scale stops at a warded creature`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("lord-invidius"); inPlay("ember-imp", exhausted = true); artifact("essence-scale") }
            player2 { }
        }
        s.p1.creature("lord-invidius").ward = true
        s.picks("lord-invidius")
        s.action("essence-scale")
        assertThat(s.p1.creature("lord-invidius").ward).isFalse()
        assertThat(s.p1.board()).containsExactlyInAnyOrder("lord-invidius", "ember-imp")
        assertThat(s.p1.creature("ember-imp").exhausted).isTrue()
    }

    private fun mark() = scenario {
        player1 {
            house(House.DIS, House.SHADOWS, House.BROBNAR); inPlay("dodger"); inPlay("silvertooth")
            hand("mark-of-dis"); deck(*filler)
        }
        player2 { house(House.DIS, House.SHADOWS); inPlay("urchin"); inPlay("sneklifter"); inPlay("shadow-self"); deck(*filler) }
    }

    @Test
    fun `mark of dis does not restrict after your own creature dies`() {
        val s = mark()
        s.picks("silvertooth")
        s.play("mark-of-dis")
        assertThat(s.p1.discard).contains("silvertooth")
        assertThat(s.p1.forcedHouseNextTurn).isNull()
    }

    @Test
    fun `mark of dis restricts the opponent whose creature survives, or whose house is absent not at all`() {
        val s = mark()
        s.picks("sneklifter")
        s.play("mark-of-dis")
        assertThat(s.p2.forcedHouseNextTurn).isEqualTo(House.SHADOWS)

        val nobody = scenario {
            player1 { house(House.DIS); hand("mark-of-dis") }
            player2 { house(House.DIS, House.SHADOWS) }
        }
        nobody.play("mark-of-dis")
        assertThat(nobody.p2.forcedHouseNextTurn).isNull()

        val cannot = scenario {
            player1 { house(House.DIS); hand("mark-of-dis"); deck(*filler) }
            player2 { house(House.DIS, House.SHADOWS); inPlay("troll"); deck(*filler) }
        }
        cannot.picks("troll")
        cannot.play("mark-of-dis")
        cannot.p2.creatures.clear()
        cannot.endTurn()
        cannot.chooseHouse(House.DIS)
        assertThat(cannot.p2.activeHouse).isEqualTo(House.DIS)
    }

    @Test
    fun `of two painmails one is archived as its creature is destroyed`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("shooler"); hand("painmail", "painmail") }
            player2 { inPlay("ember-imp") }
        }
        s.attach("painmail", "shooler", House.DIS)
        s.attach("painmail", "shooler", House.DIS)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.archives).containsExactly("painmail")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("shooler", "painmail")
    }

    @Test
    fun `picaroon leaves a changeling neighbor out of the sum`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("bad-penny"); inPlay("picaroon"); inPlay("picaroon"); inPlay("drumble") }
            player2 { }
        }
        s.chooseHouse(House.DIS)
        s.reap("picaroon")
        val drumble = s.p1.creature("drumble").power
        assertThat(s.p1.creatures.filter { it.cardId == "picaroon" }.map { it.power })
            .containsExactly(s.p1.creature("bad-penny").power, drumble)
    }

    @Test
    fun `skixuno gets no counter for a warded creature that soulkeeper then kills`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("pitlord"); inPlay("ember-imp"); hand("skixuno", "soulkeeper") }
            player2 { inPlay("bloodshard-imp") }
        }
        s.p1.creature("pitlord").ward = true
        s.attach("soulkeeper", "bloodshard-imp", House.DIS)
        s.picks("pitlord")
        s.play("skixuno")
        assertThat(s.p1.creature("skixuno").powerCounters).isEqualTo(2)
        assertThat(s.p1.discard).contains("pitlord", "ember-imp")
        assertThat(s.p2.discard).contains("bloodshard-imp")
    }

    @Test
    fun `turnkey gives the key back when it leaves on your turn, whatever keys cost`() {
        fun setup(vararg extra: String) = scenario {
            player1 { house(House.DIS); hand("turnkey", *extra); deck(*filler) }
            player2 { keys(2); inPlay("bumpsy"); deck(*filler) }
        }
        val one = scenario {
            player1 { house(House.DIS); hand("turnkey") }
            player2 { keys(1) }
        }
        one.play("turnkey")
        assertThat(one.p2.keys).isZero()

        // no enemy creature, so gongoozle hits turnkey
        val own = scenario {
            player1 { house(House.DIS); hand("turnkey", "gongoozle") }
            player2 { keys(2) }
        }
        own.play("turnkey")
        own.play("gongoozle")
        assertThat(own.p1.discard).contains("turnkey")
        assertThat(own.p2.keys).isEqualTo(2)
        assertThat(own.p2.amber).isZero()

        val dear = setup("the-evil-eye")
        dear.play("turnkey")
        dear.play("the-evil-eye")
        dear.endTurn()
        dear.fight("bumpsy", "turnkey")
        assertThat(dear.p2.keys).isEqualTo(2)
        assertThat(dear.p2.amber).isZero()
    }
}
