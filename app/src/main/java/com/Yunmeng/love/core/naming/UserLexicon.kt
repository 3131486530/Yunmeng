package com.Yunmeng.love.core.naming

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lexiconDataStore by preferencesDataStore(name = "naming_lexicon")

/** 某个分类的自定义词库：前缀与后缀各自一组。 */
data class LexiconEntry(
    val prefixes: List<String> = emptyList(),
    val suffixes: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = prefixes.isEmpty() && suffixes.isEmpty()
}

/**
 * 用户自定义词库。
 *
 * 每个分类存两条多行文本（前缀、后缀）。填了就**替换**内置词池，留空则继续用内置词库。
 */
class UserLexicon(private val context: Context) {

    val entries: Flow<Map<String, LexiconEntry>> = context.lexiconDataStore.data.map { prefs ->
        val map = mutableMapOf<String, LexiconEntry>()
        prefs.asMap().forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            val name = key.name
            when {
                name.endsWith(PREFIX_SUFFIX) -> {
                    val base = name.removeSuffix(PREFIX_SUFFIX)
                    map[base] = (map[base] ?: LexiconEntry()).copy(prefixes = parse(raw))
                }

                name.endsWith(SUFFIX_SUFFIX) -> {
                    val base = name.removeSuffix(SUFFIX_SUFFIX)
                    map[base] = (map[base] ?: LexiconEntry()).copy(suffixes = parse(raw))
                }
            }
        }
        map
    }

    suspend fun save(key: String, prefixes: String, suffixes: String) {
        context.lexiconDataStore.edit { prefs ->
            writeOrRemove(prefs, key + PREFIX_SUFFIX, prefixes)
            writeOrRemove(prefs, key + SUFFIX_SUFFIX, suffixes)
        }
    }

    private fun writeOrRemove(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: String,
        raw: String,
    ) {
        if (raw.isBlank()) {
            prefs.remove(stringPreferencesKey(key))
        } else {
            prefs[stringPreferencesKey(key)] = raw
        }
    }

    companion object {
        private const val PREFIX_SUFFIX = "|prefix"
        private const val SUFFIX_SUFFIX = "|suffix"

        /** 把多行或逗号分隔的文本拆成词条，去空白、去重。 */
        fun parse(raw: String): List<String> = raw
            .split('\n', '，', ',', '、', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        fun keyOf(category: NameCategory, place: PlaceKind): String =
            if (category == NameCategory.Place) "place_${place.key}" else category.key
    }
}