package com.skytouch.perception

import android.app.Activity

/**
 * Screen capture is not enabled in this release. This prevents private content in other
 * applications from being copied into prompts or sent to an external model.
 */
class ScreenCapture {
    fun requestConsent(activity: Activity) {
        throw UnsupportedOperationException("Screen capture is disabled in this privacy-preserving release.")
    }

    fun stop() = Unit
}
