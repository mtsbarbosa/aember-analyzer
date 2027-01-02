package com.aember.analyzer.ai.choices

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.choices.BoardChoices
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class BoardChoicesTest {

    private fun choices(overrides: String = ""): BoardChoices {
        val context = context(overrides)
        return BoardChoices(context, ShuffleValuation(context), CardPlayValuation(context, AriseValuation(context)))
    }

    private val choices = choices()

    private fun at(house: House? = null, me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(house, me, opponent)

    private fun Scenario.damage(amount: Int, optional: Boolean = false) =
        choices.damageTarget(p1, p1.creatures + p2.creatures, amount, optional)?.cardId

    @Test
    fun `damage kills the best enemy it can`() {
        val s = at { inPlay("dust-imp"); inPlay("bumpsy"); inPlay("troll") }

        assertThat(s.damage(5)).isEqualTo("bumpsy")
    }

    @Test
    fun `damage that kills nothing wounds the most worth per hit still needed`() {
        val s = at { inPlay("troll"); inPlay("snufflegator") }

        assertThat(s.damage(3)).isEqualTo("snufflegator")
    }

    @Test
    fun `a warded enemy is passed over for an open one`() {
        val s = at { inPlay("troll"); inPlay("dust-imp") }
        s.p2.creatures.first().ward = true

        assertThat(s.damage(8)).isEqualTo("dust-imp")
    }

    @Test
    fun `an enemy already dealt lethal damage is left alone`() {
        val s = at { inPlay("troll", damage = 8); inPlay("dust-imp") }

        assertThat(s.damage(8)).isEqualTo("dust-imp")
    }

    @Test
    fun `with no enemy our own creature that survives takes it`() {
        val s = at(me = { inPlay("dust-imp"); inPlay("troll") })

        assertThat(s.damage(3)).isEqualTo("troll")
        assertThat(s.damage(3, optional = true)).isNull()
    }

    @Test
    fun `the enemy target is the creature or artifact worth most`() {
        val weak = at { inPlay("dust-imp"); artifact("hallowed-shield") }
        val strong = at { inPlay("troll"); artifact("hallowed-shield") }

        fun Scenario.destroy() = choices.enemyTarget(p2.creatures + p2.artifacts, "destroy")?.cardId
        assertThat(weak.destroy()).isEqualTo("hallowed-shield")
        assertThat(strong.destroy()).isEqualTo("troll")
    }

    @Test
    fun `destroy and abduct targets have their own switches`() {
        val s = at { inPlay("troll") }
        val off = choices("abductByWorth=false")

        assertThat(off.enemyTarget(s.p2.creatures, "abduct")).isNull()
        assertThat(off.enemyTarget(s.p2.creatures, "destroy")).isNotNull()
    }

    @Test
    fun `shuffling takes our cheapest and their best`() {
        val s = at(me = { inPlay("troll"); inPlay("dust-imp") }) { inPlay("dust-imp"); inPlay("troll") }

        val (own, enemy) = choices.shuffleTargets(s.p1.creatures, s.p2.creatures, 1, 1)!!

        assertThat(own.map { it.cardId }).containsExactly("dust-imp")
        assertThat(enemy.map { it.cardId }).containsExactly("troll")
    }

    @Test
    fun `the creature returned is the one with a Play ability to repeat`() {
        val s = at(House.DIS, me = { inPlay("troll"); inPlay("charette") })

        assertThat(choices.creatureToReturn(s.p1, s.p1.creatures)?.cardId).isEqualTo("charette")
    }

    @Test
    fun `a bounce takes back a replay, or heals the damaged creature`() {
        val replay = at(House.DIS, me = { inPlay("troll", exhausted = true); inPlay("charette", exhausted = true) })
        val heal = at(House.DIS, me = { inPlay("troll"); inPlay("troll", damage = 5) })

        assertThat(choices.bounce(replay.game, replay.p1, replay.p1.creatures)?.cardId).isEqualTo("charette")
        assertThat(choices.bounce(heal.game, heal.p1, heal.p1.creatures)?.damage).isEqualTo(5)
        assertThat(choices.bounce(heal.game, heal.p1, emptyList())).isNull()
    }

    @Test
    fun `a flank is only chosen for a creature joining others`() {
        val alone = at()
        val joined = at(me = { inPlay("troll") })

        assertThat(choices.flank(alone.p1, "dust-imp")).isNull()
        assertThat(choices.flank(joined.p1, "punch")).isNull()
        assertThat(choices.flank(joined.p1, "dust-imp")).isIn(0, 1)
    }

    @Test
    fun `the creature played from the discard pile is the one that does most now`() {
        val s = at(House.DIS, me = { discard("dust-imp", "charette") })

        assertThat(choices.playFromDiscard(s.game, s.p1, s.p1.discard)).isEqualTo("charette")
    }

    @Test
    fun `a creature is archived only when that beats losing it`() {
        val healthy = at(House.BROBNAR, me = { inPlay("troll", exhausted = true) })
        val hurt = at(House.BROBNAR, me = { inPlay("troll", exhausted = true, damage = 7) })

        assertThat(choices.archiveFromPlay(healthy.game, healthy.p1, healthy.p1.creatures)).isNull()
        assertThat(choices.archiveFromPlay(hurt.game, hurt.p1, hurt.p1.creatures)?.cardId).isEqualTo("troll")
    }

    @Test
    fun `switched off, each choice is left to the card's default`() {
        val off = choices(
            "damageTargetSmart=false,destroyTargetSmart=false,shuffleSmart=false,giantReturnSmart=false," +
                "bounceReplaySmart=false,effectPlacement=false,exhumeSmart=false"
        )
        val s = at(House.DIS, me = { inPlay("charette"); discard("dust-imp") }) { inPlay("troll") }

        assertThat(off.damageTarget(s.p1, s.p2.creatures, 3, false)).isNull()
        assertThat(off.enemyTarget(s.p2.creatures, "destroy")).isNull()
        assertThat(off.shuffleTargets(s.p1.creatures, s.p2.creatures, 1, 1)).isNull()
        assertThat(off.creatureToReturn(s.p1, s.p1.creatures)).isNull()
        assertThat(off.bounce(s.game, s.p1, s.p1.creatures)).isNull()
        assertThat(off.flank(s.p1, "dust-imp")).isNull()
        assertThat(off.playFromDiscard(s.game, s.p1, s.p1.discard)).isNull()
    }
}
