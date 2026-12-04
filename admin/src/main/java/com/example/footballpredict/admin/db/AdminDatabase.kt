package com.example.footballpredict.admin.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AdminUserEntity::class, AdminPredictionEntity::class, AdminMatchResultEntity::class, UsedTopupEntity::class, AdminFixtureEntity::class],
    version = 5,
    exportSchema = false
)
abstract class AdminDatabase : RoomDatabase() {

    abstract fun adminDao(): AdminDao

    companion object {
        @Volatile
        private var INSTANCE: AdminDatabase? = null

        fun getDatabase(context: Context): AdminDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AdminDatabase::class.java,
                    "admin_football_predict_db"
                )
                .fallbackToDestructiveMigration(true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
