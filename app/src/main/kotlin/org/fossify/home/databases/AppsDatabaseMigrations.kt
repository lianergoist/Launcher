package org.fossify.home.databases

import androidx.room.migration.Migration

/**
 * Every migration of [AppsDatabase], from version [AppsDatabase.BASE_VERSION] on.
 *
 * Version 5 is the oldest version: the migrations up to it were removed earlier, so this is
 * where the migrations start. For each schema change:
 *
 * 1. raise [AppsDatabase.VERSION] and build, so that Room exports the new schema to app/schemas,
 * 2. add a migration here, e.g. `Migration(5, 6) { db -> db.execSQL("ALTER TABLE ...") }`,
 * 3. run AppsDatabaseMigrationTest, which migrates every exported schema to the current one.
 *
 * Never use fallbackToDestructiveMigration: it would delete the users' home screens.
 */
object AppsDatabaseMigrations {
    val ALL: Array<Migration> = arrayOf()
}
