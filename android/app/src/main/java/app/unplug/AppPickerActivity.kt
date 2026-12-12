package app.unplug

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.ListView

/** A checklist of the apps on the phone. Ticked apps are blocked while you're unplugged. */
class AppPickerActivity : Activity() {

    private data class App(val pkg: String, val label: String) {
        override fun toString() = label
    }

    private lateinit var list: ListView
    private var apps: List<App> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Prefs.isBlocking(this)) {
            // No changing the list while unplugged.
            finish()
            return
        }

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = packageManager.queryIntentActivities(launcher, 0)
            .map { App(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
            .filter { it.pkg != packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }

        list = ListView(this)
        list.choiceMode = AbsListView.CHOICE_MODE_MULTIPLE
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, apps)
        setContentView(list)

        val blocked = Prefs.blockedPackages(this)
        apps.forEachIndexed { i, app -> list.setItemChecked(i, app.pkg in blocked) }
    }

    override fun onPause() {
        super.onPause()
        if (!::list.isInitialized) return
        val checked = list.checkedItemPositions
        val chosen = apps.filterIndexed { i, _ -> checked.get(i) }.map { it.pkg }.toSet()
        Prefs.setBlockedPackages(this, chosen)
    }
}
