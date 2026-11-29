package app.mittsu.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mittsu.domain.model.SrsGroup
import app.mittsu.domain.model.SubjectType
import app.mittsu.quiz.PracticeFilters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.practiceStore: DataStore<Preferences> by preferencesDataStore(name = "mittsu_practice")

/** Custom practice choices, remembered between app launches. Stored on this phone only. */
class PracticeFiltersStore(context: Context, scope: CoroutineScope) {
    private val store = context.applicationContext.practiceStore
    val filters = MutableStateFlow(PracticeFilters())

    init {
        scope.launch {
            store.data.first()[KEY]?.let(::decode)?.let { filters.value = it }
            filters.drop(1).collect { f -> store.edit { it[KEY] = encode(f) } }
        }
    }

    @Serializable
    private data class Stored(
        val minLevel: Int, val maxLevel: Int, val types: List<String>, val srsGroups: List<String>, val weakOnly: Boolean, val size: Int,
    )

    companion object {
        private val KEY = stringPreferencesKey("practice_filters")
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(f: PracticeFilters): String = json.encodeToString(
            Stored.serializer(),
            Stored(f.minLevel, f.maxLevel, f.types.map { it.name }, f.srsGroups.map { it.name }, f.weakOnly, f.size),
        )

        /** Null if unreadable. Unknown names are dropped; an empty set falls back to everything. */
        fun decode(raw: String): PracticeFilters? = runCatching {
            val s = json.decodeFromString(Stored.serializer(), raw)
            val types = s.types.mapNotNull { n -> SubjectType.entries.firstOrNull { it.name == n } }.toSet()
            val groups = s.srsGroups.mapNotNull { n -> SrsGroup.entries.firstOrNull { it.name == n } }.toSet()
            val min = s.minLevel.coerceIn(1, 60)
            PracticeFilters(
                minLevel = min,
                maxLevel = s.maxLevel.coerceIn(min, 60),
                types = types.ifEmpty { SubjectType.entries.toSet() },
                srsGroups = groups.ifEmpty { SrsGroup.entries.toSet() },
                weakOnly = s.weakOnly,
                size = s.size.takeIf { it in PracticeFilters.SIZES } ?: PracticeFilters().size,
            )
        }.getOrNull()
    }
}
