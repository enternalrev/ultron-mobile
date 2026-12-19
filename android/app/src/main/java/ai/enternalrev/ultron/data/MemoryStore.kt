package ai.enternalrev.ultron.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Project Cerebro (mobile edition): a local SQLite memory vault. Entries are
 * injected into Ultron's system prompt and searchable with [search].
 */
class MemoryStore(context: Context) : SQLiteOpenHelper(context, "cerebro.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE memories(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "category TEXT NOT NULL, " +
                "key TEXT NOT NULL, " +
                "value TEXT NOT NULL, " +
                "created_at INTEGER NOT NULL)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema v1 — nothing to migrate yet.
    }

    fun remember(category: String, key: String, value: String): MemoryItem {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("category", category.trim().ifBlank { "general" })
            put("key", key.trim().ifBlank { "note" })
            put("value", value.trim())
            put("created_at", now)
        }
        val id = writableDatabase.insert("memories", null, cv)
        return MemoryItem(id, cv.getAsString("category"), cv.getAsString("key"), cv.getAsString("value"), now)
    }

    fun all(limit: Int = 200): List<MemoryItem> {
        val out = mutableListOf<MemoryItem>()
        readableDatabase.rawQuery(
            "SELECT id, category, key, value, created_at FROM memories ORDER BY created_at DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out += MemoryItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        return out
    }

    fun search(query: String, limit: Int = 25): List<MemoryItem> {
        val q = query.trim()
        if (q.isEmpty()) return all(limit)
        val like = "%" + q.replace("%", "\\%").replace("_", "\\_") + "%"
        val out = mutableListOf<MemoryItem>()
        readableDatabase.rawQuery(
            "SELECT id, category, key, value, created_at FROM memories " +
                "WHERE category LIKE ? ESCAPE '\\' OR key LIKE ? ESCAPE '\\' OR value LIKE ? ESCAPE '\\' " +
                "ORDER BY created_at DESC LIMIT ?",
            arrayOf(like, like, like, limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out += MemoryItem(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))
            }
        }
        // Also try each word separately so multi-word questions still find notes.
        if (out.isEmpty() && q.contains(' ')) {
            val seen = mutableSetOf<Long>()
            q.split(' ').filter { it.length >= 3 }.forEach { word ->
                search(word, limit).forEach { if (seen.add(it.id)) out += it }
            }
        }
        return out.take(limit)
    }

    fun delete(id: Long): Boolean =
        writableDatabase.delete("memories", "id = ?", arrayOf(id.toString())) > 0

    fun clear() {
        writableDatabase.delete("memories", null, null)
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM memories", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /** The block injected into the system prompt. */
    fun promptBlock(limit: Int = 40): String {
        val items = all(limit)
        if (items.isEmpty()) return "(empty — the vault holds nothing yet)"
        return items.joinToString("\n") { "- [${it.category}] ${it.key}: ${it.value} (id=${it.id})" }
    }
}
