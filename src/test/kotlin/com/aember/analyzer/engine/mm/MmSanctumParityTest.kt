package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of 04-MM, Sanctum. */
class MmSanctumParityTest {

    // angry-mob

    @Test
    fun `angry mob is optional and finds the first angry mob in the deck`() {
        fun setup() = scenario {
            player1 {
                house(House.SANCTUM); inPlay("angry-mob")
                deck("sequis", "krump", "angry-mob", "angry-mob", "brabble")
            }
            player2 { inPlay("gamgee") }
        }
        val declined = setup()
        declined.confirms(false)
        declined.fight("angry-mob", "gamgee")
        assertThat(declined.p1.library).containsExactly("sequis", "krump", "angry-mob", "angry-mob", "brabble")

        val s = setup()
        s.fight("angry-mob", "gamgee")
        assertThat(s.p1.hand).containsExactly("angry-mob")
        assertThat(s.p1.discard).contains("sequis", "krump")
        assertThat(s.p1.library).containsExactly("angry-mob", "brabble")
    }

    // baldric-the-bold

    @Test
    fun `baldric gains amber only against the most powerful enemy, even when it dies`() {
        fun setup() = scenario {
            player1 { house(House.SANCTUM); amber(1); inPlay("baldric-the-bold"); inPlay("tantadlin") }
            player2 { inPlay("ember-imp"); inPlay("troll") }
        }
        val weak = setup()
        weak.fight("baldric-the-bold", "ember-imp")
        assertThat(weak.p1.amber).isEqualTo(1)

        val strong = setup()
        strong.fight("baldric-the-bold", "troll")
        assertThat(strong.p1.amber).isEqualTo(3)
    }

    // berinon

    @Test
    fun `berinon is enraged by any mutant creature entering play and captures 2 on reap`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("berinon"); hand("bulwark", "bull-wark") }
            player2 { amber(4); hand("munchling") }
        }
        s.reap("berinon")
        assertThat(s.p1.creature("berinon").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
        s.play("bulwark")
        assertThat(s.p1.creature("berinon").enraged).isFalse()
        s.play("bull-wark")
        assertThat(s.p1.creature("berinon").enraged).isTrue()
    }

    // book-of-malefaction

    @Test
    fun `book of malefaction counts stolen amber and spends a warrant to purge`() {
        val s = scenario {
            player1 { house(House.LOGOS); amber(2); artifact("book-of-malefaction"); inPlay("dysania"); deck(*filler) }
            player2 { amber(3); inPlay("silvertooth"); hand("swindle") }
        }
        s.omni("book-of-malefaction")
        assertThat(s.p2.creatures).hasSize(1)
        s.p1.artifact("book-of-malefaction").exhausted = false
        s.endTurn()
        s.play("swindle")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p1.artifact("book-of-malefaction").counters["warrant"]).isEqualTo(2)
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        val offered = s.picks("silvertooth")
        s.omni("book-of-malefaction")
        assertThat(offered.single()).containsExactlyInAnyOrder("dysania", "silvertooth")
        assertThat(s.p2.purged).containsExactly("silvertooth")
        assertThat(s.p1.artifact("book-of-malefaction").counters["warrant"]).isEqualTo(1)
    }

    // bring-low

    @Test
    fun `bring low captures all but 5, spread as chosen`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("lord-golgotha"); inPlay("sequis"); hand("bring-low") }
            player2 { amber(8); inPlay("troll") }
        }
        val offered = s.picks("lord-golgotha", "sequis", "sequis")
        s.play("bring-low")
        assertThat(offered.first()).containsExactlyInAnyOrder("lord-golgotha", "sequis")
        assertThat(s.p1.creature("lord-golgotha").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("sequis").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `bring low does nothing at 5 or with no friendly creature`() {
        val five = scenario {
            player1 { house(House.SANCTUM); inPlay("sequis"); hand("bring-low") }
            player2 { amber(5) }
        }
        five.play("bring-low")
        assertThat(five.p2.amber).isEqualTo(5)

        val empty = scenario {
            player1 { house(House.SANCTUM); hand("bring-low") }
            player2 { amber(20) }
        }
        empty.play("bring-low")
        assertThat(empty.p2.amber).isEqualTo(20)
    }

    // bull-wark

    @Test
    fun `bull-wark gives its neighbors assault 2, adding to their own`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("dust-imp"); inPlay("bull-wark"); inPlay("ancient-bear"); inPlay("munchling") }
            player2 { inPlay("batdrone") }
        }
        s.chooseHouse(House.SANCTUM)
        com.aember.analyzer.domain.engine.effects.EffectRegistry
            .recalculate(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game)
        assertThat(s.p1.creature("dust-imp").keywordValue(Keyword.ASSAULT)).isEqualTo(2)
        assertThat(s.p1.creature("ancient-bear").keywordValue(Keyword.ASSAULT)).isEqualTo(4)
        assertThat(s.p1.creature("munchling").keywordValue(Keyword.ASSAULT)).isZero()
    }

    // burning-glare

    @Test
    fun `burning glare stuns one enemy creature or every enemy mutant`() {
        fun setup() = scenario {
            player1 { house(House.SANCTUM); inPlay("pismire"); hand("burning-glare") }
            player2 { inPlay("keyfrog"); inPlay("techno-beast"); inPlay("professor-terato") }
        }
        val one = setup()
        one.chooses("creature")
        val offered = one.picks("keyfrog")
        one.play("burning-glare")
        assertThat(offered.single()).containsExactlyInAnyOrder("keyfrog", "techno-beast", "professor-terato")
        assertThat(one.p2.creatures.filter { it.stun }.map { it.cardId }).containsExactly("keyfrog")

        val all = setup()
        all.chooses("mutants")
        all.play("burning-glare")
        assertThat(all.p2.creatures.filter { it.stun }.map { it.cardId })
            .containsExactlyInAnyOrder("techno-beast", "professor-terato")
        assertThat(all.p1.creature("pismire").stun).isFalse()
    }

    // call-to-action

    @Test
    fun `call to action readies friendly knights only`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM); hand("call-to-action")
                inPlay("francus", exhausted = true); inPlay("gatekeeper", exhausted = true)
                inPlay("duma-the-martyr", exhausted = true)
            }
            player2 { inPlay("bulwark", exhausted = true) }
        }
        s.play("call-to-action")
        assertThat(s.p1.creature("francus").exhausted).isFalse()
        assertThat(s.p1.creature("gatekeeper").exhausted).isFalse()
        assertThat(s.p1.creature("duma-the-martyr").exhausted).isTrue()
        assertThat(s.p2.creature("bulwark").exhausted).isTrue()
    }

    // commandeer

    @Test
    fun `commandeer captures after each other card played`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("dust-pixie"); hand("commandeer", "sequis", "francus") }
            player2 { amber(3) }
        }
        val offered = s.picks("sequis", "sequis")
        s.play("commandeer")
        assertThat(s.p2.amber).isEqualTo(3)
        s.play("sequis")
        assertThat(offered.single()).containsExactlyInAnyOrder("dust-pixie", "sequis")
        assertThat(s.p1.creature("sequis").capturedAmber).isEqualTo(1)
        s.play("francus")
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // dino-knight

    @Test
    fun `dino-knight may exalt to deal 3 damage`() {
        fun setup() = scenario {
            player1 { house(House.SANCTUM); hand("dino-knight") }
            player2 { inPlay("troll") }
        }
        val yes = setup()
        yes.confirms(true)
        val offered = yes.picks("troll")
        yes.play("dino-knight")
        assertThat(offered.single()).containsExactlyInAnyOrder("troll", "dino-knight")
        assertThat(yes.p1.creature("dino-knight").capturedAmber).isEqualTo(1)
        assertThat(yes.p2.creature("troll").damage).isEqualTo(3)

        val no = setup()
        no.confirms(false)
        no.play("dino-knight")
        assertThat(no.p1.creature("dino-knight").capturedAmber).isZero()
        assertThat(no.p2.creature("troll").damage).isZero()
    }

    // dmo-knight

    @Test
    fun `dmo-knight steals for its controller when destroyed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); amber(1); inPlay("troll") }
            player2 { inPlay("dmo-knight") }
        }
        s.fight("troll", "dmo-knight")
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // fangs-of-gizelhart

    @Test
    fun `fangs of gizelhart purges the most powerful creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("bad-penny"); hand("fangs-of-gizelhart") }
            player2 { inPlay("truebaru") }
        }
        s.play("fangs-of-gizelhart")
        assertThat(s.p2.purged).containsExactly("truebaru")
        assertThat(s.p1.board()).containsExactly("bad-penny")
    }

    // font-of-the-eye

    @Test
    fun `font of the eye captures only after an enemy creature was destroyed`() {
        fun setup() = scenario {
            player1 { house(House.BROBNAR); inPlay("bumpsy"); artifact("font-of-the-eye") }
            player2 { amber(3); inPlay("selwyn-the-fence") }
        }
        val quiet = setup()
        quiet.omni("font-of-the-eye")
        assertThat(quiet.p2.amber).isEqualTo(3)

        val s = setup()
        s.fight("bumpsy", "selwyn-the-fence")
        s.omni("font-of-the-eye")
        assertThat(s.p1.creature("bumpsy").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // gizelhart-s-standard

    @Test
    fun `gizelhart's standard exalts a friendly creature and armors the ones with amber`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("mother-northelle"); inPlay("troll"); hand("gizelhart-s-standard") }
            player2 { inPlay("collector-worm") }
        }
        val offered = s.picks("mother-northelle")
        s.play("gizelhart-s-standard")
        assertThat(offered.single()).containsExactlyInAnyOrder("mother-northelle", "troll")
        assertThat(s.p1.creature("mother-northelle").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("mother-northelle").armor).isEqualTo(1)
        assertThat(s.p1.creature("troll").armor).isZero()
    }

    // gizelhart-s-wrath

    @Test
    fun `gizelhart's wrath destroys each mutant creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("gizelhart-s-wrath"); inPlay("dust-imp"); inPlay("munchling") }
            player2 { inPlay("batdrone"); inPlay("bot-bookton") }
        }
        s.play("gizelhart-s-wrath")
        assertThat(s.p1.board()).containsExactly("dust-imp")
        assertThat(s.p2.board()).containsExactly("batdrone")
    }

    // gizelhart-s-zealot

    @Test
    fun `gizelhart's zealot enters ready and enraged, and can only fight`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("gizelhart-s-zealot") }
            player2 { inPlay("niffle-ape") }
        }
        s.play("gizelhart-s-zealot")
        val zealot = s.p1.creature("gizelhart-s-zealot")
        assertThat(zealot.enraged).isTrue()
        assertThat(zealot.exhausted).isFalse()
        assertThat(s.canReap(zealot)).isFalse()
        s.fight("gizelhart-s-zealot", "niffle-ape")
        assertThat(zealot.damage).isEqualTo(3)
        assertThat(zealot.enraged).isFalse()
    }

    // lieutenant-gorvenal

    @Test
    fun `lieutenant gorvenal captures after any friendly fight it survives`() {
        fun setup() = scenario {
            player1 { house(House.SANCTUM); amber(3); inPlay("lieutenant-gorvenal"); inPlay("dis-ambassador"); inPlay("sequis") }
            player2 { amber(3); inPlay("silvertooth"); inPlay("troll"); inPlay("briar-grubbling") }
        }
        val own = setup()
        own.fight("lieutenant-gorvenal", "silvertooth")
        assertThat(own.p1.creature("lieutenant-gorvenal").capturedAmber).isEqualTo(1)
        assertThat(own.p2.amber).isEqualTo(2)

        val hazardous = setup()
        hazardous.fight("dis-ambassador", "briar-grubbling", house = House.SANCTUM)
        assertThat(hazardous.p1.discard).contains("dis-ambassador")
        assertThat(hazardous.p1.creature("lieutenant-gorvenal").capturedAmber).isEqualTo(1)

        val dies = setup()
        dies.fight("lieutenant-gorvenal", "troll")
        assertThat(dies.p1.discard).contains("lieutenant-gorvenal")
        assertThat(dies.p2.amber).isEqualTo(3)

        val enemy = setup()
        enemy.endTurn()
        enemy.fight("silvertooth", "sequis")
        assertThat(enemy.p1.creature("lieutenant-gorvenal").capturedAmber).isZero()
    }

    // mad-prophet-gizelhart

    @Test
    fun `mad prophet gizelhart heals non-mutants from the center and gains amber for each`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("sequis"); inPlay("mad-prophet-gizelhart"); inPlay("troll", damage = 1) }
            player2 { amber(1); inPlay("dodger", damage = 1); inPlay("hapsis", damage = 1) }
        }
        s.useAbility("mad-prophet-gizelhart", "Granted:Heal:mad-prophet-gizelhart#0-2")
        assertThat(s.p1.creature("troll").damage).isZero()
        assertThat(s.p2.creature("dodger").damage).isZero()
        assertThat(s.p2.creature("hapsis").damage).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // mberheart

    @Test
    fun `mberheart exalts, wards and fully heals a friendly creature`() {
        val s = scenario {
            player1 { house(House.SANCTUM); artifact("mberheart"); inPlay("bulwark", damage = 2); inPlay("bull-wark") }
            player2 { inPlay("troll") }
        }
        val offered = s.picks("bulwark")
        s.action("mberheart")
        assertThat(offered.single()).containsExactlyInAnyOrder("bulwark", "bull-wark")
        val bulwark = s.p1.creature("bulwark")
        assertThat(bulwark.damage).isZero()
        assertThat(bulwark.ward).isTrue()
        assertThat(bulwark.capturedAmber).isEqualTo(1)
    }

    // purify

    @Test
    fun `purify purges a mutant and brings the next non-mutant creature of its controller's deck`() {
        fun setup() = scenario {
            player1 {
                house(House.SANCTUM); inPlay("dis-ambassador"); inPlay("pismire"); hand("purify")
                deck("munchling", "sequis", "commandeer")
            }
            player2 { inPlay("gamgee"); inPlay("trimble"); deck("jargogle", "urchin", "hock") }
        }
        val own = setup()
        val offered = own.picks("pismire")
        own.play("purify")
        assertThat(offered.single()).containsExactlyInAnyOrder("pismire", "trimble")
        assertThat(own.p1.purged).containsExactly("pismire")
        assertThat(own.p1.board()).contains("sequis")
        assertThat(own.p1.discard).contains("munchling")
        assertThat(own.p1.library).containsExactly("commandeer")

        val enemy = setup()
        enemy.picks("trimble")
        enemy.play("purify")
        assertThat(enemy.p2.board()).containsExactly("gamgee", "urchin")
        assertThat(enemy.p2.discard).containsExactly("jargogle")
        assertThat(enemy.p2.library).containsExactly("hock")
    }

    @Test
    fun `purify does not put half of a gigantic creature into play`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM); inPlay("lyco-saurus"); hand("purify")
                deck("sacro-saurus", "ultra-gravitron", "nerotaurus")
            }
            player2 { }
        }
        s.play("purify")
        assertThat(s.p1.purged).containsExactly("lyco-saurus")
        assertThat(s.p1.board()).isEmpty()
        assertThat(s.p1.discard).contains("sacro-saurus", "ultra-gravitron")
        assertThat(s.p1.library).containsExactly("nerotaurus")
    }

    // seeker-of-truth

    @Test
    fun `seeker of truth may fight with a ready non-sanctum friend`() {
        fun setup() = scenario {
            player1 {
                house(House.SANCTUM); inPlay("troll", exhausted = true); inPlay("seeker-of-truth"); inPlay("bulwark")
                inPlay("flaxia")
            }
            player2 { inPlay("batdrone"); inPlay("lamindra") }
        }
        val s = setup()
        val offered = s.picks("flaxia")
        s.fight("seeker-of-truth", "lamindra")
        assertThat(offered.single()).containsExactly("flaxia")
        assertThat(s.p1.creature("flaxia").exhausted).isTrue()

        // optional: a fight that only loses the friend is not taken
        val declined = scenario {
            player1 { house(House.SANCTUM); inPlay("seeker-of-truth"); inPlay("flaxia") }
            player2 { inPlay("batdrone"); inPlay("troll") }
        }
        declined.fight("seeker-of-truth", "batdrone")
        assertThat(declined.p1.creature("flaxia").exhausted).isFalse()
    }

    // squire-alys, techno-knight, xeno-knight

    @Test
    fun `squire alys captures 2 on play`() {
        val s = scenario {
            player1 { house(House.SANCTUM); hand("squire-alys") }
            player2 { amber(3) }
        }
        s.play("squire-alys")
        assertThat(s.p1.creature("squire-alys").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `techno-knight discards a card and draws one on reap`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("techno-knight"); hand("troll"); deck(*filler) }
            player2 { }
        }
        s.reap("techno-knight")
        assertThat(s.p1.discard).containsExactly("troll")
        assertThat(s.p1.hand).containsExactly("dust-pixie")
    }

    @Test
    fun `xeno-knight takes one of the top three and puts one on the bottom`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("xeno-knight"); deck("archimedes", "titan-mechanic", "eyegor", "troll") }
            player2 { inPlay("lamindra") }
        }
        val offered = s.chooses("archimedes", "eyegor")
        s.fight("xeno-knight", "lamindra")
        assertThat(offered.first()).containsExactly("archimedes", "titan-mechanic", "eyegor")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).containsExactly("titan-mechanic", "troll", "eyegor")
    }

    @Test
    fun `xeno-knight with a one-card deck just takes it`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("xeno-knight"); deck("archimedes") }
            player2 { inPlay("lamindra") }
        }
        s.fight("xeno-knight", "lamindra")
        assertThat(s.p1.hand).containsExactly("archimedes")
        assertThat(s.p1.library).isEmpty()
    }

    // edge cases of the specs above

    @Test
    fun `berinon answers the opponent's mutants too`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("berinon"); deck(*filler) }
            player2 { hand("munchling", "dextre"); deck(*filler) }
        }
        s.endTurn()
        s.play("dextre", house = House.LOGOS)
        assertThat(s.p1.creature("berinon").enraged).isFalse()
        s.play("munchling", house = House.LOGOS)
        assertThat(s.p1.creature("berinon").enraged).isTrue()
        assertThat(s.p2.creature("munchling").enraged).isFalse()
    }

    @Test
    fun `book of malefaction ignores amber that is given`() {
        val s = scenario {
            player1 { house(House.SANCTUM); amber(2); artifact("book-of-malefaction"); artifact("font-of-the-eye"); deck(*filler) }
            player2 { amber(3); hand("tentacus"); deck(*filler) }
        }
        s.endTurn()
        s.play("tentacus", house = House.DIS)
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        s.omni("font-of-the-eye")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p1.artifact("book-of-malefaction").counters["warrant"] ?: 0).isZero()
    }

    @Test
    fun `burning glare with nothing to stun`() {
        val none = scenario {
            player1 { house(House.SANCTUM); hand("burning-glare") }
            player2 { }
        }
        none.play("burning-glare")
        assertThat(none.p1.discard).containsExactly("burning-glare")

        val noMutants = scenario {
            player1 { house(House.SANCTUM); inPlay("pismire"); hand("burning-glare") }
            player2 { inPlay("keyfrog"); inPlay("dextre") }
        }
        noMutants.chooses("mutants")
        noMutants.play("burning-glare")
        assertThat((noMutants.p1.creatures + noMutants.p2.creatures).none { it.stun }).isTrue()
    }

    private fun gorvenal() = scenario {
        player1 {
            house(House.SANCTUM); amber(3); inPlay("lieutenant-gorvenal"); inPlay("dis-ambassador")
            inPlay("sequis"); inPlay("praefectus-ludo"); inPlay("bull-wark")
        }
        player2 { amber(3); inPlay("silvertooth"); inPlay("gamgee") }
    }

    @Test
    fun `lieutenant gorvenal captures for an assault kill and for friends' fights`() {
        val assault = gorvenal()
        assault.fight("bull-wark", "gamgee")
        assertThat(assault.p1.creature("bull-wark").damage).isZero()
        assertThat(assault.p1.creature("lieutenant-gorvenal").capturedAmber).isEqualTo(1)
        assertThat(assault.p2.amber).isEqualTo(2)

        listOf("sequis", "dis-ambassador").forEach { friend ->
            val s = gorvenal()
            s.fight(friend, "silvertooth", house = House.SANCTUM)
            assertThat(s.p1.creature("lieutenant-gorvenal").capturedAmber).describedAs(friend).isEqualTo(1)
            assertThat(s.p2.amber).describedAs(friend).isEqualTo(2)
        }
    }

    @Test
    fun `lieutenant gorvenal ignores an exiled creature fighting for the opponent`() {
        listOf("citizen-shrix", "troll").forEach { target ->
            val s = scenario {
                player1 {
                    house(House.SAURIAN); inPlay("lieutenant-gorvenal"); inPlay("citizen-shrix"); inPlay("troll")
                    inPlay("bulwark"); hand("exile"); deck(*filler)
                }
                player2 { inPlay("barrister-joya"); deck(*filler) }
            }
            s.picks("bulwark")
            s.play("exile")
            s.endTurn()
            assertThat(s.p2.board()).contains("bulwark")
            s.fight("bulwark", target, house = House.SANCTUM)
            assertThat(s.p1.creature("lieutenant-gorvenal").capturedAmber).describedAs(target).isZero()
        }
    }

    @Test
    fun `purify discards both halves of a gigantic creature on the way`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("lyco-saurus"); hand("purify"); deck("deusillus", "deusillus2", "nerotaurus") }
            player2 { }
        }
        s.play("purify")
        assertThat(s.p1.discard).contains("deusillus", "deusillus2")
        assertThat(s.p1.library).containsExactly("nerotaurus")
    }

    @Test
    fun `bring low below 5 and xeno-knight with an empty deck do nothing`() {
        val low = scenario {
            player1 { house(House.SANCTUM); inPlay("sequis"); hand("bring-low") }
            player2 { amber(4) }
        }
        low.play("bring-low")
        assertThat(low.p2.amber).isEqualTo(4)

        val empty = scenario {
            player1 { house(House.SANCTUM); inPlay("xeno-knight") }
            player2 { inPlay("lamindra") }
        }
        empty.fight("xeno-knight", "lamindra")
        assertThat(empty.p1.hand).isEmpty()
    }
}
