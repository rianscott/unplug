package app.unplug

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.AbsListView
import android.widget.ArrayAdapter
import android.widget.ListView

/** A checklist of the apps on the phone. Ticked apps are blocked while you're unplugged. */
class AppPickerActivity : Activity() {

    companion object {
        /** When set, edit this schedule's apps instead of the tag's app list. */
        const val EXTRA_SCHEDULE_ID = "scheduleId"
    }

    private var scheduleId: String? = null

    private data class App(val pkg: String, val label: String) {
        override fun toString() = label
    }

    private lateinit var list: ListView
    private var apps: List<App> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID)
        val sid = scheduleId
        val initial: Set<String>
        if (sid == null) {
            // No changing the tag's list while unplugged.
            if (Prefs.isBlocking(this)) return finish()
            initial = Prefs.blockedPackages(this)
        } else {
            val sched = Schedules.get(this, sid) ?: return finish()
            // No changing a schedule while it is blocking.
            if (sched.isBlockingNow(System.currentTimeMillis())) return finish()
            title = "Apps for " + sched.name
            initial = sched.packages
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

        apps.forEachIndexed { i, app -> list.setItemChecked(i, app.pkg in initial) }
    }

    override fun onPause() {
        super.onPause()
        if (!::list.isInitialized) return
        val checked = list.checkedItemPositions
        val chosen = apps.filterIndexed { i, _ -> checked.get(i) }.map { it.pkg }.toSet()
        val sid = scheduleId
        if (sid == null) {
            Prefs.setBlockedPackages(this, chosen)
        } else {
            Schedules.get(this, sid)?.let { Schedules.put(this, it.copy(packages = chosen)) }
        }
    }
}
