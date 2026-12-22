package app.excoda.data.backup

private val APP_VERSION_SHAPE = Regex("""\d+\.\d+\.\d+""")

internal fun readsAsAppVersion(value: String): Boolean = APP_VERSION_SHAPE.matches(value)
