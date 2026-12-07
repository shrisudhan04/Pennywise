package com.smartexpensetracker.data

import android.content.Context
import androidx.core.content.edit

/**
 * Remembers SMS transactions the user deleted, by SMS hash, so "Scan SMS" does not import
 * them again. "Delete all" clears this list: it is a fresh start, and a rescan may re-import.
 */
object DeletedSmsStore {
    private const val PREFS = "deleted_sms"
    private const val KEY = "hashes"

    fun all(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty()

    fun remember(context: Context, hash: String) {
        if (hash.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Copy: the set returned by getStringSet must not be modified in place.
        val updated = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet().apply { add(hash) }
        prefs.edit { putStringSet(KEY, updated) }
    }

    /** Undo of a delete: the SMS may be imported again. */
    fun forget(context: Context, hashes: Collection<String>) {
        if (hashes.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet().apply { removeAll(hashes.toSet()) }
        prefs.edit { putStringSet(KEY, updated) }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY) }
    }
}
