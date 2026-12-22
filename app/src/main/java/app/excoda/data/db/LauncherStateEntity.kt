package app.excoda.data.db

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "launcher_state")
data class LauncherStateEntity(
    @PrimaryKey val id: Int = SingletonId.VALUE,
    val selectedTabId: Long?,
    val tabRowFirstIndex: Int,
    val tabRowFirstOffset: Int,
)

@Serializable
@Entity(
    tableName = "tab_state",
    foreignKeys = [
        ForeignKey(
            entity = TabEntity::class,
            parentColumns = ["id"],
            childColumns = ["tabId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ScoreEntity::class,
            parentColumns = ["id"],
            childColumns = ["lastOpenedScoreId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("lastOpenedScoreId")],
)
data class TabStateEntity(
    @PrimaryKey val tabId: Long,
    val lastOpenedScoreId: Long?,
    val firstVisibleIndex: Int,
    val firstVisibleOffset: Int,
)
