package app.excoda.data.files

enum class DocumentType(val extension: String) {
    PDF("pdf"),
    GP("gp"),
    GP3("gp3"),
    GP4("gp4"),
    GP5("gp5"),
    GPX("gpx"),
    MSCZ("mscz"),
    MUSICXML("musicxml"),
    XML("xml"),
    ;

    companion object {
        val supportedExtensions: Set<String> = entries.mapTo(mutableSetOf()) { it.extension }

        fun fromExtension(extension: String?): DocumentType? {
            val normalized = extension?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it.extension == normalized }
        }
    }
}
