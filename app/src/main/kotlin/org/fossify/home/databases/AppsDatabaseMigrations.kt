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
    /**
     * Widgets get cells of their own in landscape, and remember the orientations they were placed
     * in and removed from. What is stored so far was placed in portrait; landscape starts from it.
     */
    @Suppress("MagicNumber")
    private val MIGRATION_5_6 = Migration(5, 6) { db ->
        listOf("landscape_left", "landscape_top", "landscape_right", "landscape_bottom").forEach {
            db.execSQL("ALTER TABLE `home_screen_grid_items` ADD COLUMN `$it` INTEGER NOT NULL DEFAULT -1")
        }
        db.execSQL("ALTER TABLE `home_screen_grid_items` ADD COLUMN `landscape_page` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `home_screen_grid_items` ADD COLUMN `placed_in` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `home_screen_grid_items` ADD COLUMN `removed_from` INTEGER NOT NULL DEFAULT 0")
    }

    /**
     * Apps, shortcuts and folders get a place of their own in landscape too, in the columns the
     * widgets have; only whether that is in the dock is new. They start from their portrait place.
     */
    @Suppress("MagicNumber")
    private val MIGRATION_6_7 = Migration(6, 7) { db ->
        db.execSQL("ALTER TABLE `home_screen_grid_items` ADD COLUMN `landscape_docked` INTEGER NOT NULL DEFAULT 0")
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_5_6, MIGRATION_6_7)
}
