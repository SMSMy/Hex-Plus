package ly.anoma.hex.keyboard

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import ly.anoma.hex.MainActivity
import ly.anoma.hex.R

/** Pure-JVM selection rules for the Clipboard Home-Screen Widget.
 * Never shows hidden items, images, or blank entries; preserves pinned-first order. */
internal object ClipboardWidgetRules {
    const val MAX_ITEMS = 5

    fun visibleItems(items: List<CopiedText>, enabled: Boolean, limit: Int = MAX_ITEMS): List<CopiedText> {
        if (!enabled || limit <= 0) return emptyList()
        return items.asSequence()
            .filter { !it.hidden && !it.isImage && it.text.isNotBlank() }
            .take(limit)
            .toList()
    }

    fun textHash(text: String): Int = text.hashCode()
}

/** Optional Home-Screen widget for the encrypted Clipboard history.
 * Displays only visible (non-hidden) text items; tapping an item copies it to the system clipboard
 * using only its hash + copiedAt in PendingIntent extras (raw clipboard text NEVER goes in Intent extras). */
class ClipboardWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) updateWidget(context, appWidgetManager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH -> refreshAll(context)
            ACTION_COPY_ITEM -> {
                val copiedAt = intent.getLongExtra(EXTRA_COPIED_AT, -1L)
                val hash = intent.getIntExtra(EXTRA_TEXT_HASH, 0)
                if (copiedAt > 0) {
                    val item = ClipboardHistory.items(context).firstOrNull {
                        !it.hidden && !it.isImage && it.copiedAt == copiedAt && it.text.hashCode() == hash
                    }
                    if (item != null) {
                        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                        cm?.setPrimaryClip(hexClip(context.getString(R.string.app_name), item.text))
                        Toast.makeText(context, R.string.clipboard_widget_copied, Toast.LENGTH_SHORT).show()
                    }
                }
                refreshAll(context)
            }
        }
    }

    override fun onEnabled(context: Context) {
        refreshAll(context)
    }

    companion object {
        const val ACTION_REFRESH = "ly.anoma.hex.action.CLIPBOARD_WIDGET_REFRESH"
        const val ACTION_COPY_ITEM = "ly.anoma.hex.action.CLIPBOARD_WIDGET_COPY"
        private const val EXTRA_COPIED_AT = "copied_at"
        private const val EXTRA_TEXT_HASH = "text_hash"

        fun requestUpdate(context: Context) = refreshAll(context)

        fun refreshAll(context: Context) {
            runCatching {
                val app = context.applicationContext
                val manager = AppWidgetManager.getInstance(app) ?: return
                val component = ComponentName(app, ClipboardWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isEmpty()) return
                for (id in ids) updateWidget(app, manager, id)
            }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_clipboard)
            val history = runCatching { ClipboardHistory.items(context) }.getOrDefault(emptyList())
            val enabled = runCatching {
                context.getSharedPreferences("typing", Context.MODE_PRIVATE).getBoolean("clipboardHistory", true)
            }.getOrDefault(true)
            val items = ClipboardWidgetRules.visibleItems(history, enabled, ClipboardWidgetRules.MAX_ITEMS)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_PAGE, MainActivity.PAGE_CLIPBOARD)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            views.setOnClickPendingIntent(R.id.widget_header, PendingIntent.getActivity(
                context, 1, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))
            views.setOnClickPendingIntent(R.id.widget_settings, PendingIntent.getActivity(
                context, 2, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))

            val refreshIntent = Intent(context, ClipboardWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
                data = Uri.parse("hexplus://widget/refresh/$widgetId")
            }
            views.setOnClickPendingIntent(R.id.widget_refresh, PendingIntent.getBroadcast(
                context, 3, refreshIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))

            val rowIds = intArrayOf(
                R.id.widget_item_0, R.id.widget_item_1, R.id.widget_item_2, R.id.widget_item_3, R.id.widget_item_4,
            )
            if (items.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                for (id in rowIds) views.setViewVisibility(id, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
                for ((i, id) in rowIds.withIndex()) {
                    val item = items.getOrNull(i)
                    if (item == null) {
                        views.setViewVisibility(id, View.GONE)
                    } else {
                        views.setViewVisibility(id, View.VISIBLE)
                        val flat = ClipboardRules.preview(item.text).replace('\n', ' ').trim()
                        val preview = if (flat.length > 48) flat.take(47) + "…" else flat
                        views.setTextViewText(id, if (item.pinned) "★ $preview" else preview)
                        val copyIntent = Intent(context, ClipboardWidgetProvider::class.java).apply {
                            action = ACTION_COPY_ITEM
                            data = Uri.parse("hexplus://widget/copy/$widgetId/$i")
                            putExtra(EXTRA_COPIED_AT, item.copiedAt)
                            putExtra(EXTRA_TEXT_HASH, ClipboardWidgetRules.textHash(item.text))
                        }
                        views.setOnClickPendingIntent(id, PendingIntent.getBroadcast(
                            context, 100 + i, copyIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ))
                    }
                }
            }
            manager.updateAppWidget(widgetId, views)
        }
    }
}
