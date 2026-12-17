package org.fossify.home.models

import androidx.room.*
import org.fossify.home.helpers.OWN_USER
import org.fossify.home.helpers.PackageUser
import org.fossify.home.helpers.userSuffix
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.helpers.SORT_BY_TITLE
import org.fossify.commons.helpers.SORT_DESCENDING

// The table is only a cache of the drawer, rebuilt from the installed apps at every start
@Entity(
    tableName = "apps",
    indices = [(Index(value = ["package_name", "activity_name", "user_serial"], unique = true))]
)
data class AppLauncher(
    @PrimaryKey(autoGenerate = true) var id: Long?,
    @ColumnInfo(name = "title") var title: String,
    @ColumnInfo(name = "package_name") var packageName: String,
    @ColumnInfo(name = "activity_name") var activityName: String,   // some apps create multiple icons, this is needed at clicking them
    @ColumnInfo(name = "order") var order: Int,
    @ColumnInfo(name = "thumbnail_color") var thumbnailColor: Int,
    @ColumnInfo(name = "user_serial", defaultValue = "0") var userSerial: Long = OWN_USER,
) : Comparable<AppLauncher> {

    constructor() : this(null, "", "", "", 0, 0, OWN_USER)

    companion object {
        var sorting = 0
    }

    override fun equals(other: Any?) =
        other is AppLauncher && packageName.equals(other.packageName, true) && userSerial == other.userSerial

    override fun hashCode() = super.hashCode()

    fun getBubbleText() = title

    fun getLauncherIdentifier() = "$packageName/$activityName${userSuffix(userSerial)}"

    val packageUser get() = PackageUser(packageName, userSerial)

    override fun compareTo(other: AppLauncher): Int {
        var result = when {
            sorting and SORT_BY_TITLE != 0 -> title.normalizeString().lowercase().compareTo(other.title.normalizeString().lowercase())
            else -> {
                if (order > 0 && other.order == 0) {
                    -1
                } else if (order == 0 && other.order > 0) {
                    1
                } else if (order > 0 && other.order > 0) {
                    order.compareTo(other.order)
                } else {
                    title.lowercase().compareTo(other.title.lowercase())
                }
            }
        }

        if (sorting and SORT_DESCENDING != 0) {
            result *= -1
        }

        return result
    }
}
