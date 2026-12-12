package app.unplug

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

/** The screen you see instead of a blocked app. */
class BlockedActivity : Activity() {

    companion object {
        const val EXTRA_PACKAGE = "pkg"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocked)
        findViewById<Button>(R.id.goHome).setOnClickListener { goHome() }
        show(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        show(intent)
    }

    private fun show(intent: Intent?) {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        val name = pkg?.let {
            try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString()
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        } ?: "This app"
        findViewById<TextView>(R.id.blockedText).text =
            "$name is blocked while you're unplugged.\nTap your tag to reconnect."
    }

    private fun goHome() {
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
}
