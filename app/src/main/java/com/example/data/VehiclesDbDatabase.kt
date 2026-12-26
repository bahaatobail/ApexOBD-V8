package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.domain.model.VehicleProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * Dedicated offline Room database for the VehiclesDB dataset (CC BY 4.0).
 * Stored separately from apex_obd_local.db so user trips and custom profiles are never touched.
 * Every row is keyed on its canonical VehiclesDB `id` (e.g. `car/volkswagen/golf`, `van/ford/transit`).
 */
@Entity(
    tableName = "vehiclesdb_models",
    indices = [
        Index(value = ["makeSlug"]),
        Index(value = ["kind"]),
        Index(value = ["popularityDecile"]),
        Index(value = ["makeName"])
    ]
)
data class CatalogVehicleEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val makeSlug: String,
    val makeName: String,
    val modelSlug: String,
    val modelName: String,
    val bodyTypes: String,
    val yearStart: String,
    val yearEnd: String,
    val aliases: String,
    val formerIds: String,
    val popularityDecile: Int
) {
    fun displayYearRange(): String = when {
        yearStart.isNotBlank() && yearEnd.isNotBlank() -> "$yearStart–$yearEnd"
        yearStart.isNotBlank() -> "$yearStart–Present"
        yearEnd.isNotBlank() -> "Until $yearEnd"
        else -> "OBD-II"
    }

    fun displayBodyType(): String = bodyTypes
        .substringBefore("|")
        .trim()
        .replace('-', ' ')
        .replaceFirstChar { it.uppercase() }
        .ifBlank { if (kind == "van") "Van" else "Car" }

    fun toVehicleProfile(): VehicleProfile {
        val startYr = yearStart.toIntOrNull()
        val endYr = yearEnd.toIntOrNull()
        val isLegacy = (endYr != null && endYr < 2008) || (startYr != null && startYr < 2006 && endYr == null)
        val (protocol, protocolCode) = when {
            makeSlug == "honda" || makeSlug == "acura" ->
                "ISO 15765-4 CAN (29-bit, 500 kbps)" to "ATSP7"
            isLegacy ->
                "Auto Protocol Detect (ATSP0)" to "ATSP0"
            else ->
                "ISO 15765-4 CAN (11-bit, 500 kbps)" to "ATSP6"
        }
        val isVan = kind == "van"
        val redline = if (isVan) 5000 else 6500
        val shift = if (isVan) 4300 else 5800
        val kindLabel = if (isVan) "Van" else "Car"
        val bodyLabel = displayBodyType()
        val engineSummary = if (bodyLabel.equals(kindLabel, ignoreCase = true)) {
            "$kindLabel · $id"
        } else {
            "$bodyLabel · $kindLabel · $id"
        }

        return VehicleProfile(
            id = id,
            name = "$makeName $modelName",
            yearRange = displayYearRange(),
            engine = engineSummary,
            protocol = protocol,
            protocolCode = protocolCode,
            redlineRpm = redline,
            shiftLightRpm = shift,
            maxSpeedKmh = if (isVan) 190 else 220,
            isDefault = id == "car/hyundai/ix35"
        )
    }
}

data class CatalogMakeSummary(
    val makeSlug: String,
    val makeName: String,
    val modelCount: Int
)

@Dao
interface VehiclesDbDao {
    @Query("SELECT COUNT(*) FROM vehiclesdb_models")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM vehiclesdb_models")
    suspend fun totalCount(): Int

    @Query(
        """
        SELECT makeSlug, makeName, COUNT(*) AS modelCount
        FROM vehiclesdb_models
        WHERE (:kind = 'ALL' OR kind = :kind)
        GROUP BY makeSlug, makeName
        ORDER BY makeName COLLATE NOCASE ASC
        """
    )
    fun observeMakes(kind: String): Flow<List<CatalogMakeSummary>>

    @Query(
        """
        SELECT * FROM vehiclesdb_models
        WHERE (:kind = 'ALL' OR kind = :kind)
          AND (:makeSlug IS NULL OR makeSlug = :makeSlug)
          AND (
              :query = ''
              OR modelName LIKE '%' || :query || '%'
              OR makeName LIKE '%' || :query || '%'
              OR id LIKE '%' || :query || '%'
              OR bodyTypes LIKE '%' || :query || '%'
              OR aliases LIKE '%' || :query || '%'
              OR formerIds LIKE '%' || :query || '%'
          )
        ORDER BY popularityDecile ASC, makeName COLLATE NOCASE ASC, modelName COLLATE NOCASE ASC
        LIMIT 250
        """
    )
    fun observeFilteredModels(
        kind: String,
        makeSlug: String?,
        query: String
    ): Flow<List<CatalogVehicleEntity>>

    @Query("DELETE FROM vehiclesdb_models")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CatalogVehicleEntity>)
}

@Database(
    entities = [CatalogVehicleEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VehiclesDbDatabase : RoomDatabase() {
    abstract fun vehiclesDbDao(): VehiclesDbDao

    companion object {
        @Volatile
        private var INSTANCE: VehiclesDbDatabase? = null

        fun getInstance(context: Context): VehiclesDbDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VehiclesDbDatabase::class.java,
                    "vehiclesdb_catalog.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class VehiclesDbRepository(private val context: Context) {
    private val db = VehiclesDbDatabase.getInstance(context)
    private val dao = db.vehiclesDbDao()
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    val totalCount: Flow<Int> = dao.observeTotalCount()

    fun observeMakes(kind: String): Flow<List<CatalogMakeSummary>> = dao.observeMakes(kind)

    fun observeFilteredModels(
        kind: String,
        makeSlug: String?,
        query: String
    ): Flow<List<CatalogVehicleEntity>> = dao.observeFilteredModels(kind, makeSlug, query.trim())

    suspend fun ensureImported() = withContext(Dispatchers.IO) {
        val importedVersion = prefs.getString(KEY_IMPORTED_VERSION, null)
        val existingCount = dao.totalCount()
        if (importedVersion == DATASET_VERSION && existingCount > 0) return@withContext

        _isImporting.value = true
        try {
            val entities = parseCsvAsset()
            if (entities.isNotEmpty()) {
                db.withTransaction {
                    dao.deleteAll()
                    entities.chunked(500).forEach { chunk ->
                        dao.insertAll(chunk)
                    }
                }
                prefs.edit().putString(KEY_IMPORTED_VERSION, DATASET_VERSION).apply()
            }
        } finally {
            _isImporting.value = false
        }
    }

    private fun parseCsvAsset(): List<CatalogVehicleEntity> {
        val result = ArrayList<CatalogVehicleEntity>(7000)
        context.assets.open(ASSET_FILE).use { inputStream ->
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                // Skip header line
                reader.readLine() ?: return emptyList()
                var line = reader.readLine()
                while (line != null) {
                    if (line.isNotBlank()) {
                        val cols = parseCsvLine(line)
                        if (cols.size >= 12) {
                            val id = cols[0].trim()
                            if (id.isNotEmpty()) {
                                result.add(
                                    CatalogVehicleEntity(
                                        id = id,
                                        kind = cols[1].trim(),
                                        makeSlug = cols[2].trim(),
                                        makeName = cols[3].trim(),
                                        modelSlug = cols[4].trim(),
                                        modelName = cols[5].trim(),
                                        bodyTypes = cols[6].trim(),
                                        yearStart = cols[7].trim(),
                                        yearEnd = cols[8].trim(),
                                        aliases = cols[9].trim(),
                                        formerIds = cols[10].trim(),
                                        popularityDecile = cols[11].trim().toIntOrNull() ?: 10
                                    )
                                )
                            }
                        }
                    }
                    line = reader.readLine()
                }
            }
        }
        return result
    }

    /**
     * Minimal RFC-4180 CSV line parser handling quoted fields and escaped double quotes.
     */
    private fun parseCsvLine(line: String): List<String> {
        val out = ArrayList<String>(12)
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    out.add(sb.toString())
                    sb.setLength(0)
                }
                else -> sb.append(ch)
            }
            i++
        }
        out.add(sb.toString())
        return out
    }

    companion object {
        const val DATASET_VERSION = "2026.12.2"
        const val ATTRIBUTION_TEXT = "Vehicle data by VehiclesDB"
        const val ATTRIBUTION_URL = "https://vehiclesdb.com"
        private const val ASSET_FILE = "vehiclesdb_cars_vans.csv"
        private const val PREFS_NAME = "apexobd_vehiclesdb_meta"
        private const val KEY_IMPORTED_VERSION = "imported_dataset_version"
    }
}
