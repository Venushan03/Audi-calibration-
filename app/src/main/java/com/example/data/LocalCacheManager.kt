package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.dspPrefsDataStore by preferencesDataStore(name = "apextune_dsp_prefs")

@Entity(tableName = "cached_sweeps")
data class CachedSweepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val byteSize: Long,
    val filePath: String,
    val timestampMs: Long = System.currentTimeMillis()
)

@Dao
interface SweepCacheDao {
    @Query("SELECT * FROM cached_sweeps ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<CachedSweepEntity>>

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM cached_sweeps")
    fun observeTotalBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CachedSweepEntity)

    @Query("DELETE FROM cached_sweeps")
    suspend fun clearAll()

    @Query("SELECT * FROM cached_sweeps ORDER BY timestampMs ASC LIMIT :count")
    suspend fun oldest(count: Int): List<CachedSweepEntity>

    @Query("DELETE FROM cached_sweeps WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(entities = [CachedSweepEntity::class], version = 1, exportSchema = false)
abstract class ApexCacheDatabase : RoomDatabase() {
    abstract fun sweepCacheDao(): SweepCacheDao
}

data class EngineSettings(
    val darkTheme: Boolean = true,
    val bufferSizeFrames: Int = 128,
    val sampleRateHz: Int = 48000,
    val cacheBudgetMb: Int = 500,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-3.8-flash-lite",
    val aiRequirePermissionBeforeAction: Boolean = true,
    val aiFullAppControlEnabled: Boolean = true
)

class LocalCacheManager(private val context: Context) {
    private val db: ApexCacheDatabase by lazy {
        Room.databaseBuilder(
            context.applicationContext,
            ApexCacheDatabase::class.java,
            "apextune_dsp_cache.db"
        ).build()
    }

    private val cacheFolder: File by lazy {
        File(context.applicationContext.cacheDir, "dsp_impulse_cache").apply {
            if (!exists()) mkdirs()
        }
    }

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val BUFFER_FRAMES = intPreferencesKey("buffer_frames")
        val SAMPLE_RATE = intPreferencesKey("sample_rate")
        val CACHE_BUDGET_MB = intPreferencesKey("cache_budget_mb")
        val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val AI_REQUIRE_PERMISSION = booleanPreferencesKey("ai_require_permission")
        val AI_FULL_APP_CONTROL = booleanPreferencesKey("ai_full_app_control")
        val WORKBENCH_STATE_JSON = stringPreferencesKey("workbench_state_json")
    }

    val workbenchSnapshotJsonFlow: Flow<String?> = context.dspPrefsDataStore.data.map { prefs ->
        prefs[Keys.WORKBENCH_STATE_JSON]
    }

    suspend fun saveWorkbenchSnapshotJson(json: String) {
        context.dspPrefsDataStore.edit { prefs ->
            prefs[Keys.WORKBENCH_STATE_JSON] = json
        }
    }

    val settingsFlow: Flow<EngineSettings> = context.dspPrefsDataStore.data.map { prefs ->
        EngineSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            bufferSizeFrames = prefs[Keys.BUFFER_FRAMES] ?: 128,
            sampleRateHz = prefs[Keys.SAMPLE_RATE] ?: 48000,
            cacheBudgetMb = (prefs[Keys.CACHE_BUDGET_MB] ?: 500).coerceIn(50, 500),
            geminiApiKey = prefs[Keys.GEMINI_API_KEY].orEmpty(),
            geminiModel = prefs[Keys.GEMINI_MODEL]?.takeIf { it.isNotBlank() } ?: "gemini-3.8-flash-lite",
            aiRequirePermissionBeforeAction = prefs[Keys.AI_REQUIRE_PERMISSION] ?: true,
            aiFullAppControlEnabled = prefs[Keys.AI_FULL_APP_CONTROL] ?: true
        )
    }

    val cachedSweepsFlow: Flow<List<CachedSweepEntity>> = db.sweepCacheDao().observeAll()
    val cacheUsedBytesFlow: Flow<Long> = db.sweepCacheDao().observeTotalBytes()

    suspend fun updateDarkTheme(enabled: Boolean) {
        context.dspPrefsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun updateBufferFrames(frames: Int) {
        context.dspPrefsDataStore.edit { it[Keys.BUFFER_FRAMES] = frames.coerceIn(64, 1024) }
    }

    suspend fun updateSampleRate(hz: Int) {
        context.dspPrefsDataStore.edit { it[Keys.SAMPLE_RATE] = hz }
    }

    suspend fun updateCacheBudgetMb(mb: Int) {
        context.dspPrefsDataStore.edit { it[Keys.CACHE_BUDGET_MB] = mb.coerceIn(50, 500) }
    }

    suspend fun updateGeminiConfig(
        apiKey: String,
        model: String,
        requirePermissionBeforeAction: Boolean,
        fullAppControlEnabled: Boolean = true
    ) {
        context.dspPrefsDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY] = apiKey.trim()
            prefs[Keys.GEMINI_MODEL] = model.trim().ifBlank { "gemini-3.8-flash-lite" }
            prefs[Keys.AI_REQUIRE_PERMISSION] = requirePermissionBeforeAction
            prefs[Keys.AI_FULL_APP_CONTROL] = fullAppControlEnabled
        }
    }

    suspend fun clearGeminiApiKey() {
        context.dspPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.GEMINI_API_KEY)
        }
    }

    suspend fun cacheSweepImpulsePayload(
        title: String,
        spectrumDb: List<Float>,
        impulseSamples: List<Float>,
        budgetMb: Int
    ) = withContext(Dispatchers.IO) {
        val fileName = "sweep_${System.currentTimeMillis()}.bin"
        val file = File(cacheFolder, fileName)
        val content = buildString {
            appendLine("# ApexTune DSP Acoustic Impulse & FFT Sweep Cache")
            appendLine("title=$title")
            appendLine("spectrum=${spectrumDb.joinToString(",")}")
            appendLine("impulse=${impulseSamples.joinToString(",")}")
        }
        file.writeText(content)
        val bytes = file.length()
        db.sweepCacheDao().insert(
            CachedSweepEntity(
                title = title,
                byteSize = bytes,
                filePath = file.absolutePath
            )
        )
        enforceBudget(budgetMb)
    }

    private suspend fun enforceBudget(budgetMb: Int) {
        val maxBytes = budgetMb.toLong() * 1024L * 1024L
        var total = cacheFolder.listFiles()?.sumOf { it.length() } ?: 0L
        if (total > maxBytes) {
            val oldest = db.sweepCacheDao().oldest(5)
            for (item in oldest) {
                if (total <= maxBytes) break
                val f = File(item.filePath)
                if (f.exists()) {
                    total -= f.length()
                    f.delete()
                }
                db.sweepCacheDao().deleteById(item.id)
            }
        }
    }

    suspend fun clearAllCache() = withContext(Dispatchers.IO) {
        cacheFolder.listFiles()?.forEach { it.delete() }
        db.sweepCacheDao().clearAll()
    }

    // --- Offline Local Presets Storage (Room) ---
    private val localPresetsDb: ApexLocalPresetsDatabase by lazy {
        Room.databaseBuilder(
            context.applicationContext,
            ApexLocalPresetsDatabase::class.java,
            "apextune_local_presets.db"
        ).build()
    }

    val localPresetsFlow: Flow<List<com.example.model.CalibrationPreset>> =
        localPresetsDb.localPresetDao().observeAll().map { entities ->
            entities.mapNotNull { entity ->
                runCatching { decodeLocalPreset(entity) }.getOrNull()
            }
        }

    suspend fun saveLocalPreset(preset: com.example.model.CalibrationPreset) = withContext(Dispatchers.IO) {
        val docId = preset.id.takeIf { it.startsWith("local_") }
            ?: "local_${System.currentTimeMillis()}"
        val payload = org.json.JSONObject().apply {
            put("name", preset.name)
            put("genre", preset.genre)
            put("vehicleName", preset.vehicleName)
            put("targetCurve", preset.targetCurve)
            put("masterGainDb", preset.masterGainDb)
            put("speakerCount", preset.speakerCount)
            put("subwooferEnabled", preset.subwooferEnabled)
            put("eqGains", org.json.JSONArray(preset.eqGains))
            put("eqFreqs", org.json.JSONArray(preset.eqFreqs))
            put("eqQs", org.json.JSONArray(preset.eqQs))
            put("timeAlignmentMs", org.json.JSONObject(preset.timeAlignmentMs))
            put("crossover", org.json.JSONObject(preset.crossover))
            put("multiband", org.json.JSONObject(preset.multiband))
            put("saturation", org.json.JSONObject(preset.saturation))
        }.toString()
        localPresetsDb.localPresetDao().upsert(
            LocalPresetEntity(
                localId = docId,
                name = preset.name,
                payloadJson = payload,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteLocalPreset(localId: String) = withContext(Dispatchers.IO) {
        localPresetsDb.localPresetDao().deleteById(localId)
    }

    private fun decodeLocalPreset(entity: LocalPresetEntity): com.example.model.CalibrationPreset {
        val obj = org.json.JSONObject(entity.payloadJson)
        val gainsArr = obj.optJSONArray("eqGains")
        val freqsArr = obj.optJSONArray("eqFreqs")
        val qsArr = obj.optJSONArray("eqQs")
        val taObj = obj.optJSONObject("timeAlignmentMs")
        val xoObj = obj.optJSONObject("crossover")
        val mbObj = obj.optJSONObject("multiband")
        val satObj = obj.optJSONObject("saturation")

        val taMap = mutableMapOf<String, Double>()
        taObj?.keys()?.forEach { k -> taMap[k] = taObj.optDouble(k, 0.0) }
        val xoMap = mutableMapOf<String, Double>()
        xoObj?.keys()?.forEach { k -> xoMap[k] = xoObj.optDouble(k, 80.0) }
        val mbMap = mutableMapOf<String, Double>()
        mbObj?.keys()?.forEach { k -> mbMap[k] = mbObj.optDouble(k, 0.0) }
        val satMap = mutableMapOf<String, Any>()
        satObj?.keys()?.forEach { k -> satMap[k] = satObj.opt(k) ?: "" }

        return com.example.model.CalibrationPreset(
            id = entity.localId,
            userId = "local",
            name = obj.optString("name", entity.name),
            genre = obj.optString("genre", "Custom"),
            vehicleName = obj.optString("vehicleName", "Car Cabin"),
            targetCurve = obj.optString("targetCurve", "HARMAN_CAR"),
            masterGainDb = obj.optDouble("masterGainDb", 0.0),
            speakerCount = obj.optLong("speakerCount", 5L),
            subwooferEnabled = obj.optBoolean("subwooferEnabled", true),
            active = false,
            eqGains = List(gainsArr?.length() ?: 0) { gainsArr!!.optDouble(it, 0.0) },
            eqFreqs = List(freqsArr?.length() ?: 0) { freqsArr!!.optDouble(it, 1000.0) },
            eqQs = List(qsArr?.length() ?: 0) { qsArr!!.optDouble(it, 1.4) },
            timeAlignmentMs = taMap,
            crossover = xoMap,
            multiband = mbMap,
            saturation = satMap
        )
    }
}

@Entity(tableName = "local_presets")
data class LocalPresetEntity(
    @PrimaryKey val localId: String,
    val name: String,
    val payloadJson: String,
    val updatedAtMs: Long
)

@Dao
interface LocalPresetDao {
    @Query("SELECT * FROM local_presets ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<LocalPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LocalPresetEntity)

    @Query("DELETE FROM local_presets WHERE localId = :localId")
    suspend fun deleteById(localId: String)
}

@Database(entities = [LocalPresetEntity::class], version = 1, exportSchema = false)
abstract class ApexLocalPresetsDatabase : RoomDatabase() {
    abstract fun localPresetDao(): LocalPresetDao
}
