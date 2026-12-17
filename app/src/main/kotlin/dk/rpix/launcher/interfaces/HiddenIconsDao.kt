package dk.rpix.launcher.interfaces

import androidx.room.*
import dk.rpix.launcher.models.HiddenIcon

@Dao
interface HiddenIconsDao {
    @Query("SELECT * FROM hidden_icons")
    fun getHiddenIcons(): List<HiddenIcon>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(hiddenIcon: HiddenIcon): Long

    @Delete
    fun removeHiddenIcons(icons: List<HiddenIcon>)

    @Query("DELETE FROM hidden_icons")
    fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(icons: List<HiddenIcon>)

    @Transaction
    fun replaceAll(icons: List<HiddenIcon>) {
        deleteAll()
        insertAll(icons)
    }
}
