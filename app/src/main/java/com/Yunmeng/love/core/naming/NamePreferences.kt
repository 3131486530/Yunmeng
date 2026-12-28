package com.Yunmeng.love.core.naming

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nameDataStore by preferencesDataStore(name = "name_preferences")

/** 取名面板上一次使用的设置，下次打开直接沿用。 */
data class NameGenSettings(
    val styleKey: String = NameStyle.NearModern.key,
    val surname: String = "",
    val givenLength: Int = 0,
    val genderKey: String = NameGender.Any.key,
    val roleKey: String = NameRole.Any.key,
)

/** 取名偏好读写：与编辑器偏好分开存，互不影响。 */
class NamePreferences(private val context: Context) {

    private object Keys {
        val STYLE = stringPreferencesKey("style")
        val SURNAME = stringPreferencesKey("surname")
        val GIVEN_LENGTH = intPreferencesKey("given_length")
        val GENDER = stringPreferencesKey("gender")
        val ROLE = stringPreferencesKey("role")
    }

    val settings: Flow<NameGenSettings> = context.nameDataStore.data.map { prefs ->
        NameGenSettings(
            styleKey = prefs[Keys.STYLE] ?: NameStyle.NearModern.key,
            surname = prefs[Keys.SURNAME] ?: "",
            givenLength = prefs[Keys.GIVEN_LENGTH] ?: 0,
            genderKey = prefs[Keys.GENDER] ?: NameGender.Any.key,
            roleKey = prefs[Keys.ROLE] ?: NameRole.Any.key,
        )
    }

    suspend fun save(settings: NameGenSettings) {
        context.nameDataStore.edit { prefs ->
            prefs[Keys.STYLE] = settings.styleKey
            prefs[Keys.SURNAME] = settings.surname
            prefs[Keys.GIVEN_LENGTH] = settings.givenLength
            prefs[Keys.GENDER] = settings.genderKey
            prefs[Keys.ROLE] = settings.roleKey
        }
    }
}
