package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.engine.action.FightRules
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** A fight preview must agree with the fight itself: both sides of each case are checked against the engine. */
class FightPreviewTest {
    private val library = CoreCardLibrary.create()

    private fun check(
        attacker: String, defender: String, kills: Boolean, dies: Boolean,
        neighbor: String? = null, armor: Int? = null, ward: Boolean = false, immune: Boolean = false
    ) {
        val s: Scenario = scenario {
            player1 { house(House.UNTAMED); inPlay(attacker) }
            player2 {
                house(House.DIS)
                inPlay(defender, armor = armor)
                neighbor?.let { inPlay(it) }
            }
        }
        val a = s.p1.creatures.single()
        val d = s.p2.creatures.first { it.cardId == defender }
        d.ward = ward
        d.immuneToDamageThisTurn = immune
        s.chooseHouse(a.house)
        val preview = FightRules(library).preview(s.game, a, d)
        val hit = preview.receiver.instanceId
        assertThat(preview.kills to preview.dies).describedAs("preview").isEqualTo(kills to dies)
        s.fight(attacker, defender)
        val engineKills = s.p2.creatures.none { it.instanceId == hit }
        assertThat(engineKills to s.p1.creatures.isEmpty()).describedAs("engine").isEqualTo(kills to dies)
    }

    @Test fun `plain trade`() = check("troll", "bumpsy", kills = true, dies = false)

    @Test fun `assault still hits an elusive creature`() = check("ancient-bear", "urchin", kills = true, dies = false)

    @Test fun `hazardous kills the attacker before it strikes`() =
        check("mighty-tiger", "briar-grubbling", kills = false, dies = true)

    @Test fun `a ward stops the damage`() = check("troll", "bumpsy", ward = true, kills = false, dies = false)

    @Test fun `an immune creature takes none`() = check("troll", "bumpsy", immune = true, kills = false, dies = false)

    @Test fun `armor blunts poison`() = check("macis-asp", "troll", armor = 5, kills = false, dies = false)

    @Test fun `redirected poison kills the redirector`() =
        check("macis-asp", "troll", neighbor = "shadow-self", kills = true, dies = false)
}
