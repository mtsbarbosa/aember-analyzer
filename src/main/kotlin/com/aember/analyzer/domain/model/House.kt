package com.aember.analyzer.domain.model

enum class House {
    BROBNAR,
    DIS,
    EKWIDON,
    GEISTOID,
    LOGOS,
    MARS,
    OUBOROS,
    REDEMPTION,
    SANCTUM,
    SAURIAN,
    SHADOWS,
    SKYBORN,
    STAR_ALLIANCE,
    UNFATHOMABLE,
    UNTAMED;

    companion object {
        private fun key(value: String) = value.filterNot { it == ' ' || it == '_' }.lowercase()

        /** Master Vault writes `staralliance`, the catalog `Star Alliance`, the enum `STAR_ALLIANCE`. */
        fun parseOrNull(value: String): House? = entries.firstOrNull { key(it.name) == key(value) }

        fun parse(value: String): House =
            parseOrNull(value) ?: throw IllegalArgumentException("Unknown house: $value")
    }
}
