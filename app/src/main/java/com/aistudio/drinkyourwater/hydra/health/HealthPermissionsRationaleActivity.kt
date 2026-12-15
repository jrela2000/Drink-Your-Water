package com.aistudio.drinkyourwater.hydra.health

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Health Connect opens this when someone asks why the app wants health access. It shows the
 * privacy policy (which has a Health Connect section) and closes.
 */
class HealthPermissionsRationaleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL))) }
        finish()
    }

    companion object {
        const val PRIVACY_URL = "https://jarrodqsimpson.com/drink-your-water/privacy"
    }
}
