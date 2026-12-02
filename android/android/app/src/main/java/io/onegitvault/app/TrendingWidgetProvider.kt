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

class TrendingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id)
        }
    }

    companion object {
        fun updateWidget(context: Context, mgr: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(SecurePrefs.PREFS_WIDGET, Context.MODE_PRIVATE)
            val rawJson = prefs.getString(SecurePrefs.KEY_WIDGET_TRENDING, null)

            var title = "OneGitVault Trending"
            var desc = "Open Trending to stream today's fastest growing GitHub projects."
            var lang = "Open Source"
            var stars = "★ Top"
            var fullName = ""

            if (!rawJson.isNullOrEmpty()) {
                runCatching {
                    val obj = JSONObject(rawJson)
                    title = obj.optString("name", title)
                    desc = obj.optString("description", desc)
                    lang = obj.optString("language", lang)
                    val s = obj.optString("stars", "0").toLongOrNull() ?: 0L
                    stars = if (s >= 1000) "★ ${"%.1f".format(s / 1000.0)}k" else "★ $s"
                    fullName = obj.optString("full_name", "")
                }
            }

            val views = RemoteViews(context.packageName, R.layout.widget_trending).apply {
                setTextViewText(R.id.widget_repo_title, title)
                setTextViewText(R.id.widget_repo_desc, desc)
                setTextViewText(R.id.widget_language, lang)
                setTextViewText(R.id.widget_stars, stars)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("targetTab", "trending")
                if (fullName.isNotEmpty()) putExtra("targetRepo", fullName)
            }
            val pi = PendingIntent.getActivity(
                context,
                widgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            mgr.updateAppWidget(widgetId, views)
        }

        fun notifyWidgetDataChanged(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, TrendingWidgetProvider::class.java))
            for (id in ids) updateWidget(context, mgr, id)
        }
    }
}
