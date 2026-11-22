package com.draw.onme.domain.model

/**
 * Mood and behavioral states of the mascot Pup.
 */
enum class PupMood {
    /**
     * Pup is sitting quietly in the corner, happily watching the user draw.
     */
    IDLE,

    /**
     * Pup is happily bouncing, e.g. after being tapped to say hello.
     */
    EXCITED,

    /**
     * The user drew a high-scoring stencil drawing.
     */
    PROUD,

    /**
     * Pup is offering friendly tips on how to improve a stencil drawing.
     */
    ENCOURAGING
}
