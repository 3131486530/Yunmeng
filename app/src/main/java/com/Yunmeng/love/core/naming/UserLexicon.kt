package com.Yunmeng.love.core.naming

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lexiconDataStore by preferencesDataStore(name = "naming_lexicon_v2")

/**
 * 词库存储：整张分类表存成一段 JSON。
 *
 * 分类的增删、改名与排序都以这张表的顺序为准；表为空则回落到内置默认表。
 */
class UserLexicon(private val context: Context) {

    private val key = stringPreferencesKey("categories")

    val categories: Flow<List<LexiconCategory>> = context.lexiconDataStore.data.map { prefs ->
        LexiconCatalog.decode(prefs[key])
    }

    suspend fun save(categories: List<LexiconCategory>) {
        context.lexiconDataStore.edit { prefs ->
            prefs[key] = LexiconCatalog.encode(categories)
        }
    }

    suspend fun reset() {
        context.lexiconDataStore.edit { prefs -> prefs.remove(key) }
    }
}