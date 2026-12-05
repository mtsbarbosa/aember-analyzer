package com.aember.analyzer.domain.engine.cards

import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel

/**
 * Auto-generated Core set card definitions from keyteki CotA.json.
 * Cards not listed here resolve as vanilla.
 */
val coreSetCards = listOf(
    card("anger") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("barehanded") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("blood-money") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("brothers-in-battle") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("burn-the-stockpile") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("champion-s-challenge") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("coward-s-end") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("follow-the-leader") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lava-ball") {
            play(DealDamage(4, AnyCreature(), splash = 2))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("loot-the-bodies") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("take-that-smartypants") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("punch") {
            play(DealDamage(3, AnyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("relentless-assault") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("smith") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sound-the-horns") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tremor") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("unguarded-camp") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("warsong") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("autocannon") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("banner-of-battle") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("cannon") {
            action("Deal 2D to a creature", DealDamage(2, AnyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("gauntlet-of-command") {
            action("Ready and fight with a friendly creature", ReadyAndFight(FriendlyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("iron-obelisk") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mighty-javelin") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("pile-of-skulls") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("screechbomb") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-warchest") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bilgum-avalanche") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("valdr") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("bumpsy") {
            play(LoseAmber(1, OpponentPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("earthshaker") {
            play(DestroyWeakCreatures(3))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("firespitter") {
            beforeFight(DealDamage(1, EnemyCreature(Scope.ALL)))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("ganger-chieftain") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("grenade-snib") {
            destroyed(LoseAmber(2, OpponentPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("headhunter") {
            fight(GainAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("hebe-the-huge") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("kelifi-dragon") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("king-of-the-crag") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("krump") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lomir-flamefist") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("looter-goblin") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mugwump") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("pingle-who-annoys") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("rock-hurling-giant") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("rogue-ogre") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("smaaash") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tireless-crocag") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("troll") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("wardrummer") {
            play(ReturnToHand(OtherFriendlyCreatureWithHouse(com.aember.analyzer.domain.model.House.BROBNAR, Scope.ALL)))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("blood-of-titans") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("phoenix-heart") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Mapped simple parts; complex interaction not implemented")
        },
    card("yo-mama-mastery") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("a-fair-game") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("arise") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("control-the-weak") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("creeping-oblivion") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dance-of-doom") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("fear") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("gateway-to-dis") {
            play(Sequence(listOf(Destroy(AnyCreature(Scope.ALL)), GainChains(3, SelfPlayer))))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("gongoozle") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("guilty-hearts") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hand-of-dis") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hecatomb") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tendrils-of-pain") {
            play(DealDamage(1, AnyCreature(Scope.ALL)))
            fidelity(FidelityLevel.APPROXIMATED, "Approximated; complex interaction ignored")
        },
    card("hysteria") {
            play(ReturnToHand(AnyCreature(Scope.ALL)))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("key-hammer") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mind-barb") {
            play(DiscardRandom(1, OpponentPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("pandemonium") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("poltergeist") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("red-hot-armor") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("three-fates") {
            play(DestroyMostPowerful(3))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("annihilation-ritual") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("dominator-bauble") {
            action("Use a friendly creature", UseCreature(FriendlyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("key-to-dis") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lash-of-broken-dreams") {
            action("Keys cost 3A during your opponents next turn", NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("library-of-the-damned") {
            action("Archive a card", ArchiveFromHand(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("lifeward") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sacrificial-altar") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("screaming-cave") {
            action("Shuffle your hand and discard pile into your deck", ShuffleHandAndDiscardIntoDeck(SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("soul-snatcher") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("charette") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("drumble") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("dust-imp") {
            destroyed(GainAmber(2))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("eater-of-the-dead") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ember-imp") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("gabos-longarms") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("overlord-greking") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("guardian-demon") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("master-of-1") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("master-of-2") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("master-of-3") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("pit-demon") {
            action("Steal 1A", StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("pitlord") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("restringuntus") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("shaffles") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("shooler") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("snudge") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("stealer-of-souls") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("succubus") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tentacus") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-terror") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tocsin") {
            reap(DiscardRandom(1, OpponentPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("tolas") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("truebaru") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("collar-of-subordination") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("flame-wreathed") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bouncing-deathquark") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dimension-door") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("effervescent-principle") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("foggify") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("help-from-future-self") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("interdimensional-graft") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("knowledge-is-power") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("labwork") {
            play(ArchiveFromHand(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("library-access") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("neuro-syphon") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("phase-shift") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("positron-bolt") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("random-access-archives") {
            play(ArchiveTopDeck(SelfPlayer))
            fidelity(FidelityLevel.PARTIAL, "Mapped simple parts; complex interaction not implemented")
        },
    card("remote-access") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("reverse-time") {
            play(SwapDeckAndDiscard(SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("scrambler-storm") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sloppy-labwork") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("twin-bolt-emission") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("wild-wormhole") {
            play(PlayTopCard(SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("anomaly-exploiter") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("chaos-portal") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("crazy-killing-machine") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("library-of-babble") {
            action("Draw a card", Draw(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("mobius-scroll") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("pocket-universe") {
            action("Move 1A from your pool to Pocket Universe", NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("spangler-box") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("spectral-tunneler") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("strange-gizmo") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-howling-pit") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("batdrone") {
            fight(StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("brain-eater") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dextre") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("doc-bookton") {
            reap(Draw(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("dr-escotera") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dysania") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ganymede-archivist") {
            reap(ArchiveFromHand(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("harland-mindlock") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("quixo-the-adventurer") {
            fight(Draw(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("mother") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("neutron-shark") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("novu-archaeologist") {
            action("Archive a card from your discard pile", ArchiveFromDiscard(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("ozmo-martianologist") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("psychic-bug") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("replicator") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("research-smoko") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("skippy-timehog") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("timetraveller") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("titan-mechanic") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("vespilon-theorist") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("veylan-analyst") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("experimental-therapy") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("rocket-boots") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("transposition-sandals") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ammonia-clouds") {
            play(DealDamage(3, AnyCreature(Scope.ALL)))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("battle-fleet") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("deep-probe") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("emp-blast") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hypnotic-command") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("irradiated-mber") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("key-abduction") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("martian-hounds") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("martians-make-bad-allies") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mass-abduction") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mating-season") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mothership-support") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("orbital-bombardment") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("phosphorus-stars") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("psychic-network") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sample-collection") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("shatter-storm") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("soft-landing") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("squawker") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("total-recall") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("combat-pheromones") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("commpod") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("crystal-hive") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("custom-virus") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("feeding-pit") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("invasion-portal") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("incubation-chamber") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mothergun") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sniffer") {
            action("For the remainder of the turn each creature loses elusive", NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("swap-widget") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("blypyp") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("chuff-ape") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ether-spider") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("grabber-jammer") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("grommid") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("john-smyth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mindwarper") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("phylyx-the-disintegrator") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("qyxxlyx-plague-master") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("tunk") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ulyq-megamouth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("uxlyx-the-zookeeper") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("vezyma-thinkdrone") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("yxili-marauder") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("yxilo-bolter") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("yxilx-dominator") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("zorg") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("zyzzix-the-many") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("biomatrix-backup") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("brain-stem-antenna") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("jammer-pack") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("red-planet-ray-gun") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("begone") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("blinding-light") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("charge") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("cleansing-wave") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("clear-mind") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("doorstep-to-heaven") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("glorious-few") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("honorable-claim") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("inspiration") {
            play(ReadyAndUse(FriendlyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("mighty-lance") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("oath-of-poverty") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("one-stood-against-many") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("radiant-truth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("shield-of-justice") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("take-hostages") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("terms-of-redress") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-harder-they-come") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-spirit-s-way") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("virtuous-works") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("epic-quest") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("gorm-of-omm") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hallowed-blaster") {
            action("Heal 3 damage from a creature", Heal(3, AnyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("potion-of-invulnerability") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("round-table") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sigil-of-brotherhood") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("whispering-reliquary") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bulwark") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("champion-anaphiel") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("champion-tabris") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("commander-remiel") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("duma-the-martyr") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("francus") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("grey-monk") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hayyel-the-merchant") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("horseman-of-death") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("horseman-of-famine") {
            play(DestroyLeastPowerful(1))
            reap(DestroyLeastPowerful(1))
            fight(DestroyLeastPowerful(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("horseman-of-pestilence") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("horseman-of-war") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("jehu-the-bureaucrat") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lady-maxena") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lord-golgotha") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("numquid-the-fair") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("protectrix") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("raiding-knight") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sanctum-guardian") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sequis") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sergeant-zakiel") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("staunch-knight") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("gatekeeper") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-vaultkeeper") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("veemos-lightbringer") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("armageddon-cloak") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("mantle-of-the-zealot") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("protect-the-weak") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("shoulder-armor") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bait-and-switch") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("booby-trap") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("finishing-blow") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ghostly-hand") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hidden-stash") {
            play(ArchiveFromHand(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("imperial-traitor") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("key-of-darkness") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lights-out") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("miasma") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("nerve-blast") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("one-last-job") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("oubliette") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("pawn-sacrifice") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("poison-wave") {
            play(DealDamage(2, AnyCreature(Scope.ALL)))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("relentless-whispers") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("routine-job") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("too-much-to-protect") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("treasure-map") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("customs-office") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("evasion-sigil") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("longfused-mines") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("masterplan") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("safe-place") {
            action("Move 1A from your pool to Safe Place", NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("seeker-needle") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("skeleton-key") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("special-delivery") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("speed-sigil") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("subtle-maul") {
            action("Your opponent discards a random card from their hand", DiscardRandom(1, OpponentPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("the-sting") {
            action("Sacrifice The Sting", NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("bad-penny") {
            destroyed(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("bulleteye") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("carlo-phantom") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("deipno-spymaster") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("faygin") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("macis-asp") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mack-the-knife") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("magda-the-rat") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mooncurser") {
            fight(StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("nexus") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("noddy-the-thief") {
            action("Steal 1A", StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("old-bruno") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dodger") {
            fight(StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("selwyn-the-fence") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("shadow-self") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("silvertooth") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("smiling-ruth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("sneklifter") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("umbra") {
            fight(StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("urchin") {
            play(StealAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("duskrunner") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ring-of-invisibility") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("silent-dagger") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("cooperative-hunting") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("curiosity") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("fertility-chant") {
            play(GainAmberOpponent(2))
            fidelity(FidelityLevel.PARTIAL, "Mapped simple parts; complex interaction not implemented")
        },
    card("fogbank") {
            play(NoEffect)
            fidelity(FidelityLevel.PARTIAL, "Effect text present but not yet implemented")
        },
    card("full-moon") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("grasping-vines") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("key-charge") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lifeweb") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lost-in-the-woods") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mimicry") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("nature-s-call") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("nocturnal-maneuver") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("perilous-wild") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("regrowth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("save-the-pack") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("scout") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("stampede") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("the-common-cold") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("troop-call") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("vigor") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("word-of-returning") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bear-flute") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("nepenthe-seed") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ritual-of-balance") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ritual-of-the-hunt") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("world-tree") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("ancient-bear") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("bigtwig") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("witch-of-the-wilds") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("briar-grubbling") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("chota-hazri") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("dew-faerie") {
            reap(GainAmber(1))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("dust-pixie") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("flaxia") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("fuzzy-gruen") {
            play(GainAmberOpponent(1))
            fidelity(FidelityLevel.PARTIAL, "Mapped simple parts; complex interaction not implemented")
        },
    card("giant-sloth") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("halacor") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("inka-the-spider") {
            play(Stun(AnyCreature()))
            reap(Stun(AnyCreature()))
            fidelity(FidelityLevel.PARTIAL, "Mapped simple parts; complex interaction not implemented")
        },
    card("kindrith-longshot") {
            reap(DealDamage(2, AnyCreature()))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("snufflegator") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("lupo-the-scarred") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mighty-tiger") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("murmook") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("mushroom-man") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("niffle-ape") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("niffle-queen") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("piranha-monkeys") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("teliga") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("hunting-witch") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("witch-of-the-eye") {
            reap(ReturnFromDiscardToHand(1, SelfPlayer))
            fidelity(FidelityLevel.FULL, "All effect sentences mapped")
        },
    card("way-of-the-bear") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            },
    card("way-of-the-wolf") {
                // Implemented by an override list in CoreCards.kt; not generated.
                play(NoEffect)
                fidelity(FidelityLevel.PARTIAL, "Overridden: real implementation lives in an override list")
            })
