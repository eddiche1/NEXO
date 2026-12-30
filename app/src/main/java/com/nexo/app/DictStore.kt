package com.nexo.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Stores the dictionary (JSON) in SharedPreferences. New default words are merged in when the app updates. */
class DictStore(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("nexo_dict", Context.MODE_PRIVATE)

    companion object {
        const val DICT_VERSION = 2
    }

    /** Built-in words: hand-written defaults + the big dictionary shipped in assets. */
    private fun builtIn(): List<Word> {
        val seed = try {
            ctx.assets.open("dict_seed.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            ""
        }
        val extra = DictImport.parse(seed).words
        val have = HashSet<String>()
        val out = ArrayList<Word>()
        for (w in Defaults.list() + extra) {
            if (have.add(Norm.text(w.w) + "|" + w.k)) out.add(w)
        }
        return out
    }

    /** Old defaults that turned out to be dangerous (e.g. the name "علي" as the verb UP). */
    private fun stale(w: Word) = w.k == K.VERB && Norm.text(w.w) == "علي"

    fun load(): List<Word> {
        val raw = sp.getString("words", null)
        val saved = raw?.let { parse(it) }
        if (saved == null) {
            val d = builtIn()
            save(d)
            return d
        }
        if (sp.getInt("ver", 0) < DICT_VERSION) {
            val keep = saved.filterNot { stale(it) }
            val have = keep.map { Norm.text(it.w) + "|" + it.k }.toHashSet()
            val merged = keep + builtIn().filter { (Norm.text(it.w) + "|" + it.k) !in have }
            save(merged)
            return merged
        }
        return saved
    }

    /** Adds words (from pasted text). Returns how many were new + how many lines were skipped. */
    fun importText(text: String): Pair<Int, Int> {
        val r = DictImport.parse(text)
        val cur = load()
        val have = cur.map { Norm.text(it.w) + "|" + it.k }.toHashSet()
        val add = r.words.filter { (Norm.text(it.w) + "|" + it.k) !in have }
        if (add.isNotEmpty()) save(cur + add)
        return add.size to r.skipped
    }

    fun save(list: List<Word>) {
        val arr = JSONArray()
        for (w in list) {
            val o = JSONObject()
            o.put("w", w.w)
            o.put("k", w.k)
            o.put("t", w.t)
            arr.put(o)
        }
        sp.edit().putString("words", arr.toString()).putInt("ver", DICT_VERSION).apply()
    }

    fun reset(): List<Word> {
        val d = builtIn()
        save(d)
        return d
    }

    private fun parse(s: String): List<Word>? = try {
        val arr = JSONArray(s)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Word(o.getString("w"), o.getString("k"), o.getString("t"))
        }
    } catch (e: Exception) {
        null
    }
}
