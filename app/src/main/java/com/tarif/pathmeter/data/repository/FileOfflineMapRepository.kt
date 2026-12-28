package com.tarif.pathmeter.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tarif.pathmeter.core.maps.OfflineMapPackInspector
import com.tarif.pathmeter.core.model.OfflineMapFormat
import com.tarif.pathmeter.core.model.OfflineMapRegionPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

/**
 * Strictly local, zero-permission offline map pack repository backed by app-internal storage
 * (`filesDir/offline_maps/`) and a lightweight JSON registry.
 */
class FileOfflineMapRepository(
    private val context: Context,
    baseDirOverride: File? = null,
) : OfflineMapRepository {

    private val mapsDir: File = (baseDirOverride ?: File(context.filesDir, "offline_maps")).apply {
        if (!exists()) mkdirs()
    }
    private val registryFile: File = File(mapsDir, REGISTRY_FILE_NAME)

    private val _regionPacks = MutableStateFlow<List<OfflineMapRegionPack>>(emptyList())
    override val regionPacks: StateFlow<List<OfflineMapRegionPack>> = _regionPacks.asStateFlow()

    private val _selectedPackId = MutableStateFlow<String?>(null)
    override val selectedPackId: StateFlow<String?> = _selectedPackId.asStateFlow()

    init {
        loadFromDisk()
    }

    override suspend fun importPackFromUri(
        uri: Uri,
        displayNameHint: String,
    ): Result<OfflineMapRegionPack> = withContext(Dispatchers.IO) {
        val resolvedName = queryDisplayName(uri) ?: displayNameHint.ifBlank { "offline_map.mbtiles" }
        val extension = when {
            resolvedName.lowercase(Locale.US).endsWith(".pmtiles") -> "pmtiles"
            else -> "mbtiles"
        }
        val packId = UUID.randomUUID().toString()
        val tempFile = File(mapsDir, "$packId.tmp")
        val targetFile = File(mapsDir, "$packId.$extension")

        try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(
                    IllegalStateException("Unable to open the selected file."),
                )
            stream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(
                    IllegalArgumentException("The selected map pack file is empty."),
                )
            }

            val inspectedResult = OfflineMapPackInspector.inspectFile(tempFile, resolvedName)
            if (inspectedResult.isFailure) {
                tempFile.delete()
                return@withContext Result.failure(
                    inspectedResult.exceptionOrNull()
                        ?: IllegalArgumentException("Unsupported offline map file."),
                )
            }
            val inspected = inspectedResult.getOrThrow()

            val finalFile = if (inspected.format == OfflineMapFormat.PMTILES) {
                File(mapsDir, "$packId.pmtiles")
            } else {
                File(mapsDir, "$packId.mbtiles")
            }
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val pack = OfflineMapRegionPack(
                id = packId,
                name = inspected.name,
                sizeBytes = finalFile.length(),
                downloadedAtMs = System.currentTimeMillis(),
                minLat = inspected.bounds.minLat,
                minLon = inspected.bounds.minLon,
                maxLat = inspected.bounds.maxLat,
                maxLon = inspected.bounds.maxLon,
                filePath = finalFile.absolutePath,
                format = inspected.format,
                minZoom = inspected.minZoom,
                maxZoom = inspected.maxZoom,
                attribution = inspected.attribution,
            )

            val updated = listOf(pack) + _regionPacks.value
            _regionPacks.value = updated
            if (_selectedPackId.value == null) {
                _selectedPackId.value = pack.id
            }
            saveToDisk(updated, _selectedPackId.value)
            Result.success(pack)
        } catch (t: Throwable) {
            tempFile.delete()
            targetFile.delete()
            Result.failure(t)
        }
    }

    override fun selectPack(packId: String?) {
        val validSelection = packId?.takeIf { id -> _regionPacks.value.any { it.id == id } }
        _selectedPackId.value = validSelection
        saveToDisk(_regionPacks.value, validSelection)
    }

    override suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        val current = _regionPacks.value
        val target = current.firstOrNull { it.id == packId } ?: return@withContext
        runCatching { File(target.filePath).delete() }
        val updated = current.filterNot { it.id == packId }
        val nextSelected = if (_selectedPackId.value == packId) {
            updated.firstOrNull()?.id
        } else {
            _selectedPackId.value
        }
        _regionPacks.value = updated
        _selectedPackId.value = nextSelected
        saveToDisk(updated, nextSelected)
    }

    internal fun registerExistingPackForTest(pack: OfflineMapRegionPack) {
        val updated = listOf(pack) + _regionPacks.value.filterNot { it.id == pack.id }
        _regionPacks.value = updated
        if (_selectedPackId.value == null) {
            _selectedPackId.value = pack.id
        }
        saveToDisk(updated, _selectedPackId.value)
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()

    private fun loadFromDisk() {
        if (!registryFile.exists()) return
        runCatching {
            val root = JSONObject(registryFile.readText(Charsets.UTF_8))
            val packsJson = root.optJSONArray("packs") ?: JSONArray()
            val loaded = mutableListOf<OfflineMapRegionPack>()
            for (i in 0 until packsJson.length()) {
                val obj = packsJson.optJSONObject(i) ?: continue
                val filePath = obj.optString("filePath", "")
                if (filePath.isBlank() || !File(filePath).exists()) continue
                val formatId = obj.optString("format", OfflineMapFormat.MBTILES_RASTER.id)
                val format = OfflineMapFormat.entries.firstOrNull { it.id == formatId }
                    ?: OfflineMapFormat.MBTILES_RASTER
                loaded.add(
                    OfflineMapRegionPack(
                        id = obj.getString("id"),
                        name = obj.optString("name", "Offline Map Pack"),
                        sizeBytes = obj.optLong("sizeBytes", File(filePath).length()),
                        downloadedAtMs = obj.optLong("downloadedAtMs", 0L),
                        minLat = obj.optDouble("minLat", -85.0),
                        minLon = obj.optDouble("minLon", -180.0),
                        maxLat = obj.optDouble("maxLat", 85.0),
                        maxLon = obj.optDouble("maxLon", 180.0),
                        filePath = filePath,
                        format = format,
                        minZoom = obj.optInt("minZoom", 0),
                        maxZoom = obj.optInt("maxZoom", 18),
                        attribution = obj.optString("attribution").takeIf { it.isNotBlank() },
                    ),
                )
            }
            _regionPacks.value = loaded
            val storedSelected = root.optString("selectedPackId").takeIf { it.isNotBlank() }
            _selectedPackId.value = storedSelected?.takeIf { id -> loaded.any { it.id == id } }
                ?: loaded.firstOrNull()?.id
        }
    }

    private fun saveToDisk(
        packs: List<OfflineMapRegionPack>,
        selectedId: String?,
    ) {
        runCatching {
            val array = JSONArray()
            packs.forEach { pack ->
                array.put(
                    JSONObject().apply {
                        put("id", pack.id)
                        put("name", pack.name)
                        put("sizeBytes", pack.sizeBytes)
                        put("downloadedAtMs", pack.downloadedAtMs)
                        put("minLat", pack.minLat)
                        put("minLon", pack.minLon)
                        put("maxLat", pack.maxLat)
                        put("maxLon", pack.maxLon)
                        put("filePath", pack.filePath)
                        put("format", pack.format.id)
                        put("minZoom", pack.minZoom)
                        put("maxZoom", pack.maxZoom)
                        pack.attribution?.let { put("attribution", it) }
                    },
                )
            }
            val root = JSONObject().apply {
                put("selectedPackId", selectedId ?: "")
                put("packs", array)
            }
            val tmp = File(mapsDir, "$REGISTRY_FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(registryFile)) {
                tmp.copyTo(registryFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val REGISTRY_FILE_NAME = "packs.json"
    }
}
