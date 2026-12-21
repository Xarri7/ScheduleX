package com.example.schedulex

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.map

private val Context.productDataStore by preferencesDataStore("product")
data class ProductPreferences(
    val group: String = "Моя группа",
    val favorites: Set<String> = emptySet(),
    val accent: Long = 0xFF86DCC0,
    val amoled: Boolean = false,
    val animations: Boolean = true,
    val haptics: Boolean = true
)
class ProductPreferenceStore(private val context: Context) {
    val flow = context.productDataStore.data.map { p -> ProductPreferences(
        p[stringPreferencesKey("group")] ?: "Моя группа",
        p[stringSetPreferencesKey("favorites")] ?: emptySet(),
        p[longPreferencesKey("accent")] ?: 0xFF86DCC0,
        p[booleanPreferencesKey("amoled")] ?: false,
        p[booleanPreferencesKey("animations")] ?: true,
        p[booleanPreferencesKey("haptics")] ?: true
    ) }
    suspend fun save(value: ProductPreferences) {
        context.productDataStore.edit {
            it[stringPreferencesKey("group")] = value.group
            it[stringSetPreferencesKey("favorites")] = value.favorites
            it[longPreferencesKey("accent")] = value.accent
            it[booleanPreferencesKey("amoled")] = value.amoled
            it[booleanPreferencesKey("animations")] = value.animations
            it[booleanPreferencesKey("haptics")] = value.haptics
        }
    }
}
