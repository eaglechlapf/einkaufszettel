package de.einkaufszettel.app.widget

import android.content.Context
import de.einkaufszettel.app.data.AppJson

/** Merkt sich, welche Liste ein Widget anzeigt und was zuletzt darin stand (pro Widget-ID). */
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

    /** Zuletzt geladene Liste, damit das Widget auch ohne Netz etwas zu zeigen hat. */
    internal fun savedList(context: Context, appWidgetId: Int): WidgetState.Loaded? {
        val json = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString("saved_$appWidgetId", null) ?: return null
        return runCatching { AppJson.decodeFromString(WidgetState.Loaded.serializer(), json) }.getOrNull()
    }

    internal fun saveList(context: Context, appWidgetId: Int, list: WidgetState.Loaded?) {
        val json = list?.let { AppJson.encodeToString(WidgetState.Loaded.serializer(), it) }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("saved_$appWidgetId", json).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .remove("list_$appWidgetId")
            .remove("shown_$appWidgetId")
            .remove("saved_$appWidgetId").apply()
    }
}
