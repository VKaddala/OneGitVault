package io.onegitvault.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.onegitvault.app.data.SecurePrefs
import org.json.JSONObject

class VaultReleaseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(SecurePrefs.PREFS_WIDGET, Context.MODE_PRIVATE)
            val rawJson = prefs.getString(SecurePrefs.KEY_WIDGET_VAULT, null)

            var title = "OneGitVault Radar"
            var desc = "Bookmark and watch repos in your Vault to monitor new releases here."
            var tag = "Ready"
            var status = "Tap to open Release Radar"
            var fullName = ""

            if (!rawJson.isNullOrEmpty()) {
                runCatching {
                    val obj = JSONObject(rawJson)
                    title = obj.optString("name", title)
                    desc = obj.optString("description", desc)
                    tag = obj.optString("latest_tag", tag)
                    fullName = obj.optString("full_name", "")
                    val hasNew = obj.optString("has_new_update", "false") == "true"
                    status = if (hasNew) "New release $tag available!" else "Tracking $fullName"
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_vault_release).apply {
                setTextViewText(R.id.widget_vault_repo_title, title)
                setTextViewText(R.id.widget_vault_tag, tag)
                setTextViewText(R.id.widget_vault_desc, desc)
                setTextViewText(R.id.widget_vault_update_status, status)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("targetTab", "vault")
                if (fullName.isNotEmpty()) putExtra("targetRepo", fullName)
            }
            val pi = PendingIntent.getActivity(
                context,
                widgetId + 1000,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_vault_root, pi)
            mgr.updateAppWidget(widgetId, views)
        }

        fun notifyWidgetDataChanged(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, VaultReleaseWidgetProvider::class.java))
            for (id in ids) updateWidget(context, mgr, id)
        }
    }
}
