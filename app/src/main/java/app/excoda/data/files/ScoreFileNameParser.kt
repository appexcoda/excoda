package app.excoda.data.files

data class ParsedFileName(val display: String, val extension: String?)

object ScoreFileNameParser {
    fun parse(displayName: String): ParsedFileName {
        val separator = displayName.lastIndexOf('.')
        val type = if (separator > 0) DocumentType.fromExtension(displayName.substring(separator + 1)) else null
        return ParsedFileName(
            display = if (type != null) displayName.substring(0, separator) else displayName,
            extension = type?.extension,
        )
    }
}
