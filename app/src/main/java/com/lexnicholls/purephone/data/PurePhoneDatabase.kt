package com.lexnicholls.purephone.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [WhitelistEntity::class, BlockedCallEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PurePhoneDatabase : RoomDatabase() {

    abstract fun whitelistDao(): WhitelistDao
    abstract fun blockedCallDao(): BlockedCallDao

    companion object {
        @Volatile
        private var INSTANCE: PurePhoneDatabase? = null

        fun getInstance(context: Context): PurePhoneDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PurePhoneDatabase::class.java,
                    "purephone_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
