package com.zombieai.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "zombie_ai")

class LearningRepository(private val context: Context) {
    private val itemsKey = stringPreferencesKey("learning_items")

    val items: Flow<List<LearningItem>> = context.dataStore.data.map { preferences ->
        decodeItems(preferences[itemsKey].orEmpty())
    }

    suspend fun replace(items: List<LearningItem>) {
        context.dataStore.edit { preferences -> preferences[itemsKey] = encodeItems(items) }
    }
}
