package com.skytouch.safety

class RateLimiter(private val maxSteps: Int = 12) {
    private var steps = 0
    private var unchangedCount = 0
    private var previousHash: Int? = null

    fun beginStep(): Boolean {
        steps += 1
        return steps <= maxSteps.coerceIn(1, 12)
    }

    fun observe(screenHash: Int): Boolean {
        unchangedCount = if (previousHash == screenHash) unchangedCount + 1 else 0
        previousHash = screenHash
        return unchangedCount < 2
    }

    fun reset() {
        steps = 0
        unchangedCount = 0
        previousHash = null
    }
}
