package com.aember.analyzer.infrastructure.persistence

import com.aember.analyzer.domain.engine.model.GameState
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility
import com.fasterxml.jackson.annotation.PropertyAccessor
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.introspect.AnnotatedField
import com.fasterxml.jackson.databind.introspect.AnnotatedMember
import com.fasterxml.jackson.databind.introspect.JacksonAnnotationIntrospector
import com.fasterxml.jackson.databind.module.SimpleModule
import com.fasterxml.jackson.databind.json.JsonMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.module.kotlin.kotlinModule

/**
 * A game state as JSON and back, for stored positions. Every field is kept except the logs, the random source, the
 * per-match hooks and what only exists while an effect resolves, so a state is taken between decisions.
 */
object PositionCodec {

    private val skipped = setOf("log", "fidelityLog", "foundScript", "rng", "turnScopedReactions", "currentEvent", "copyingCard", "damageSource", "playBridge")

    private val mapper = JsonMapper.builder()
        .annotationIntrospector(object : JacksonAnnotationIntrospector() {
            override fun hasIgnoreMarker(m: AnnotatedMember): Boolean =
                (m is AnnotatedField && (m.name in skipped || Function::class.java.isAssignableFrom(m.rawType) ||
                    Lazy::class.java.isAssignableFrom(m.rawType))) || super.hasIgnoreMarker(m)
        })
        .addModule(kotlinModule())
        // The match's sets keep insertion order; Jackson's default would be a hash set, ordered differently in every run.
        .addModule(SimpleModule().addAbstractTypeMapping(Set::class.java, LinkedHashSet::class.java))
        .visibility(PropertyAccessor.ALL, Visibility.NONE)
        .visibility(PropertyAccessor.FIELD, Visibility.ANY)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build()

    /** False while something the JSON cannot hold is pending: such a moment is not a storable position. */
    fun canStore(game: GameState): Boolean =
        !game.done && game.turnScopedReactions.isEmpty() && game.copyingCard == null &&
            game.players.all { it.typedNonHousePlays.isEmpty() }

    fun encode(game: GameState): ObjectNode = mapper.valueToTree(game)

    fun decode(state: ObjectNode): GameState = mapper.treeToValue(state, GameState::class.java)
}
