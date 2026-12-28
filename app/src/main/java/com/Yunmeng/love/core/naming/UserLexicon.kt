package com.Yunmeng.love.core.naming

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lexiconDataStore by preferencesDataStore(name = "naming_lexicon")

/**
 * 用户自定义词库。
 *
 * 每个分类存一条多行文本，生成时追加到该分类的前缀池里。
 * 键的构成：地点类用 `place_<细分>`，其余用大类 key。
 */
class UserLexicon(private val context: Context) {

    val entries: Flow<Map<String, List<String>>> = context.lexiconDataStore.data.map { prefs ->
        prefs.asMap()
            .mapNotNull { (key, value) ->
                val raw = value as? String ?: return@mapNotNull null
                key.name to parse(raw)
            }
            .toMap()
    }

    suspend fun save(key: String, rawText: String) {
        context.lexiconDataStore.edit { prefs ->
            if (rawText.isBlank()) {
                prefs.remove(stringPreferencesKey(key))
            } else {
                prefs[stringPreferencesKey(key)] = rawText
            }
        }
    }

    companion object {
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