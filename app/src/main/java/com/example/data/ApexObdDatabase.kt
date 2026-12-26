package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.DEFAULT_VEHICLE_PROFILES
import com.example.domain.model.TripRecord
import com.example.domain.model.VehicleProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val vehicleName: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSec: Int,
    val distanceKm: Double,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Int,
    val maxRpm: Int,
    val maxCoolantC: Int,
    val minVoltage: Double,
    val dtcSnapshotCount: Int,
    val zeroToHundredSec: Float? = null,
    val quarterMileSec: Float? = null,
    val samplesJson: String = "[]"
)

@Entity(tableName = "vehicle_profiles")
data class VehicleProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val yearRange: String,
    val engine: String,
    val protocol: String,
    val protocolCode: String,
    val redlineRpm: Int,
    val shiftLightRpm: Int,
    val maxSpeedKmh: Int,
    val ecmAddress: String,
    val tcmAddress: String,
    val scmAddress: String,
    val isDefault: Boolean
)

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startTimeMs DESC")
    fun observeTrips(): Flow<List<TripEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TripEntity): Long

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface VehicleProfileDao {
    @Query("SELECT * FROM vehicle_profiles ORDER BY isDefault DESC, name ASC")
    fun observeProfiles(): Flow<List<VehicleProfileEntity>>

    @Query("SELECT COUNT(*) FROM vehicle_profiles")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<VehicleProfileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VehicleProfileEntity)
}

@Database(
    entities = [TripEntity::class, VehicleProfileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ApexObdDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun vehicleProfileDao(): VehicleProfileDao

    companion object {
        @Volatile
        private var INSTANCE: ApexObdDatabase? = null

        fun getInstance(context: Context): ApexObdDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexObdDatabase::class.java,
                    "apex_obd_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class AppRepository(db: ApexObdDatabase) {
    private val tripDao = db.tripDao()
    private val profileDao = db.vehicleProfileDao()

    val trips: Flow<List<TripRecord>> = tripDao.observeTrips().map { list ->
        list.map { it.toDomain() }
    }

    val vehicleProfiles: Flow<List<VehicleProfile>> = profileDao.observeProfiles().map { list ->
        if (list.isEmpty()) DEFAULT_VEHICLE_PROFILES else list.map { it.toDomain() }
    }

    suspend fun ensureDefaultProfilesSeeded() {
        if (profileDao.count() == 0) {
            profileDao.insertAll(DEFAULT_VEHICLE_PROFILES.map { it.toEntity() })
        }
    }

    suspend fun saveProfile(profile: VehicleProfile) {
        profileDao.insert(profile.toEntity())
    }

    suspend fun saveTrip(trip: TripRecord): Long = tripDao.insert(trip.toEntity())

    suspend fun deleteTrip(id: Long) = tripDao.deleteById(id)

    private fun TripEntity.toDomain() = TripRecord(
        id = id,
        title = title,
        vehicleName = vehicleName,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        durationSec = durationSec,
        distanceKm = distanceKm,
        avgSpeedKmh = avgSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        maxRpm = maxRpm,
        maxCoolantC = maxCoolantC,
        minVoltage = minVoltage,
        dtcSnapshotCount = dtcSnapshotCount,
        zeroToHundredSec = zeroToHundredSec,
        quarterMileSec = quarterMileSec,
        samplesJson = samplesJson
    )

    private fun TripRecord.toEntity() = TripEntity(
        id = id,
        title = title,
        vehicleName = vehicleName,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        durationSec = durationSec,
        distanceKm = distanceKm,
        avgSpeedKmh = avgSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        maxRpm = maxRpm,
        maxCoolantC = maxCoolantC,
        minVoltage = minVoltage,
        dtcSnapshotCount = dtcSnapshotCount,
        zeroToHundredSec = zeroToHundredSec,
        quarterMileSec = quarterMileSec,
        samplesJson = samplesJson
    )

    private fun VehicleProfileEntity.toDomain() = VehicleProfile(
        id = id,
        name = name,
        yearRange = yearRange,
        engine = engine,
        protocol = protocol,
        protocolCode = protocolCode,
        redlineRpm = redlineRpm,
        shiftLightRpm = shiftLightRpm,
        maxSpeedKmh = maxSpeedKmh,
        ecmAddress = ecmAddress,
        tcmAddress = tcmAddress,
        scmAddress = scmAddress,
        isDefault = isDefault
    )

    private fun VehicleProfile.toEntity() = VehicleProfileEntity(
        id = id,
        name = name,
        yearRange = yearRange,
        engine = engine,
        protocol = protocol,
        protocolCode = protocolCode,
        redlineRpm = redlineRpm,
        shiftLightRpm = shiftLightRpm,
        maxSpeedKmh = maxSpeedKmh,
        ecmAddress = ecmAddress,
        tcmAddress = tcmAddress,
        scmAddress = scmAddress,
        isDefault = isDefault
    )
}
