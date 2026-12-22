package app.excoda.data.registra

fun registraMimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "musicxml" -> "application/vnd.recordare.musicxml+xml"
    "xml" -> "application/xml"
    "mscz" -> "application/vnd.recordare.musicxml.mscz"
    else -> "application/octet-stream"
}
