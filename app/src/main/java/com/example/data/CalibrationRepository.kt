package com.example.data

import com.example.model.CalibrationPreset
import com.example.model.StoredMeasurement
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class CalibrationRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = null
) {
    private fun requireFirestore(): FirebaseFirestore {
        return db ?: throw IllegalStateException("Cloud database is not configured in this build.")
    }

    private fun requireUserId(): String {
        return auth?.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observePresets(userId: String): Flow<List<CalibrationPreset>> = flow {
        val firestore = requireFirestore()
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/presets"
        emitAll(
            firestore.collection("users").document(uid).collection("presets")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CalibrationPreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMeasurements(userId: String): Flow<List<StoredMeasurement>> = flow {
        val firestore = requireFirestore()
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/measurements"
        emitAll(
            firestore.collection("users").document(uid).collection("measurements")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StoredMeasurement::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth?.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePreset(userId: String, preset: CalibrationPreset): Result<Unit> {
        val cleanName = preset.name.trim().take(80).ifBlank { "Custom Car Preset" }
        val cleanGenre = preset.genre.trim().take(40).ifBlank { "Custom" }
        val cleanVehicle = preset.vehicleName.trim().take(80).ifBlank { "Car Cabin" }
        val cleanTarget = preset.targetCurve.trim().take(40).ifBlank { "HARMAN_CAR" }
        var docPath = "users/$userId/presets"
        return try {
            val firestore = requireFirestore()
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed" }
            val collection = firestore.collection("users").document(uid).collection("presets")
            val docRef = if (preset.id.isNotBlank() && preset.id.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$"))) {
                collection.document(preset.id)
            } else {
                collection.document()
            }
            docPath = docRef.path

            val safeGains = preset.eqGains.take(32).map { it.coerceIn(-18.0, 18.0) }
            val safeFreqs = preset.eqFreqs.take(32).map { it.coerceIn(20.0, 22000.0) }
            val safeQs = preset.eqQs.take(32).map { it.coerceIn(0.3, 12.0) }

            val existingDoc = if (preset.id.isNotBlank()) docRef.get().await() else null
            if (existingDoc != null && existingDoc.exists()) {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "genre" to cleanGenre,
                        "vehicleName" to cleanVehicle,
                        "targetCurve" to cleanTarget,
                        "masterGainDb" to preset.masterGainDb.coerceIn(-24.0, 18.0),
                        "speakerCount" to preset.speakerCount.coerceIn(1L, 16L),
                        "subwooferEnabled" to preset.subwooferEnabled,
                        "active" to preset.active,
                        "eqGains" to safeGains,
                        "eqFreqs" to safeFreqs,
                        "eqQs" to safeQs,
                        "timeAlignmentMs" to preset.timeAlignmentMs.entries.take(16).associate { it.key to it.value },
                        "crossover" to preset.crossover.entries.take(16).associate { it.key to it.value },
                        "multiband" to preset.multiband.entries.take(24).associate { it.key to it.value },
                        "saturation" to preset.saturation.entries.take(16).associate { it.key to it.value },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "genre" to cleanGenre,
                        "vehicleName" to cleanVehicle,
                        "targetCurve" to cleanTarget,
                        "masterGainDb" to preset.masterGainDb.coerceIn(-24.0, 18.0),
                        "speakerCount" to preset.speakerCount.coerceIn(1L, 16L),
                        "subwooferEnabled" to preset.subwooferEnabled,
                        "active" to preset.active,
                        "eqGains" to safeGains,
                        "eqFreqs" to safeFreqs,
                        "eqQs" to safeQs,
                        "timeAlignmentMs" to preset.timeAlignmentMs.entries.take(16).associate { it.key to it.value },
                        "crossover" to preset.crossover.entries.take(16).associate { it.key to it.value },
                        "multiband" to preset.multiband.entries.take(24).associate { it.key to it.value },
                        "saturation" to preset.saturation.entries.take(16).associate { it.key to it.value },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setPresetActive(userId: String, presetId: String, active: Boolean): Result<Unit> {
        val docPath = "users/$userId/presets/$presetId"
        return try {
            val firestore = requireFirestore()
            val uid = requireUserId()
            check(uid == userId)
            require(presetId.isNotBlank())
            firestore.collection("users").document(uid).collection("presets").document(presetId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePreset(userId: String, presetId: String): Result<Unit> {
        val docPath = "users/$userId/presets/$presetId"
        return try {
            val firestore = requireFirestore()
            val uid = requireUserId()
            check(uid == userId)
            require(presetId.isNotBlank())
            firestore.collection("users").document(uid).collection("presets").document(presetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMeasurement(userId: String, measurement: StoredMeasurement): Result<String> {
        var docPath = "users/$userId/measurements"
        return try {
            val firestore = requireFirestore()
            val uid = requireUserId()
            check(uid == userId)
            val docRef = firestore.collection("users").document(uid).collection("measurements").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to measurement.title.trim().take(80).ifBlank { "Cabin Sweep" },
                "connectionType" to measurement.connectionType.trim().take(40).ifBlank { "BLUETOOTH_A2DP" },
                "deviceName" to measurement.deviceName.trim().take(100).ifBlank { "Car Head Unit" },
                "detectedSpeakers" to measurement.detectedSpeakers.coerceIn(1L, 16L),
                "subwooferDetected" to measurement.subwooferDetected,
                "noiseFloorDb" to measurement.noiseFloorDb.coerceIn(-120.0, 10.0),
                "peakResonanceHz" to measurement.peakResonanceHz.coerceIn(15.0, 24000.0),
                "thdPercent" to measurement.thdPercent.coerceIn(0.0, 100.0),
                "spectrumDb" to measurement.spectrumDb.take(64),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            measurement.aiSummary?.takeIf { it.isNotBlank() }?.let {
                payload["aiSummary"] = it.take(8000)
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMeasurement(userId: String, measurementId: String): Result<Unit> {
        val docPath = "users/$userId/measurements/$measurementId"
        return try {
            val firestore = requireFirestore()
            val uid = requireUserId()
            check(uid == userId)
            firestore.collection("users").document(uid).collection("measurements").document(measurementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun exportPresetsToBackupJson(presets: List<CalibrationPreset>): String {
        val root = JSONObject()
        root.put("format", "ApexTuneDSP-Backup-v1")
        root.put("exportedAtMillis", System.currentTimeMillis())
        val arr = JSONArray()
        presets.forEach { p ->
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("genre", p.genre)
                put("vehicleName", p.vehicleName)
                put("targetCurve", p.targetCurve)
                put("masterGainDb", p.masterGainDb)
                put("speakerCount", p.speakerCount)
                put("subwooferEnabled", p.subwooferEnabled)
                put("eqGains", JSONArray(p.eqGains))
                put("eqFreqs", JSONArray(p.eqFreqs))
                put("eqQs", JSONArray(p.eqQs))
                put("timeAlignmentMs", JSONObject(p.timeAlignmentMs))
                put("crossover", JSONObject(p.crossover))
                put("multiband", JSONObject(p.multiband))
                put("saturation", JSONObject(p.saturation))
            })
        }
        root.put("presets", arr)
        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): List<CalibrationPreset> {
        val root = JSONObject(rawJson)
        val arr = root.getJSONArray("presets")
        val list = mutableListOf<CalibrationPreset>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val gainsArr = obj.optJSONArray("eqGains")
            val freqsArr = obj.optJSONArray("eqFreqs")
            val qsArr = obj.optJSONArray("eqQs")
            val gains = List(gainsArr?.length() ?: 0) { gainsArr!!.optDouble(it, 0.0) }
            val freqs = List(freqsArr?.length() ?: 0) { freqsArr!!.optDouble(it, 1000.0) }
            val qs = List(qsArr?.length() ?: 0) { qsArr!!.optDouble(it, 1.4) }
            val taObj = obj.optJSONObject("timeAlignmentMs")
            val taMap = mutableMapOf<String, Double>()
            taObj?.keys()?.forEach { k -> taMap[k] = taObj.optDouble(k, 0.0) }
            val xoObj = obj.optJSONObject("crossover")
            val xoMap = mutableMapOf<String, Double>()
            xoObj?.keys()?.forEach { k -> xoMap[k] = xoObj.optDouble(k, 80.0) }
            val mbObj = obj.optJSONObject("multiband")
            val mbMap = mutableMapOf<String, Double>()
            mbObj?.keys()?.forEach { k -> mbMap[k] = mbObj.optDouble(k, 0.0) }
            val satObj = obj.optJSONObject("saturation")
            val satMap = mutableMapOf<String, Any>()
            satObj?.keys()?.forEach { k -> satMap[k] = satObj.opt(k) ?: "" }

            list.add(
                CalibrationPreset(
                    name = obj.optString("name", "Imported Preset"),
                    genre = obj.optString("genre", "Custom"),
                    vehicleName = obj.optString("vehicleName", "Car Cabin"),
                    targetCurve = obj.optString("targetCurve", "HARMAN_CAR"),
                    masterGainDb = obj.optDouble("masterGainDb", 0.0),
                    speakerCount = obj.optLong("speakerCount", 5L),
                    subwooferEnabled = obj.optBoolean("subwooferEnabled", true),
                    active = false,
                    eqGains = gains.ifEmpty { List(10) { 0.0 } },
                    eqFreqs = freqs,
                    eqQs = qs,
                    timeAlignmentMs = taMap,
                    crossover = xoMap,
                    multiband = mbMap,
                    saturation = satMap
                )
            )
        }
        return list
    }
}
