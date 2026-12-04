package de.mm20.launcher2.database.migrations

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

class Migration_34_35 : Migration(34, 35) {

    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "ALTER TABLE `CustomAttributes` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'user'"
        )
    }
}
