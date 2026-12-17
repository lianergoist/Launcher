package dk.rpix.launcher.models

import android.graphics.drawable.Drawable
import androidx.room.*
import dk.rpix.launcher.helpers.OWN_USER
import dk.rpix.launcher.helpers.userSuffix

@Entity(tableName = "hidden_icons", indices = [(Index(value = ["id"], unique = true))])
data class HiddenIcon(
    @PrimaryKey(autoGenerate = true) var id: Long?,
    @ColumnInfo(name = "package_name") var packageName: String,
    @ColumnInfo(name = "activity_name") var activityName: String,
    @ColumnInfo(name = "title") var title: String,

    @Ignore var drawable: Drawable? = null,
    @ColumnInfo(name = "user_serial", defaultValue = "0") var userSerial: Long = OWN_USER,
) {
    constructor() : this(null, "", "", "", null)

    fun getIconIdentifier() = "$packageName/$activityName${userSuffix(userSerial)}"
}
