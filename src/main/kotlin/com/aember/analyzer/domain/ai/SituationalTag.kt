package com.aember.analyzer.domain.ai

/**
 * Tags for cards whose play value depends heavily on the board situation
 * (board wipes and soft resets). Loaded from `ai/situational-cards.txt`.
 */
enum class SituationalTag { WIPE_FULL, WIPE_SOFT }
