package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CatProfile
import com.example.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.guestDataStore by preferencesDataStore(name = "catchup_guest_profile")

class LocalProfileStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val ACTIVE_CAT_ID = stringPreferencesKey("active_cat_id")
        val CATS_JSON = stringPreferencesKey("cats_json")
        val MATCHES_PLAYED = longPreferencesKey("matches_played")
        val WINS = longPreferencesKey("wins")
        val TOTAL_COINS = longPreferencesKey("total_coins")
        val TRAP_KILLS = longPreferencesKey("trap_kills")
        val NEXT_CAT_SEQ = intPreferencesKey("next_cat_seq")
    }

    val guestProfile: Flow<UserProfile> = appContext.guestDataStore.data.map { prefs ->
        UserProfile(
            id = "guest",
            userId = "guest",
            displayName = prefs[Keys.DISPLAY_NAME] ?: "WhiskerGuest",
            matchesPlayed = prefs[Keys.MATCHES_PLAYED] ?: 0L,
            wins = prefs[Keys.WINS] ?: 0L,
            totalCoins = prefs[Keys.TOTAL_COINS] ?: 0L,
            trapKills = prefs[Keys.TRAP_KILLS] ?: 0L,
            activeCatId = prefs[Keys.ACTIVE_CAT_ID] ?: "preset_mochi",
        )
    }

    val guestCats: Flow<List<CatProfile>> = appContext.guestDataStore.data.map { prefs ->
        val raw = prefs[Keys.CATS_JSON]
        if (raw.isNullOrBlank()) {
            listOf(CatProfile.PRESET_CATS.first())
        } else {
            parseCatsJson(raw).ifEmpty { listOf(CatProfile.PRESET_CATS.first()) }
        }
    }

    suspend fun saveCat(cat: CatProfile, activate: Boolean = true): String {
        var assignedId = cat.id.trim()
        appContext.guestDataStore.edit { prefs ->
            val current = parseCatsJson(prefs[Keys.CATS_JSON]).ifEmpty {
                listOf(CatProfile.PRESET_CATS.first())
            }.toMutableList()

            if (assignedId.isBlank()) {
                val seq = (prefs[Keys.NEXT_CAT_SEQ] ?: 1)
                prefs[Keys.NEXT_CAT_SEQ] = seq + 1
                assignedId = "local_cat_$seq"
            }

            val updatedCat = cat.copy(
                id = assignedId,
                name = cat.name.trim().take(30).ifEmpty { "Mochi" },
            )
            val idx = current.indexOfFirst { it.id == assignedId }
            if (idx >= 0) {
                current[idx] = updatedCat
            } else {
                current.add(updatedCat)
            }
            prefs[Keys.CATS_JSON] = encodeCatsJson(current)
            if (activate) {
                prefs[Keys.ACTIVE_CAT_ID] = assignedId
            }
        }
        return assignedId
    }

    suspend fun setActiveCat(catId: String) {
        appContext.guestDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_CAT_ID] = catId
        }
    }

    suspend fun deleteCat(catId: String) {
        appContext.guestDataStore.edit { prefs ->
            val current = parseCatsJson(prefs[Keys.CATS_JSON]).filterNot { it.id == catId }
            val safeList = current.ifEmpty { listOf(CatProfile.PRESET_CATS.first()) }
            prefs[Keys.CATS_JSON] = encodeCatsJson(safeList)
            if (prefs[Keys.ACTIVE_CAT_ID] == catId) {
                prefs[Keys.ACTIVE_CAT_ID] = safeList.first().id
            }
        }
    }

    suspend fun recordMatchOutcome(won: Boolean, coinsEarned: Int, trapKillsEarned: Int) {
        appContext.guestDataStore.edit { prefs ->
            prefs[Keys.MATCHES_PLAYED] = (prefs[Keys.MATCHES_PLAYED] ?: 0L) + 1L
            if (won) {
                prefs[Keys.WINS] = (prefs[Keys.WINS] ?: 0L) + 1L
            }
            prefs[Keys.TOTAL_COINS] = (prefs[Keys.TOTAL_COINS] ?: 0L) + coinsEarned.coerceAtLeast(0).toLong()
            prefs[Keys.TRAP_KILLS] = (prefs[Keys.TRAP_KILLS] ?: 0L) + trapKillsEarned.coerceAtLeast(0).toLong()
        }
    }

    private fun encodeCatsJson(cats: List<CatProfile>): String {
        val arr = JSONArray()
        cats.forEach { cat ->
            arr.put(
                JSONObject().apply {
                    put("id", cat.id)
                    put("compact", cat.serializeCompact())
                }
            )
        }
        return arr.toString()
    }

    private fun parseCatsJson(raw: String?): List<CatProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                CatProfile.deserializeCompact(obj.optString("compact"))
                    .copy(id = obj.optString("id", "local_$i"))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
