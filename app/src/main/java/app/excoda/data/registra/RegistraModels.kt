package app.excoda.data.registra

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RegistraQrData(val url: String, val key: String, val v: Int = 1)

@Serializable
data class SearchResponse(
    val results: List<FileResult>? = null,
    val total: Int = 0,
    val page: Int = 1,
    @SerialName("total_pages") val totalPages: Int = 1,
)

@Serializable
data class FileResult(
    @SerialName("ID") val id: Long,
    @SerialName("FilePath") val filePath: String,
    @SerialName("FileName") val fileName: String,
    @SerialName("FileType") val fileType: String,
    @SerialName("Artist") val artist: String? = null,
    @SerialName("Title") val title: String? = null,
    @SerialName("SubTitle") val subTitle: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("FileHash") val fileHash: String? = null,
    @SerialName("FileSize") val fileSize: Long = 0,
    @SerialName("IndexedAt") val indexedAt: String = "",
    @SerialName("ModifiedAt") val modifiedAt: String = "",
    @SerialName("IsUploaded") val isUploaded: Boolean = false,
)

@Serializable
internal data class ErrorResponse(val error: String)

@Serializable
internal data class ConflictResponse(
    val error: String,
    @SerialName("existing_file") val existingFile: ExistingFileInfo,
)

@Serializable
internal data class ExistingFileInfo(val id: Long, val filename: String)
