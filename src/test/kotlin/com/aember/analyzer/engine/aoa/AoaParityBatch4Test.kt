package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of `test/server/cards/02-AoA`, parity batch 4 (cards outside the `aoa` pool).
 * Where keyteki prompts for a choice, the case is ported only if our choice can make the same one.
 */
class AoaParityBatch4Test {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private fun Scenario.actions() = ActionGenerator(CoreCardLibrary.create()).generate(game)
    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())
    private fun Scenario.upgrade(upgrade: String, host: String) =
        play(upgrade, target = (p1.creatures + p2.creatures).single { it.cardId == host }.instanceId)

    private fun Scenario.canPlay(cardId: String) = actions().filterIsInstance<PlayCardAction>().any { it.cardId == cardId }
    private fun Scenario.canUse(id: String): Boolean {
        val instance = game.activePlayer().creature(id).instanceId
        return actions().filterIsInstance<UseCreatureAction>().any { it.instanceId == instance }
    }
    private fun Scenario.canUseArtifact(id: String) = actions().filterIsInstance<UseArtifactAction>().any { action ->
        game.activePlayer().artifacts.any { it.instanceId == action.instanceId && it.cardId == id }
    }

    /** Passes the other player's turn and returns to the current one in [house]. */
    private fun Scenario.fullRound(other: House, house: House) {
        endTurn()
        chooseHouse(other)
        endTurn()
        chooseHouse(house)
    }

    // song-of-spring
    private fun spring() = scenario {
        player1 {
            house(House.UNTAMED); hand("song-of-spring", "hunting-witch"); inPlay("mighty-tiger")
            discard("dust-pixie", "troll", "dew-faerie"); archives("snufflegator"); deck("niffle-ape")
        }
        player2 { inPlay("dust-pixie") }
    }

    @Test
    fun `song of spring offers friendly untamed creatures from hand battleline and discard`() {
        val s = spring()
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options ->
            offered = options
            options.indices.filter { options[it] != "dew-faerie" }
        }
        s.p1.discard.remove("dew-faerie")
        s.p1.purged.add("dew-faerie")
        s.play("song-of-spring")
        assertThat(offered).containsExactlyInAnyOrder("hunting-witch", "mighty-tiger", "dust-pixie")
        assertThat(s.p1.library).contains("hunting-witch", "mighty-tiger", "dust-pixie")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p2.board()).containsExactly("dust-pixie")
    }

    @Test
    fun `song of spring may choose no creatures`() {
        val s = spring()
        s.game.cardChooser = { _, _ -> emptyList() }
        s.play("song-of-spring")
        assertThat(s.p1.hand).contains("hunting-witch")
        assertThat(s.p1.board()).containsExactly("mighty-tiger")
        assertThat(s.p1.discard).contains("dust-pixie")
    }

    // quantum-fingertrap
    @Test
    fun `quantum fingertrap needs two creatures in one battleline`() {
        listOf(listOf<String>() to listOf("lamindra"), listOf("archimedes") to listOf("lamindra")).forEach { (mine, theirs) ->
            val s = scenario { player1 { house(House.LOGOS); artifact("quantum-fingertrap"); mine.forEach { inPlay(it) } }; player2 { theirs.forEach { inPlay(it) } } }
            s.action("quantum-fingertrap")
            assertThat(s.p1.board()).isEqualTo(mine)
            assertThat(s.p2.board()).isEqualTo(theirs)
        }
    }

    @Test
    fun `quantum fingertrap swaps any two creatures of either battleline`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("quantum-fingertrap"); inPlay("brobnar-ambassador"); inPlay("bulwark"); inPlay("challe-the-safeguard"); inPlay("cowfyne") }
            player2 { inPlay("urchin"); inPlay("lamindra"); inPlay("redlock") }
        }
        s.game.cardChooser = { _, options -> listOf(options.indexOf("brobnar-ambassador"), options.indexOf("cowfyne")) }
        s.action("quantum-fingertrap")
        assertThat(s.p1.board()).containsExactly("cowfyne", "bulwark", "challe-the-safeguard", "brobnar-ambassador")
        s.p1.artifacts.single().exhausted = false
        s.game.cardChooser = { _, options -> listOf(options.indexOf("lamindra"), options.indexOf("urchin")) }
        s.action("quantum-fingertrap")
        assertThat(s.p2.board()).containsExactly("lamindra", "urchin", "redlock")
    }

    @Test
    fun `quantum fingertrap does nothing with a creature that is alone in its battleline`() {
        listOf("archimedes" to listOf("urchin", "lamindra"), "urchin" to listOf("archimedes", "dextre")).forEach { (lone, others) ->
            val mineIsLone = lone == "archimedes"
            val s = scenario {
                player1 { house(House.LOGOS); artifact("quantum-fingertrap"); (if (mineIsLone) listOf(lone) else others).forEach { inPlay(it) } }
                player2 { (if (mineIsLone) others else listOf(lone)).forEach { inPlay(it) } }
            }
            val before = s.p1.board() to s.p2.board()
            s.game.cardChooser = { _, options -> listOf(options.indexOf(lone)) }
            s.action("quantum-fingertrap")
            assertThat(s.p1.board() to s.p2.board()).isEqualTo(before)
        }
    }

    // shard-of-greed
    @Test
    fun `shard of greed gains amber for each friendly shard`() {
        val s = scenario { player1 { house(House.SHADOWS); artifact("shard-of-greed"); artifact("seeker-needle"); artifact("shard-of-hope") } }
        s.action("shard-of-greed")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // shard-of-hate
    @Test
    fun `shard of hate stuns enemy creatures only`() {
        val s = scenario {
            player1 { house(House.MARS); inPlay("mindwarper"); inPlay("mindworm"); artifact("shard-of-hate"); artifact("shard-of-greed") }
            player2 { inPlay("dextre"); inPlay("mother"); inPlay("archimedes"); artifact("shard-of-knowledge") }
        }
        s.action("shard-of-hate")
        assertThat(s.p2.creatures.count { it.stun }).isEqualTo(2)
        assertThat(s.p1.creatures).noneMatch { it.stun }
    }

    // shard-of-hope
    @Test
    fun `shard of hope captures for each friendly shard up to the opponent's amber`() {
        listOf(5 to 3, 1 to 1, 0 to 0).forEach { (theirs, captured) ->
            val s = scenario {
                player1 { house(House.SANCTUM); amber(4); inPlay("the-vaultkeeper"); inPlay("lord-golgotha"); artifact("shard-of-hope"); artifact("shard-of-greed"); artifact("shard-of-hope") }
                player2 { amber(theirs); inPlay("mother"); artifact("shard-of-knowledge") }
            }
            s.useAbility("shard-of-hope", CoreCardLibrary.create().scriptFor("shard-of-hope").actionAbilities().single())
            assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(captured)
            assertThat(s.p2.amber).isEqualTo(theirs - captured)
            assertThat(s.p1.amber).isEqualTo(4)
        }
    }

    // shard-of-knowledge
    @Test
    fun `shard of knowledge draws for each friendly shard`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("dextre", "urchin"); deck("troll", "gub", "shooler", "bumpsy"); artifact("shard-of-knowledge"); artifact("shard-of-greed"); artifact("seeker-needle"); artifact("shard-of-hope") }
            player2 { artifact("shard-of-greed") }
        }
        s.action("shard-of-knowledge")
        assertThat(s.p1.hand).hasSize(5)
    }

    // shard-of-life
    @Test
    fun `shard of life shuffles a discarded card per friendly shard`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("dharna"); artifact("shard-of-life"); artifact("shard-of-greed"); artifact("shard-of-hope"); discard("duskwitch", "fanghouse", "fogbank", "key-charge") }
            player2 { discard("dextre") }
        }
        s.action("shard-of-life")
        assertThat(s.p1.library).hasSize(3)
        assertThat(s.p1.discard).hasSize(1)
        assertThat(s.p2.discard).containsExactly("dextre")
    }

    // brobnar-ambassador
    private fun embassy() = scenario {
        player1 {
            house(House.SANCTUM); hand("brammo", "smith", "screechbomb", "virtuous-works", "barrister-joya", "cybergiant-rig")
            inPlay("brobnar-ambassador"); inPlay("bulwark"); inPlay("cowfyne"); artifact("the-warchest")
        }
        player2 { amber(2); inPlay("lamindra"); inPlay("urchin"); inPlay("redlock") }
    }

    @Test
    fun `brobnar ambassador allows one brobnar card to be played or used`() {
        val before = embassy()
        assertThat(before.canPlay("brammo")).isFalse()
        assertThat(before.canUse("cowfyne")).isFalse()

        listOf<Scenario.() -> Unit>(
            { reap("brobnar-ambassador") },
            { fight("brobnar-ambassador", "lamindra") }
        ).forEach { trigger ->
            val s = embassy()
            s.trigger()
            listOf("brammo", "smith", "screechbomb", "cybergiant-rig").forEach { assertThat(s.canPlay(it)).describedAs(it).isTrue() }
            assertThat(s.canUse("cowfyne")).isTrue()
            assertThat(s.canUseArtifact("the-warchest")).isTrue()
        }
    }

    @Test
    fun `brobnar ambassador's allowance is used up by one play or one use`() {
        listOf<Scenario.() -> Unit>({ play("smith") }, { fight("cowfyne", "lamindra") }).forEach { spend ->
            val s = embassy()
            s.reap("brobnar-ambassador")
            s.spend()
            assertThat(s.canPlay("brammo")).isFalse()
            assertThat(s.canUseArtifact("the-warchest")).isFalse()
        }
    }

    // dis-, mars- and untamed-ambassador: the same cases per house (creature, artifact, action and upgrade to play;
    // artifact and creature to use)
    private data class Embassy(
        val house: House, val ambassador: String, val creature: String, val artifact: String,
        val plays: List<String>, val spend: String
    )

    @Test
    fun `dis mars and untamed ambassadors allow one card of their house`() {
        listOf(
            Embassy(House.DIS, "dis-ambassador", "shooler", "lash-of-broken-dreams",
                listOf("charette", "binding-irons", "orb-of-invidius", "collar-of-subordination"), "charette"),
            Embassy(House.MARS, "mars-ambassador", "glyxl-proliferator", "invasion-portal",
                listOf("collector-worm", "shatter-storm", "mothergun", "brain-stem-antenna"), "collector-worm"),
            Embassy(House.UNTAMED, "untamed-ambassador", "grovekeeper", "niffle-grounds",
                listOf("knoxx", "full-moon", "nepenthe-seed"), "knoxx")
        ).forEach { embassy ->
            fun setUp() = scenario {
                player1 {
                    house(House.SANCTUM); hand(*embassy.plays.toTypedArray())
                    inPlay(embassy.ambassador); inPlay("bulwark"); inPlay(embassy.creature); artifact(embassy.artifact)
                }
                player2 { amber(2); inPlay("lamindra"); inPlay("urchin"); inPlay("redlock") }
            }
            assertThat(setUp().canUse(embassy.creature)).isFalse()
            listOf<Scenario.() -> Unit>(
                { reap(embassy.ambassador) },
                { fight(embassy.ambassador, "lamindra") }
            ).forEach { trigger ->
                val s = setUp()
                s.trigger()
                embassy.plays.forEach { assertThat(s.canPlay(it)).describedAs(it).isTrue() }
                assertThat(s.canUse(embassy.creature)).describedAs(embassy.creature).isTrue()
                assertThat(s.canUseArtifact(embassy.artifact)).describedAs(embassy.artifact).isTrue()
            }
            listOf<Scenario.() -> Unit>({ play(embassy.spend) }, { fight(embassy.creature, "redlock") }).forEach { spend ->
                val s = setUp()
                s.reap(embassy.ambassador)
                s.spend()
                assertThat(s.canPlay(embassy.plays.last())).describedAs(embassy.ambassador).isFalse()
                assertThat(s.canUseArtifact(embassy.artifact)).describedAs(embassy.ambassador).isFalse()
            }
        }
    }

    // The shards' "Remote Accessed" cases: used from the other side, a shard counts the user's shards.
    private fun remoteAccessed(shard: String, user: PlayerSpec.() -> Unit, owner: PlayerSpec.() -> Unit = {}) = scenario {
        player1 { house(House.BROBNAR); artifact(shard); owner() }
        player2 { hand("remote-access"); user() }
    }.also {
        it.endTurn()
        it.chooseHouse(House.LOGOS)
        it.play("remote-access")
    }

    @Test
    fun `remote accessed shards count the user's shards`() {
        val alone = remoteAccessed("shard-of-greed", { })
        assertThat(alone.p2.amber).isEqualTo(2)
        val two = remoteAccessed("shard-of-greed", { artifact("shard-of-knowledge") })
        assertThat(two.p2.amber).isEqualTo(3)

        val hate = remoteAccessed("shard-of-hate", { inPlay("dextre") ; artifact("shard-of-knowledge") }, { inPlay("mindwarper"); inPlay("mindworm") })
        assertThat(hate.p1.creatures).allMatch { it.stun }
        assertThat(hate.p2.creatures).noneMatch { it.stun }

        val hope = remoteAccessed("shard-of-hope", { amber(6); inPlay("mother"); artifact("shard-of-knowledge") }, { amber(4) })
        assertThat(hope.p2.creature("mother").capturedAmber).isEqualTo(2)
        assertThat(hope.p1.amber).isEqualTo(2)

        val knowledge = remoteAccessed("shard-of-knowledge", { deck("troll", "gub"); artifact("shard-of-greed") })
        assertThat(knowledge.p2.hand).hasSize(2)

        val life = remoteAccessed("shard-of-life", { discard("dextre", "mother", "archimedes"); artifact("shard-of-knowledge") })
        assertThat(life.p2.library).hasSize(2)
    }

    // 1-2-punch
    @Test
    fun `1-2 punch stuns an unstunned creature and destroys a stunned one`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("1-2-punch") }; player2 { inPlay("sequis") } }
        s.play("1-2-punch")
        assertThat(s.p2.creature("sequis").stun).isTrue()
        val stunned = scenario { player1 { house(House.BROBNAR); hand("1-2-punch") }; player2 { inPlay("sequis", stunned = true) } }
        stunned.play("1-2-punch")
        assertThat(stunned.p2.discard).contains("sequis")
    }

    // [redacted]
    private fun redacted() = scenario {
        player1 { amber(5); house(House.LOGOS); inPlay("dextre"); hand("redacted") }
        player2 { amber(1); inPlay("troll") }
    }

    @Test
    fun `redacted gets amber only when logos is chosen`() {
        val s = redacted()
        s.play("redacted")
        assertThat(s.p1.artifacts.single().capturedAmber).isZero()
        s.fullRound(House.BROBNAR, House.UNTAMED)
        assertThat(s.p1.artifacts.single().capturedAmber).isZero()
        s.fullRound(House.BROBNAR, House.LOGOS)
        assertThat(s.p1.artifacts.single().capturedAmber).isEqualTo(1)
    }

    @Test
    fun `redacted forges a key at no cost with its fourth amber`() {
        val s = redacted()
        s.play("redacted")
        s.p1.artifacts.single().capturedAmber = 2
        s.fullRound(House.BROBNAR, House.LOGOS)
        assertThat(s.p1.artifacts.single().capturedAmber).isEqualTo(3)
        s.p1.amber = 5
        s.fullRound(House.BROBNAR, House.LOGOS)
        assertThat(s.p1.discard).contains("redacted")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    // anahita-the-trader
    @Test
    fun `anahita gives away an artifact for up to 2 amber`() {
        listOf(2 to 3, 1 to 2, 0 to 1).forEach { (theirs, mine) ->
            val s = scenario {
                player1 { house(House.SANCTUM); inPlay("anahita-the-trader"); artifact("potion-of-invulnerability") }
                player2 { amber(theirs) }
            }
            s.reap("anahita-the-trader")
            assertThat(s.p2.artifacts.map { it.cardId }).containsExactly("potion-of-invulnerability")
            assertThat(s.p1.amber).isEqualTo(mine)
            assertThat(s.p2.amber).isZero()
        }
    }

    @Test
    fun `anahita takes nothing without an artifact`() {
        val s = scenario { player1 { house(House.SANCTUM); inPlay("anahita-the-trader") }; player2 { amber(2) } }
        s.reap("anahita-the-trader")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    // ancient-yurk
    @Test
    fun `ancient yurk discards three cards from hand`() {
        val s = scenario { player1 { house(House.DIS); hand("ancient-yurk", "dust-pixie", "flaxia", "niffle-ape") }; player2 { hand("batdrone") } }
        s.play("ancient-yurk")
        assertThat(s.p1.discard).containsExactlyInAnyOrder("dust-pixie", "flaxia", "niffle-ape")
        assertThat(s.p2.hand).containsExactly("batdrone")
    }

    // baron-mengevin
    private fun baron() = scenario {
        player1 { house(House.SANCTUM); inPlay("baron-mengevin"); hand("bulwark", "batdrone") }
        player2 { amber(3); hand("protectrix") }
    }

    @Test
    fun `baron mengevin captures when its controller discards a sanctum card`() {
        val s = baron()
        s.discard("bulwark")
        assertThat(s.p1.creature("baron-mengevin").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `baron mengevin ignores other houses and the opponent's discards`() {
        val s = baron()
        s.chooseHouse(House.LOGOS)
        s.discard("batdrone")
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        s.discard("protectrix")
        assertThat(s.p1.creature("baron-mengevin").capturedAmber).isZero()
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // bloodshard-imp
    @Test
    fun `bloodshard imp destroys every creature that reaps`() {
        val s = scenario { player1 { house(House.DIS); inPlay("bloodshard-imp"); inPlay("ember-imp") }; player2 { inPlay("flaxia") } }
        s.reap("ember-imp")
        assertThat(s.p1.discard).contains("ember-imp")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.reap("flaxia")
        assertThat(s.p2.discard).contains("flaxia")

        val itself = scenario { player1 { house(House.DIS); inPlay("bloodshard-imp") } }
        itself.reap("bloodshard-imp")
        assertThat(itself.p1.discard).contains("bloodshard-imp")
    }

    // bronze-key-imp
    private fun bronze() = scenario {
        player1 { house(House.DIS); amber(12); inPlay("bronze-key-imp"); hand("key-charge") }
        player2 { amber(6); hand("gongoozle") }
    }

    @Test
    fun `bronze key imp stops both players forging their first key`() {
        val s = bronze()
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p2.keys).isZero()
        s.endTurn()
        s.chooseHouse(House.DIS)
        assertThat(s.p1.keys).isZero()
        assertThat(s.p1.amber).isEqualTo(12)
        s.play("key-charge")
        assertThat(s.p1.keys).isZero()
    }

    @Test
    fun `keys can be forged again once bronze key imp is destroyed`() {
        val s = bronze()
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("gongoozle")
        assertThat(s.p1.creatures).isEmpty()
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(6)
    }

    // bumblebird
    @Test
    fun `bumblebird gives the other friendly untamed creatures two power counters`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("bumblebird"); inPlay("dust-pixie"); inPlay("flaxia"); inPlay("batdrone") }
            player2 { inPlay("niffle-ape") }
        }
        s.play("bumblebird")
        assertThat(s.p1.creature("bumblebird").powerCounters).isZero()
        assertThat(s.p1.creature("dust-pixie").powerCounters).isEqualTo(2)
        assertThat(s.p1.creature("flaxia").powerCounters).isEqualTo(2)
        assertThat(s.p1.creature("batdrone").powerCounters).isZero()
        assertThat(s.p2.creature("niffle-ape").powerCounters).isZero()
    }

    // carpet-phloxem
    @Test
    fun `carpet phloxem deals 4 to each creature only without friendly creatures`() {
        val s = scenario { player1 { house(House.MARS); hand("carpet-phloxem") }; player2 { inPlay("zorg"); inPlay("batdrone") } }
        s.play("carpet-phloxem")
        assertThat(s.p2.creature("zorg").damage).isEqualTo(4)
        assertThat(s.p2.discard).contains("batdrone")

        val guarded = scenario { player1 { house(House.MARS); hand("carpet-phloxem"); inPlay("mindwarper") }; player2 { inPlay("zorg") } }
        guarded.play("carpet-phloxem")
        assertThat(guarded.p2.creature("zorg").damage).isZero()
    }

    // containment-field
    @Test
    fun `containment field destroys its creature after the creature's own ability`() {
        val s = scenario {
            player1 { house(House.MARS); amber(2); hand("containment-field"); inPlay("xanthyx-harvester") }
            player2 { inPlay("mother") }
        }
        s.upgrade("containment-field", "xanthyx-harvester")
        s.reap("xanthyx-harvester")
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p1.discard).contains("xanthyx-harvester", "containment-field")
    }

    @Test
    fun `containment field lets collector worm archive before it is destroyed`() {
        val s = scenario {
            player1 { house(House.MARS); hand("containment-field"); inPlay("collector-worm") }
            player2 { inPlay("mother") }
        }
        s.upgrade("containment-field", "collector-worm")
        s.fight("collector-worm", "mother")
        assertThat(s.p1.archives).containsExactly("mother")
        assertThat(s.p1.discard).contains("collector-worm")
        assertThat(s.p2.creatures).isEmpty()
    }

    // cybergiant-rig
    @Test
    fun `cybergiant rig turns damage into counters that wear off on its creature's turns`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("cybergiant-rig"); inPlay("groggins", damage = 6) } }
        s.upgrade("cybergiant-rig", "groggins")
        val groggins = s.p1.creature("groggins")
        assertThat(groggins.damage).isZero()
        assertThat(groggins.powerCounters).isEqualTo(6)
        s.endTurn()
        assertThat(groggins.powerCounters).isEqualTo(5)
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(groggins.powerCounters).isEqualTo(5)
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(groggins.powerCounters).isEqualTo(4)
    }

    @Test
    fun `cybergiant rig on an enemy creature wears off on the enemy's turns`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("cybergiant-rig") }; player2 { inPlay("troll", damage = 3) } }
        s.upgrade("cybergiant-rig", "troll")
        val troll = s.p2.creature("troll")
        assertThat(troll.powerCounters).isEqualTo(3)
        s.endTurn()
        assertThat(troll.powerCounters).isEqualTo(3)
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(troll.powerCounters).isEqualTo(2)
    }

    // destroy-them-all
    private fun destroyable(theirs: List<String>) = scenario {
        player1 { house(House.LOGOS); theirs.forEach { inPlay(it) }; artifact("flamethrower"); hand("backup-copy") }
        player2 { house(House.MARS); hand("destroy-them-all") }
    }

    @Test
    fun `destroy them all destroys an artifact a creature and an upgrade at once`() {
        val s = destroyable(listOf("batdrone"))
        s.upgrade("backup-copy", "batdrone")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.play("destroy-them-all")
        assertThat(s.p1.library.first()).isEqualTo("batdrone")
        assertThat(s.p1.discard).contains("flamethrower", "backup-copy")
    }

    @Test
    fun `destroy them all can destroy an upgrade on another creature`() {
        val s = destroyable(listOf("batdrone", "troll"))
        s.upgrade("backup-copy", "batdrone")
        s.endTurn()
        s.chooseHouse(House.MARS)
        s.play("destroy-them-all")
        assertThat(s.p1.board()).containsExactly("batdrone")
        assertThat(s.p1.discard).contains("flamethrower", "backup-copy", "troll")
    }

    // destructive-analysis
    private fun analysis() = scenario {
        player1 { house(House.MARS); hand("destructive-analysis"); archives("tunk") }
        player2 { inPlay("troll") }
    }

    @Test
    fun `destructive analysis purges archived cards for 2 more damage each`() {
        val s = scenario { player1 { house(House.MARS); hand("destructive-analysis"); archives("tunk") }; player2 { inPlay("flaxia") } }
        s.play("destructive-analysis")
        assertThat(s.p1.purged).containsExactly("tunk")
        assertThat(s.p2.discard).contains("flaxia")
    }

    @Test
    fun `destructive analysis may purge nothing`() {
        val s = analysis()
        s.play("destructive-analysis")
        assertThat(s.p1.archives).containsExactly("tunk")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    // earthbind
    private fun bound() = scenario {
        player1 { house(House.UNTAMED); inPlay("flaxia"); inPlay("dew-faerie"); hand("earthbind", "bumblebird", "punctuated-equilibrium", "mimicry"); amber(1) }
        player2 { inPlay("troll"); discard("mind-barb"); hand("brammo", "brammo", "brammo", "brammo"); amber(3) }
    }.also { it.upgrade("earthbind", "flaxia") }

    @Test
    fun `earthbind stops use until its controller discards a card`() {
        val s = bound()
        assertThat(s.canUse("flaxia")).isFalse()
        s.discard("bumblebird")
        assertThat(s.canUse("flaxia")).isTrue()
    }

    @Test
    fun `earthbind counts discards made by card effects`() {
        val s = bound()
        s.play("punctuated-equilibrium")
        assertThat(s.canUse("flaxia")).isTrue()
    }

    @Test
    fun `earthbind ignores the opponent's discards and discards from a deck`() {
        val s = bound()
        s.play("mimicry")
        assertThat(s.p2.hand).hasSize(3)
        assertThat(s.canUse("flaxia")).isFalse()
    }

    // entropic-manipulator
    @Test
    fun `entropic manipulator moves damage between creatures without using armor`() {
        val s = scenario {
            player1 { house(House.MARS); hand("entropic-manipulator"); inPlay("troll", damage = 6) }
            player2 { inPlay("sequis"); inPlay("zorg", damage = 3) }
        }
        s.play("entropic-manipulator")
        assertThat(s.p2.creatures.sumOf { it.damage }).isEqualTo(3)
        assertThat(s.p2.creatures).allMatch { it.armorUsedThisTurn == 0 }
        assertThat(s.p1.creature("troll").damage).isEqualTo(6)
    }

    // exterminate-exterminate
    @Test
    fun `exterminate destroys a weaker non-mars creature per mars creature`() {
        val s = scenario {
            player1 { house(House.MARS); hand("exterminate-exterminate"); inPlay("blypyp"); inPlay("zorg"); inPlay("yxilx-dominator") }
            player2 { inPlay("commander-remiel"); inPlay("troll"); inPlay("sequis") }
        }
        s.play("exterminate-exterminate")
        assertThat(s.p2.board()).containsExactly("commander-remiel")
        assertThat(s.p1.creatures).hasSize(3)
    }

    // extinction
    @Test
    fun `extinction destroys every creature sharing a trait and gives a chain`() {
        val s = scenario {
            player1 { house(House.MARS); hand("extinction"); inPlay("flaxia"); inPlay("dust-pixie") }
            player2 { inPlay("dharna"); inPlay("hunting-witch"); inPlay("niffle-ape") }
        }
        s.play("extinction")
        assertThat(s.p2.discard).contains("dharna", "hunting-witch")
        assertThat(s.p2.board()).containsExactly("niffle-ape")
        assertThat(s.p1.board()).containsExactly("flaxia", "dust-pixie")
        assertThat(s.p1.chains).isEqualTo(1)
    }

    // eye-of-judgment
    @Test
    fun `eye of judgment purges a creature from a discard pile`() {
        val s = scenario { player1 { house(House.SANCTUM); artifact("eye-of-judgment"); discard("tunk") }; player2 { discard("batdrone") } }
        s.action("eye-of-judgment")
        assertThat(s.p2.purged).containsExactly("batdrone")
        assertThat(s.p1.discard).containsExactly("tunk")
    }

    // fetchdrones
    private fun drones(deck: List<String>, theirs: Int = 10, board: List<String> = listOf("archimedes", "batdrone")) = scenario {
        player1 { house(House.LOGOS); artifact("fetchdrones"); deck(*deck.toTypedArray()); board.forEach { inPlay(it) }; discard("foggify") }
        player2 { amber(theirs) }
    }.also { it.action("fetchdrones") }

    @Test
    fun `fetchdrones captures 2 amber per logos card discarded`() {
        listOf(
            Triple(listOf("brammo", "gub"), 10, 0),
            Triple(listOf("brammo", "foggify"), 10, 2),
            Triple(listOf("dextre", "foggify"), 10, 4),
            Triple(listOf("dextre", "foggify"), 3, 3),
            Triple(listOf("dextre", "foggify"), 1, 1)
        ).forEach { (deck, theirs, captured) ->
            val s = drones(deck, theirs)
            assertThat(s.p1.creatures.sumOf { it.capturedAmber }).describedAs("$deck $theirs").isEqualTo(captured)
            assertThat(s.p2.amber).isEqualTo(theirs - captured)
        }
    }

    @Test
    fun `fetchdrones only discards what the deck holds`() {
        val empty = drones(emptyList())
        assertThat(empty.p1.discard).containsExactly("foggify")
        assertThat(empty.p2.amber).isEqualTo(10)
        val one = drones(listOf("dextre"))
        assertThat(one.p2.amber).isEqualTo(8)
        val alone = drones(listOf("dextre", "foggify"), board = emptyList())
        assertThat(alone.p2.amber).isEqualTo(10)
        assertThat(alone.p1.library).isEmpty()
    }

    // forgemaster-og
    @Test
    fun `forgemaster og takes the rest of the amber from whoever forges`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("forgemaster-og"); amber(4) }; player2 { amber(8) } }
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isZero()
        assertThat(s.p1.amber).isEqualTo(4)
        s.p2.amber = 4
        s.p1.amber = 7
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // glyxl-proliferator
    @Test
    fun `glyxl proliferator archives a mars card only from a flank`() {
        val s = scenario { player1 { house(House.MARS); inPlay("zorg"); inPlay("glyxl-proliferator"); discard("yxilx-dominator", "troll") } }
        s.reap("glyxl-proliferator")
        assertThat(s.p1.archives).containsExactly("yxilx-dominator")
        assertThat(s.p1.discard).containsExactly("troll")

        val middle = scenario {
            player1 { house(House.MARS); inPlay("zorg"); inPlay("glyxl-proliferator"); inPlay("john-smyth"); discard("yxilx-dominator") }
        }
        middle.reap("glyxl-proliferator")
        assertThat(middle.p1.archives).isEmpty()
    }

    // grumpus-tamer
    @Test
    fun `grumpus tamer searches out one war grumpus per reap`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("grumpus-tamer"); deck("troll", "war-grumpus", "war-grumpus") } }
        s.reap("grumpus-tamer")
        assertThat(s.p1.hand).containsExactly("war-grumpus")
        s.p1.creature("grumpus-tamer").exhausted = false
        s.reap("grumpus-tamer")
        assertThat(s.p1.hand).containsExactly("war-grumpus", "war-grumpus")
        assertThat(s.p1.library).containsExactly("troll")
    }

    // heart-of-the-forest
    @Test
    fun `heart of the forest stops the player with more keys from forging`() {
        val ahead = scenario { player1 { house(House.UNTAMED); artifact("heart-of-the-forest") }; player2 { keys(1); amber(6) } }
        ahead.endTurn()
        assertThat(ahead.p2.keys).isEqualTo(1)
        assertThat(ahead.p2.amber).isEqualTo(6)

        val level = scenario { player1 { house(House.UNTAMED); artifact("heart-of-the-forest") }; player2 { amber(6) } }
        level.endTurn()
        assertThat(level.p2.keys).isEqualTo(1)
        assertThat(level.p2.amber).isZero()
    }

    // heist-night
    @Test
    fun `heist night steals per friendly thief`() {
        listOf(listOf("urchin", "dodger", "batdrone") to 2, listOf("batdrone") to 0).forEach { (board, stolen) ->
            val s = scenario { player1 { house(House.SHADOWS); hand("heist-night"); board.forEach { inPlay(it) } }; player2 { amber(5) } }
            s.play("heist-night")
            assertThat(s.p1.amber).isEqualTo(stolen)
            assertThat(s.p2.amber).isEqualTo(5 - stolen)
        }
    }
}
