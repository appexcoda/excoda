package app.excoda.data.settings

data class LauncherViewportState(
    val selectedTabId: Long? = null,
    val tabRowFirstIndex: Int = 0,
    val tabRowFirstOffset: Int = 0,
)

data class TabViewportState(
    val lastOpenedScoreId: Long? = null,
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
)
