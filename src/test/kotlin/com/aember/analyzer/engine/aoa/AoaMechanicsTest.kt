package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Behaviour of the engine mechanics added for Age of Ascension, with expectations from the card texts. */
class AoaMechanicsTest {

    private val library = CoreCardLibrary.create()

    private fun Scenario.actions() = ActionGenerator(library).generate(game)

    private fun Scenario.creature(cardId: String) = game.players.flatMap { it.creatures }.single { it.cardId == cardId }

    private fun Scenario.uses(cardId: String): List<Any> {
        val id = creature(cardId).instanceId
        return actions().filterIsInstance<UseCreatureAction>().filter { it.instanceId == id }.map { it.useType }
    }

    @Test
    fun `key imps forbid the key they name`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("bronze-key-imp") }
            player2 { house(House.DIS); amber(6) }
        }
        s.endTurn()
        assertThat(s.p2.keys).isZero()
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `heart of the forest stops the player who is ahead on keys`() {
        val s = scenario {
            player1 { house(House.UNTAMED); artifact("heart-of-the-forest") }
            player2 { house(House.DIS); amber(6); keys(1) }
        }
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
    }

    @Test
    fun `grump buggy raises each side's key cost by the other side's big creatures`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("grump-buggy"); inPlay("groggins") }
            player2 { house(House.DIS); inPlay("skullion") }
        }
        assertThat(ForgeRules.keyCost(library, s.game, s.p2)).isEqualTo(7)
        assertThat(ForgeRules.keyCost(library, s.game, s.p1)).isEqualTo(7)
    }

    @Test
    fun `gub grows and taunts only off the flank`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("yurk"); inPlay("gub"); inPlay("old-yurk") }
            player2 { house(House.DIS) }
        }
        s.chooseHouse(House.DIS)
        val gub = s.creature("gub")
        assertThat(gub.power).isEqualTo(6)
        assertThat(gub.keywords).containsKey("taunt")
    }

    @Test
    fun `panpaca grants power only to its right`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dharna"); inPlay("panpaca-anga"); inPlay("bumblebird") }
            player2 { house(House.DIS) }
        }
        s.chooseHouse(House.UNTAMED)
        assertThat(s.creature("dharna").power).isEqualTo(2)
        assertThat(s.creature("bumblebird").power).isEqualTo(3)
    }

    @Test
    fun `barrister joya stops enemy reaping`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("yurk") }
            player2 { house(House.SANCTUM); inPlay("barrister-joya") }
        }
        s.chooseHouse(House.DIS)
        assertThat(s.uses("yurk")).doesNotContain(ReapUse)
    }

    @Test
    fun `little rapscal forces a creature that can fight to fight`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("yurk") }
            player2 { house(House.BROBNAR); inPlay("little-rapscal") }
        }
        s.chooseHouse(House.DIS)
        assertThat(s.uses("yurk")).isNotEmpty().allMatch { it is FightUse }
    }

    @Test
    fun `xanthyx harvester cannot be used next to a non Mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("xanthyx-harvester"); inPlay("yurk") }
            player2 { house(House.DIS) }
        }
        s.chooseHouse(House.MARS)
        assertThat(s.uses("xanthyx-harvester")).isEmpty()
    }

    @Test
    fun `deploy offers every position in the battleline`() {
        val s = scenario {
            player1 { house(House.SANCTUM); inPlay("opal-knight"); inPlay("bordan-the-redeemed"); hand("lion-bautrem") }
            player2 { house(House.DIS) }
        }
        s.chooseHouse(House.SANCTUM)
        assertThat(s.actions().filterIsInstance<PlayCardAction>().map { it.placementIndex }).containsExactly(0, 1, 2)
    }

    @Test
    fun `ambassador allows one card of another house`() {
        val s = scenario {
            player1 { house(House.SANCTUM, House.DIS); inPlay("dis-ambassador"); hand("yurk", "old-yurk") }
            player2 { house(House.DIS) }
        }
        s.reap("dis-ambassador")
        assertThat(s.actions().filterIsInstance<PlayCardAction>().map { it.cardId }).contains("yurk")
        s.play("yurk", house = House.SANCTUM)
        assertThat(s.actions().filterIsInstance<PlayCardAction>()).isEmpty()
    }

    @Test
    fun `po's pixies pay steals from the common supply`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("swindle") }
            player2 { house(House.UNTAMED); inPlay("po-s-pixies"); amber(2) }
        }
        s.play("swindle")
        // Still only as much as the pool holds (keyteki `StealAction`), which keeps it.
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `shadow of dis blanks enemy text until the caster's next turn`() {
        val s = scenario {
            player1 { house(House.DIS); hand("shadow-of-dis") }
            player2 { house(House.BROBNAR); inPlay("little-rapscal") }
        }
        s.play("shadow-of-dis")
        assertThat(s.creature("little-rapscal").keywords).isEmpty()
        s.endTurn()
        assertThat(s.creature("little-rapscal").blanked).isTrue()
        s.endTurn()
        assertThat(s.creature("little-rapscal").blanked).isFalse()
        assertThat(s.creature("little-rapscal").keywords).containsKey("elusive")
    }

    @Test
    fun `scowly caper joins the opponent and dies into its owner's discard`() {
        val s = scenario {
            player1 { house(House.SHADOWS, House.DIS); hand("scowly-caper") }
            player2 { house(House.DIS); inPlay("yurk") }
        }
        s.play("scowly-caper")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures.map { it.cardId }).contains("scowly-caper")
        s.creature("scowly-caper").damage = 99
        s.endTurn()
        // Player 1's empty deck is refilled from the discard pile, so the card may already be drawn again.
        assertThat(s.p1.discard + s.p1.hand).contains("scowly-caper")
        assertThat(s.p2.discard + s.p2.hand + s.p2.library).doesNotContain("scowly-caper")
    }

    @Test
    fun `archimedes sends a destroyed neighbor to the archives`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("pound") }
            player2 { house(House.LOGOS); inPlay("archimedes", power = 5); inPlay("eyegor", damage = 1) }
        }
        s.play("pound")
        assertThat(s.p2.archives).contains("eyegor")
        assertThat(s.p2.discard).doesNotContain("eyegor")
    }

    @Test
    fun `backup copy puts its creature on top of the deck`() {
        val s = scenario {
            player1 { house(House.LOGOS, House.BROBNAR); inPlay("eyegor"); hand("backup-copy", "pound") }
            player2 { house(House.DIS) }
        }
        s.play("backup-copy", target = s.creature("eyegor").instanceId)
        s.creature("eyegor").damage = 99
        s.endTurn()
        // It went to the top of the deck, so it is the first card drawn at the end of the turn.
        assertThat(s.p1.hand.first()).isIn("eyegor", "pound")
        assertThat(s.p1.hand).contains("eyegor")
        assertThat(s.p1.discard).doesNotContain("eyegor")
    }

    @Test
    fun `maruck captures what its armor prevents`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("pound") }
            player2 { house(House.SANCTUM); inPlay("maruck-the-marked"); amber(3) }
        }
        s.play("pound")
        assertThat(s.creature("maruck-the-marked").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `lollop deals no damage when attacked`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("skullion") }
            player2 { house(House.BROBNAR); inPlay("lollop-the-titanic") }
        }
        s.fight("skullion", "lollop-the-titanic")
        assertThat(s.creature("skullion").damage).isZero()
        assertThat(s.creature("lollop-the-titanic").damage).isEqualTo(7)
    }

    @Test
    fun `containment field destroys an enemy creature after it is used`() {
        val s = scenario {
            player1 { house(House.MARS); hand("containment-field") }
            player2 { house(House.DIS); inPlay("yurk") }
        }
        s.play("containment-field", target = s.creature("yurk").instanceId)
        s.endTurn()
        s.reap("yurk")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `earthbind stops use until a card is discarded`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("earthbind") }
            player2 { house(House.DIS); inPlay("yurk"); hand("old-yurk") }
        }
        s.play("earthbind", target = s.creature("yurk").instanceId)
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.uses("yurk")).isEmpty()
        s.discard("old-yurk")
        assertThat(s.uses("yurk")).contains(ReapUse)
    }

    @Test
    fun `into the fray readies the creature after it fights`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("groke"); hand("into-the-fray") }
            player2 { house(House.DIS); inPlay("yurk") }
        }
        s.play("into-the-fray")
        s.fight("groke", "yurk")
        assertThat(s.creature("groke").exhausted).isFalse()
    }

    @Test
    fun `jargogle plays its card when destroyed on its controller's turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "troll") }
            player2 { house(House.DIS); inPlay("skullion") }
        }
        s.play("jargogle")
        s.creature("jargogle").exhausted = false
        s.fight("jargogle", "skullion")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
        assertThat(s.p1.discard).contains("jargogle").doesNotContain("troll")
    }

    @Test
    fun `jargogle archives its card when destroyed on the opponent's turn`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("jargogle", "troll") }
            player2 { house(House.BROBNAR); hand("pound") }
        }
        s.play("jargogle")
        s.endTurn()
        s.play("pound")
        assertThat(s.p1.archives).contains("troll")
    }

    @Test
    fun `nightforge forges at plus four`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("nightforge"); amber(5) }
            player2 { house(House.DIS) }
        }
        s.p1.amber = 9
        s.play("nightforge")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isZero()
    }

    @Test
    fun `sucker punch archives itself when it kills`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("sucker-punch") }
            player2 { house(House.DIS); inPlay("yurk", power = 2) }
        }
        s.play("sucker-punch")
        assertThat(s.p1.archives).contains("sucker-punch")
        assertThat(s.p1.discard).doesNotContain("sucker-punch")
    }

    @Test
    fun `hideaway hole gives elusive until the next own turn`() {
        val s = scenario {
            player1 { house(House.SHADOWS); artifact("hideaway-hole"); inPlay("gamgee"); inPlay("yantzee-gang") }
            player2 { house(House.DIS) }
        }
        s.useAbility("hideaway-hole", "Omni")
        assertThat(s.creature("yantzee-gang").keywords).containsKey("elusive")
        s.endTurn()
        assertThat(s.creature("yantzee-gang").keywords).containsKey("elusive")
        s.endTurn()
        assertThat(s.creature("yantzee-gang").keywords).doesNotContainKey("elusive")
    }
}
