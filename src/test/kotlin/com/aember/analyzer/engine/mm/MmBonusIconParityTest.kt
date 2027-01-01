package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of the Mass Mutation cards that change, read or resolve bonus icons. */
class MmBonusIconParityTest {

    private fun Scenario.keyword(id: String, name: String) =
        p1.creature(id).keywords[name] ?: 0

    // adaptoid

    private fun adaptoid() = scenario {
        player1 {
            house(House.LOGOS); amber(1); inPlay("adaptoid")
            hand("archimedes", "data-forge", "hologrammophone", "backup-copy", "dimension-door"); deck(*filler)
        }
        player2 {
            amber(4); inPlay("lamindra"); inPlay("code-monkey"); inPlay("brain-eater"); hand("whistling-darts"); deck(*filler)
        }
    }.also { it.enhance("archimedes", "draw") }

    @Test
    fun `adaptoid gains nothing from a card without a bonus icon`() {
        val s = adaptoid()
        s.play("dimension-door")
        s.fight("adaptoid", "lamindra")
        assertThat(s.keyword("adaptoid", "assault")).isZero()
        assertThat(s.p1.creature("adaptoid").armor).isZero()
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p2.board()).contains("lamindra")
    }

    @Test
    fun `adaptoid may take armor after an action`() {
        val s = adaptoid()
        s.chooses("armor")
        s.play("data-forge")
        assertThat(s.p1.creature("adaptoid").armor).isEqualTo(2)
        assertThat(s.keyword("adaptoid", "assault")).isZero()
        s.fight("adaptoid", "lamindra")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(4)
        assertThat(s.p2.board()).contains("lamindra")
    }

    @Test
    fun `adaptoid may take assault after an upgrade`() {
        val s = adaptoid()
        s.chooses("assault")
        s.attach("backup-copy", "adaptoid", House.LOGOS)
        assertThat(s.keyword("adaptoid", "assault")).isEqualTo(2)
        s.fight("adaptoid", "lamindra")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.discard).contains("lamindra")
    }

    @Test
    fun `adaptoid may take a stealing fight ability after a creature`() {
        val s = adaptoid()
        s.chooses("fight-steal")
        s.play("archimedes")
        s.fight("adaptoid", "lamindra")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `adaptoid's gains stack and end with the turn`() {
        val s = adaptoid()
        s.chooses("fight-steal", "armor", "armor", "assault")
        s.play("archimedes")
        s.play("data-forge")
        s.play("hologrammophone")
        s.attach("backup-copy", "adaptoid", House.LOGOS)
        assertThat(s.keyword("adaptoid", "assault")).isEqualTo(2)
        assertThat(s.p1.creature("adaptoid").armor).isEqualTo(4)
        s.fight("adaptoid", "brain-eater")
        assertThat(s.p2.discard).contains("brain-eater")
        assertThat(s.p1.creature("adaptoid").damage).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p2.amber).isEqualTo(3)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.keyword("adaptoid", "assault")).isZero()
        assertThat(s.p1.creature("adaptoid").armor).isZero()
    }

    @Test
    fun `two fight steals are two steals`() {
        val s = adaptoid()
        s.chooses("fight-steal", "fight-steal")
        s.play("archimedes")
        s.play("data-forge")
        s.fight("adaptoid", "lamindra")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `adaptoid ignores the opponent's cards`() {
        val s = adaptoid()
        var asked = 0
        s.game.cardChooser = { _, _ -> asked++; null }
        s.endTurn()
        s.play("whistling-darts", house = House.SHADOWS)
        assertThat(asked).isZero()
        assertThat(s.p1.creature("adaptoid").armor).isZero()
    }

    // chronus

    private fun chronus() = scenario {
        player1 {
            house(House.LOGOS); inPlay("chronus"); inPlay("doc-bookton")
            hand("dextre", "tautau-vapors", "poke", "mimic-gel"); deck(*filler)
        }
        player2 { amber(2); hand("mab-the-mad"); deck(*filler) }
    }

    @Test
    fun `chronus may decline to archive`() {
        val s = chronus()
        s.enhance("dextre", "amber", "draw", "amber")
        s.confirms(false)
        s.play("dextre")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.archives).isEmpty()
    }

    @Test
    fun `chronus archives a card after a draw icon`() {
        val s = chronus()
        s.enhance("dextre", "amber", "amber", "draw")
        s.confirms(true)
        val offered = s.chooses("mimic-gel")
        s.play("dextre")
        assertThat(offered.single()).contains("poke", "tautau-vapors", "mimic-gel").doesNotContain("dextre")
        assertThat(s.p1.archives).containsExactly("mimic-gel")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `chronus acts after each draw icon`() {
        val s = chronus()
        s.enhance("dextre", "draw", "draw", "draw", "draw")
        s.confirms(true, true, true, false)
        s.chooses("mimic-gel", "poke", "tautau-vapors")
        s.play("dextre")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("mimic-gel", "poke", "tautau-vapors")
        assertThat(s.p1.hand).hasSize(4)
        assertThat(s.p1.amber).isZero()
    }

    @Test
    fun `a draw icon resolves after the printed amber and chronus can decline`() {
        val s = chronus()
        s.enhance("poke", "draw")
        s.confirms(false)
        s.play("poke")
        assertThat(s.p1.hand).hasSize(4)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `chronus is quiet without draw icons and on the opponent's draw icons`() {
        val s = chronus()
        s.enhance("dextre", "amber", "amber")
        var asked = 0
        s.game.confirmChooser = { _, _ -> asked++; true }
        s.play("dextre")
        assertThat(s.p1.amber).isEqualTo(2)
        s.endTurn()
        s.enhance("mab-the-mad", "draw", "amber")
        s.play("mab-the-mad", house = House.UNTAMED)
        assertThat(asked).isZero()
    }

    @Test
    fun `chronus acts before the played card's own effect`() {
        val s = chronus()
        s.enhance("tautau-vapors", "draw", "amber", "amber")
        s.confirms(false)
        s.play("tautau-vapors")
        assertThat(s.p1.hand).hasSize(5)
        assertThat(s.p1.archives).hasSize(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `a mimic gel copying chronus archives too`() {
        val s = chronus()
        s.enhance("dextre", "draw")
        s.picks("chronus")
        s.play("mimic-gel", flank = 0)
        s.confirms(true, true)
        s.chooses("poke", "tautau-vapors")
        s.play("dextre")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("poke", "tautau-vapors")
        assertThat(s.p1.amber).isZero()
    }

    // ensign-el-samra

    private fun elSamra() = scenario {
        player1 {
            house(House.STAR_ALLIANCE); inPlay("ensign-el-samra")
            hand("virtuous-works", "tautau-vapors"); deck(*filler)
        }
        player2 { amber(2); inPlay("troll") }
    }

    @Test
    fun `el-samra reveals a card and resolves its icons`() {
        val nothing = elSamra()
        nothing.chooses("tautau-vapors")
        nothing.action("ensign-el-samra")
        assertThat(nothing.p1.amber).isZero()
        assertThat(nothing.p1.hand).contains("tautau-vapors")

        val printed = elSamra()
        printed.chooses("virtuous-works")
        printed.action("ensign-el-samra")
        assertThat(printed.p1.amber).isEqualTo(3)
        assertThat(printed.p1.hand).contains("virtuous-works")
    }

    @Test
    fun `el-samra resolves enhancements too`() {
        val s = elSamra()
        s.enhance("virtuous-works", "amber", "draw", "damage")
        val key = s.p1.hand.first { it.startsWith("virtuous-works") }
        s.chooses(key)
        s.picks("troll")
        s.action("ensign-el-samra")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p1.hand).hasSize(3)
        assertThat(s.p2.creature("troll").damage).isEqualTo(1)
    }

    // fission-bloom

    private fun bloom() = scenario {
        player1 { house(House.LOGOS); artifact("fission-bloom"); hand("timetraveller", "neuro-syphon"); deck(*filler) }
        player2 { inPlay("batdrone") }
    }

    @Test
    fun `fission bloom resolves the next card's icons once more, and only the next`() {
        val s = bloom()
        s.action("fission-bloom")
        s.play("neuro-syphon")
        assertThat(s.p1.amber).isEqualTo(2)
        s.p1.hand.add("neuro-syphon")
        s.play("neuro-syphon")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    // lcdr-trigon

    private fun trigon(top: String?) = scenario {
        player1 {
            house(House.STAR_ALLIANCE); amber(1); inPlay("troll"); inPlay("lcdr-trigon")
            if (top != null) deck(top, "mab-the-mad")
        }
        player2 { amber(4); inPlay("batdrone") }
    }

    @Test
    fun `trigon discards the top card and resolves its icons`() {
        val empty = trigon(null)
        empty.reap("lcdr-trigon")
        assertThat(empty.p1.amber).isEqualTo(2)

        val none = trigon("ancient-bear")
        none.reap("lcdr-trigon")
        assertThat(none.p1.amber).isEqualTo(2)
        assertThat(none.p1.discard).containsExactly("ancient-bear")

        val one = trigon("mab-the-mad")
        one.reap("lcdr-trigon")
        assertThat(one.p1.amber).isEqualTo(3)
    }

    @Test
    fun `trigon resolves amber, draw and capture icons`() {
        val s = trigon("mab-the-mad")
        s.p1.library.add("dust-pixie")
        s.enhance("mab-the-mad", "amber", "draw", "capture")
        s.picks("troll")
        s.reap("lcdr-trigon")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.discard).hasSize(1)
    }

    // maleficorn

    private fun maleficorn() = scenario {
        player1 {
            house(House.DIS); inPlay("troll"); inPlay("maleficorn")
            hand("binding-irons", "guilty-hearts", "gongoozle"); deck(*filler)
        }
        player2 { amber(2); inPlay("alaka"); inPlay("brammo"); inPlay("groggins"); hand("burn-the-stockpile"); deck(*filler) }
    }

    @Test
    fun `maleficorn adds 1D to an enemy creature a damage icon hurts`() {
        val s = maleficorn()
        s.enhance("binding-irons", "damage", "damage")
        s.picks("alaka", "groggins")
        s.play("binding-irons")
        assertThat(s.p2.creature("alaka").damage).isEqualTo(2)
        assertThat(s.p2.creature("groggins").damage).isEqualTo(2)
    }

    @Test
    fun `maleficorn adds nothing when armor stops the icon`() {
        val stopped = maleficorn()
        stopped.enhance("binding-irons", "damage", "damage")
        stopped.picks("alaka", "brammo")
        stopped.play("binding-irons")
        assertThat(stopped.p2.creature("brammo").damage).isZero()

        val through = maleficorn()
        through.enhance("binding-irons", "damage", "damage")
        through.picks("brammo", "brammo")
        through.play("binding-irons")
        assertThat(through.p2.creature("brammo").damage).isEqualTo(2)
    }

    @Test
    fun `maleficorn ignores friendly targets and damage that is not from an icon`() {
        val friendly = maleficorn()
        friendly.enhance("binding-irons", "damage", "damage")
        friendly.picks("troll", "troll")
        friendly.play("binding-irons")
        assertThat(friendly.p1.creature("troll").damage).isEqualTo(2)

        // Gongoozle takes no scripted target, so brammo is alone here
        val other = maleficorn()
        other.p2.creatures.removeAll { it.cardId != "brammo" }
        other.play("gongoozle")
        assertThat(other.p2.creature("brammo").damage).isEqualTo(2)
    }

    @Test
    fun `maleficorn also answers the opponent's damage icon on their own creature`() {
        val theirs = maleficorn()
        theirs.endTurn()
        theirs.enhance("burn-the-stockpile", "damage")
        theirs.picks("alaka")
        theirs.play("burn-the-stockpile", house = House.BROBNAR)
        assertThat(theirs.p2.creature("alaka").damage).isEqualTo(2)

        val mine = maleficorn()
        mine.endTurn()
        mine.enhance("burn-the-stockpile", "damage")
        mine.picks("troll")
        mine.play("burn-the-stockpile", house = House.BROBNAR)
        assertThat(mine.p1.creature("troll").damage).isEqualTo(1)
    }

    // mindfire

    private fun mindfire(theirs: String?) = scenario {
        player1 { house(House.DIS); hand("mindfire"); amber(3) }
        player2 { amber(6); if (theirs != null) hand(theirs) }
    }

    @Test
    fun `mindfire steals 1 for each icon on the discarded card`() {
        val empty = mindfire(null)
        empty.play("mindfire")
        assertThat(empty.p1.amber).isEqualTo(3)
        assertThat(empty.p2.amber).isEqualTo(6)

        val none = mindfire("lamindra")
        none.play("mindfire")
        assertThat(none.p2.discard).containsExactly("lamindra")
        assertThat(none.p2.amber).isEqualTo(6)

        val printed = mindfire("mab-the-mad")
        printed.play("mindfire")
        assertThat(printed.p1.amber).isEqualTo(4)
        assertThat(printed.p2.amber).isEqualTo(5)

        val enhanced = mindfire("lamindra")
        enhanced.enhance("lamindra", "amber", "amber", "draw", "draw")
        enhanced.play("mindfire")
        assertThat(enhanced.p1.amber).isEqualTo(7)
        assertThat(enhanced.p2.amber).isEqualTo(2)
    }

    // reclaimed-by-nature

    private fun reclaimed() = scenario {
        player1 {
            house(House.UNTAMED); artifact("vineapple-tree"); inPlay("gebuk")
            hand("flaxia", "reclaimed-by-nature"); deck(*filler)
        }
        player2 { artifact("evasion-sigil"); inPlay("troll"); artifact("customs-office"); amber(2) }
    }.also { it.enhance("evasion-sigil", "amber", "draw", "damage") }

    @Test
    fun `reclaimed by nature purges any artifact and resolves its icons`() {
        val none = reclaimed()
        val offered = none.picks("customs-office")
        none.play("reclaimed-by-nature")
        assertThat(offered.single()).containsExactlyInAnyOrder("vineapple-tree", "customs-office", "evasion-sigil")
        assertThat(none.p2.purged).containsExactly("customs-office")
        assertThat(none.p1.amber).isEqualTo(1)

        val printed = reclaimed()
        printed.picks("vineapple-tree")
        printed.play("reclaimed-by-nature")
        assertThat(printed.p1.purged).containsExactly("vineapple-tree")
        assertThat(printed.p1.amber).isEqualTo(2)
    }

    @Test
    fun `reclaimed by nature resolves enhancements of the purged artifact`() {
        val s = reclaimed()
        s.picks("evasion-sigil", "troll")
        s.play("reclaimed-by-nature")
        assertThat(s.p2.purged).hasSize(1)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.p2.creature("troll").damage).isEqualTo(1)
    }

    // scrivener-favian

    private fun favian(theirs: Int = 2, amphora: Boolean = false) = scenario {
        player1 {
            house(House.UNTAMED); inPlay("scrivener-favian"); inPlay("senator-shrix")
            if (amphora) artifact("amphora-captura")
            hand("fertility-chant", "dust-pixie", "wild-bounty"); deck(*filler)
        }
        player2 { inPlay("troll"); inPlay("flaxia"); amber(theirs) }
    }

    @Test
    fun `favian leaves icons other than capture alone`() {
        val s = favian()
        s.play("wild-bounty")
        assertThat(s.p1.amber).isZero()
        val chant = favian()
        chant.play("fertility-chant")
        assertThat(chant.p1.amber).isEqualTo(4)
    }

    @Test
    fun `favian lets a capture icon capture or steal`() {
        val capture = favian()
        capture.enhance("dust-pixie", "amber", "capture", "draw")
        capture.chooses("capture")
        capture.picks("senator-shrix")
        capture.play("dust-pixie")
        assertThat(capture.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(capture.p1.amber).isEqualTo(3)
        assertThat(capture.p2.amber).isEqualTo(1)
        assertThat(capture.p1.hand).hasSize(3)

        val steal = favian()
        steal.enhance("dust-pixie", "amber", "capture", "draw")
        steal.chooses("steal")
        steal.play("dust-pixie")
        assertThat(steal.p1.amber).isEqualTo(4)
        assertThat(steal.p2.amber).isEqualTo(1)
    }

    @Test
    fun `favian chains with amphora captura`() {
        val s = favian(theirs = 6, amphora = true)
        s.enhance("dust-pixie", "amber", "capture", "draw")
        s.chooses("capture", "steal", "capture", "steal", "capture", "steal", "capture", "draw")
        s.picks("senator-shrix")
        s.play("dust-pixie")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.hand).hasSize(3)
    }

    // keyteki plays the later-set Stalwart here; any Sanctum creature without a Play ability stands in
    @Test
    fun `a steal favian offers can still be forbidden`() {
        fun odoac() = scenario {
            player1 { house(House.SANCTUM); inPlay("scrivener-favian"); hand("champion-anaphiel") }
            player2 { inPlay("odoac-the-patrician", capturedAmber = 1); amber(3) }
        }.also { it.enhance("champion-anaphiel", "capture") }
        val steal = odoac()
        steal.chooses("steal")
        steal.play("champion-anaphiel")
        assertThat(steal.p1.amber).isZero()
        assertThat(steal.p2.amber).isEqualTo(3)
        val capture = odoac()
        capture.chooses("capture")
        capture.picks("scrivener-favian")
        capture.play("champion-anaphiel")
        assertThat(capture.p1.creature("scrivener-favian").capturedAmber).isEqualTo(1)
        assertThat(capture.p2.amber).isEqualTo(2)
    }

    // amphora-captura

    private fun amphora(vararg extra: String) = scenario {
        player1 {
            house(House.UNTAMED); artifact("amphora-captura"); inPlay("senator-shrix")
            extra.forEach { artifact(it) }
            hand("fertility-chant", "dust-pixie", "wild-bounty", "ancient-bear"); deck(*filler)
        }
        player2 { inPlay("troll"); inPlay("flaxia"); amber(2) }
    }

    @Test
    fun `amphora captura offers capture for every icon`() {
        val none = amphora()
        var asked = 0
        none.game.cardChooser = { _, _ -> asked++; null }
        none.play("wild-bounty")
        assertThat(asked).isZero()

        val s = amphora()
        s.chooses("amber", "capture")
        s.picks("senator-shrix")
        s.play("dust-pixie")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `amphora captura replaces enhancements too`() {
        val s = amphora()
        s.enhance("ancient-bear", "amber", "amber", "capture", "draw")
        s.chooses("capture", "amber", "draw")
        s.picks("senator-shrix", "senator-shrix")
        s.play("ancient-bear")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `each of two amphora capturas is a source, and they do not cycle`() {
        val s = amphora("amphora-captura")
        s.chooses("capture", "amber")
        s.picks("senator-shrix")
        s.play("dust-pixie")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    // wail-of-the-damned

    @Test
    fun `wail of the damned only destroys a creature without bonus icons`() {
        val s = scenario {
            player1 {
                house(House.DIS); inPlay("ember-imp"); inPlay("shooler"); inPlay("gub"); inPlay("mab-the-mad")
                hand("wail-of-the-damned")
            }
            player2 { amber(1); inPlay("troll"); inPlay("lamindra") }
        }
        s.enhance("gub", "amber", "draw")
        s.enhance("troll", "amber", "amber")
        val offered = s.picks("shooler")
        s.play("wail-of-the-damned")
        assertThat(offered.single()).containsExactlyInAnyOrder("ember-imp", "shooler", "lamindra")
        assertThat(s.p1.discard).contains("shooler")
    }

    // wild-bounty

    private fun bounty(vararg hand: String) = scenario {
        player1 { house(House.UNTAMED); hand(*hand); deck(*filler) }
        player2 { inPlay("troll"); inPlay("flaxia"); amber(2) }
    }

    @Test
    fun `wild bounty doubles the icons of the next card only`() {
        val s = bounty("fertility-chant", "dust-pixie", "wild-bounty")
        s.play("wild-bounty")
        assertThat(s.p1.amber).isZero()
        s.play("fertility-chant")
        assertThat(s.p1.amber).isEqualTo(8)
        assertThat(s.p2.amber).isEqualTo(4)
        s.play("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(10)
    }

    @Test
    fun `wild bounty does nothing before it is played`() {
        val s = bounty("fertility-chant", "wild-bounty")
        s.play("fertility-chant")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `wild bounty doubles enhancements`() {
        val s = bounty("dust-pixie", "wild-bounty")
        s.enhance("dust-pixie", "amber", "draw", "damage")
        s.picks("troll", "troll")
        s.play("wild-bounty")
        s.play("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(6)
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `wild bounty does not double icons another effect resolves later`() {
        val s = bounty("wild-bounty", "niffle-grounds", "reclaimed-by-nature")
        s.play("wild-bounty")
        s.play("niffle-grounds")
        assertThat(s.p1.amber).isEqualTo(2)
        s.picks("niffle-grounds")
        s.play("reclaimed-by-nature")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `a second wild bounty is doubled by the first and doubles the card after it`() {
        val s = bounty("wild-bounty", "wild-bounty", "fertility-chant", "dust-pixie")
        s.play("wild-bounty")
        // the first copy is gone, so the enhancement lands on the second only
        val second = "wild-bounty#ar"
        s.p1.hand[s.p1.hand.indexOf("wild-bounty")] = second
        s.play("wild-bounty")
        assertThat(s.p1.amber).isEqualTo(2)
        s.play("fertility-chant")
        assertThat(s.p1.amber).isEqualTo(10)
        s.play("dust-pixie")
        assertThat(s.p1.amber).isEqualTo(12)
    }

    @Test
    fun `wild bounty played by wild wormhole doubles the card after the wormhole`() {
        val s = scenario {
            player1 {
                house(House.LOGOS); hand("wild-wormhole", "interdimensional-graft", "data-forge")
                deck("wild-bounty", *filler)
            }
            player2 { inPlay("troll"); inPlay("flaxia"); amber(2) }
        }
        s.play("wild-wormhole")
        assertThat(s.p1.discard).contains("wild-bounty")
        assertThat(s.p1.amber).isEqualTo(1)
        s.play("interdimensional-graft")
        assertThat(s.p1.amber).isEqualTo(3)
        s.play("data-forge")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    // master-of-the-grey

    private fun grey() = scenario {
        player1 {
            house(House.LOGOS); amber(4); artifact("fission-bloom"); inPlay("pismire")
            hand("phase-shift", "wild-bounty", "neuro-syphon", "krrrzzzaaap", "shadow-of-dis", "harland-mindlock")
            deck(*filler)
        }
        player2 { amber(2); inPlay("master-of-the-grey"); hand("virtuous-works"); deck(*filler) }
    }

    @Test
    fun `master of the grey blocks the opponent's icons, not its controller's`() {
        val s = grey()
        s.play("neuro-syphon")
        assertThat(s.p1.amber).isEqualTo(4)
        s.endTurn()
        s.play("virtuous-works", house = House.SANCTUM)
        assertThat(s.p2.amber).isEqualTo(5)
    }

    @Test
    fun `master of the grey blocks enhancements and their doubling`() {
        val s = grey()
        s.enhance("phase-shift", "amber", "draw", "capture", "damage")
        s.action("fission-bloom")
        val hand = s.p1.hand.size
        s.play("phase-shift")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.creature("pismire").damage).isZero()
        assertThat(s.p1.hand).hasSize(hand - 1)
    }

    @Test
    fun `master of the grey blocks wild bounty's doubling`() {
        val s = grey()
        s.play("phase-shift")
        s.play("wild-bounty")
        s.play("neuro-syphon")
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `master of the grey stops blocking once destroyed`() {
        val s = grey()
        s.enhance("phase-shift", "amber", "draw", "capture", "damage")
        s.play("krrrzzzaaap")
        s.action("fission-bloom")
        s.picks("pismire", "pismire", "pismire", "pismire")
        s.play("phase-shift")
        assertThat(s.p1.amber).isEqualTo(6)
        assertThat(s.p2.amber).isZero()
        assertThat(s.p1.creature("pismire").capturedAmber).isEqualTo(2)
        assertThat(s.p1.creature("pismire").damage).isEqualTo(2)
    }

    @Test
    fun `master of the grey blocks whoever faces its controller, and not once it has no text`() {
        fun harland() = grey().also { it.picks("master-of-the-grey") }
        val blocked = harland()
        blocked.play("harland-mindlock", house = House.LOGOS)
        blocked.endTurn()
        blocked.play("virtuous-works", house = House.SANCTUM)
        assertThat(blocked.p2.amber).isEqualTo(2)

        val taken = harland()
        taken.play("harland-mindlock", house = House.LOGOS)
        taken.play("phase-shift")
        taken.play("wild-bounty")
        taken.play("neuro-syphon")
        assertThat(taken.p1.amber).isEqualTo(6)

        val blanked = grey()
        blanked.play("phase-shift")
        blanked.play("shadow-of-dis")
        blanked.action("fission-bloom")
        blanked.play("neuro-syphon")
        assertThat(blanked.p1.amber).isEqualTo(6)
    }

    // the order of a play

    @Test
    fun `a creature its own damage icon destroys has no play ability`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("dust-pixie", "mother"); deck(*filler) }
        }
        s.enhance("dust-pixie", "damage")
        s.picks("dust-pixie")
        s.play("dust-pixie")
        assertThat(s.p1.board()).isEmpty()
        assertThat(s.p1.discard).containsExactly("dust-pixie#d")
    }

    @Test
    fun `an enhanced copy keeps its icons through play, death and the discard pile`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("dust-pixie"); deck(*filler) }
            player2 { inPlay("troll") }
        }
        s.enhance("dust-pixie", "draw")
        s.play("dust-pixie")
        assertThat(s.p1.creature("dust-pixie").key).isEqualTo("dust-pixie#r")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.fight("troll", "dust-pixie")
        assertThat(s.p2.discard).isEmpty()
        assertThat(s.p1.discard).containsExactly("dust-pixie#r")
    }
}
