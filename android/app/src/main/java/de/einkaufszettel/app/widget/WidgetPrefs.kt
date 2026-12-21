package de.einkaufszettel.app.widget

import android.content.Context

/** Merkt sich, welche Liste ein Widget anzeigt (pro Widget-ID). */
object WidgetPrefs {
    private const val FILE = "widgets"

    fun listId(context: Context, appWidgetId: Int): Long? {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val key = "list_$appWidgetId"
        return if (p.contains(key)) p.getLong(key, 0) else null
    }

    fun setListId(context: Context, appWidgetId: Int, listId: Long) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putLong("list_$appWidgetId", listId).apply()
    }

    /** Kennung des zuletzt angezeigten Inhalts, überlebt das Ende des App-Prozesses. */
    fun shown(context: Context, appWidgetId: Int): Int? {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val key = "shown_$appWidgetId"
        return if (p.contains(key)) p.getInt(key, 0) else null
    }

    fun setShown(context: Context, appWidgetId: Int, fingerprint: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("shown_$appWidgetId", fingerprint).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .remove("list_$appWidgetId")
            .remove("shown_$appWidgetId").apply()
    }
}
