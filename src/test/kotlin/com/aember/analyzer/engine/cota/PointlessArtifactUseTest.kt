package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** An artifact ability that could only hurt us or do nothing is left alone. */
class PointlessArtifactUseTest {
    private val library = CoreCardLibrary.create()

    private fun choice(
        house: House, artifact: String, own: Boolean, enemy: Boolean, exhausted: Boolean = false,
        settings: AISettings = AISettings.DEFAULT
    ): Action {
        val s = scenario {
            player1 {
                house(house)
                artifact(artifact)
                if (own) inPlay("bumpsy", exhausted = exhausted)
            }
            player2 {
                house(House.DIS)
                if (enemy) inPlay("snufflegator")
            }
        }
        s.chooseHouse(house)
        val uses = ActionGenerator(library).generate(s.game).filterNot { it is com.aember.analyzer.domain.engine.action.UseCreatureAction }
        return TacticalAI(library, settings).choose(s.game, uses)
    }

    @Test
    fun `Cannon is not fired when only our own creatures can be hit`() {
        assertThat(choice(House.BROBNAR, "cannon", own = true, enemy = false)).isNotInstanceOf(UseArtifactAction::class.java)
        assertThat(choice(House.BROBNAR, "cannon", own = true, enemy = true)).isInstanceOf(UseArtifactAction::class.java)
        val off = AISettings.DEFAULT.withOverrides("ownRemovalGuard=false")
        assertThat(choice(House.BROBNAR, "cannon", own = true, enemy = false, settings = off))
            .isInstanceOf(UseArtifactAction::class.java)
    }

    @Test
    fun `Dominator Bauble is not used without a ready creature`() {
        assertThat(choice(House.DIS, "dominator-bauble", own = true, enemy = true, exhausted = true))
            .isNotInstanceOf(UseArtifactAction::class.java)
        assertThat(choice(House.DIS, "dominator-bauble", own = true, enemy = true))
            .isInstanceOf(UseArtifactAction::class.java)
    }
}
