package eu.kanade.tachiyomi.ui.reader

import android.app.Activity
import android.content.Intent
import android.os.Bundle

// KMK -->
/**
 * 69 mod: opens a reader window and is gone before it can be seen. The app's own screen can't start its icon entry a
 * second time by itself: Android would hand the request to the screen that is already open.
 */
class Mod69WindowStartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Mod69Windows.asWindow(this, Intent().putExtras(intent)))
        finish()
    }
}
// KMK <--
