package app.excoda.data.sync

data class RemoteEntry(val name: String, val isDirectory: Boolean, val size: Long)

object SyncPlanner {
    fun isSkipped(name: String, isDirectory: Boolean): Boolean = name.isEmpty() ||
        (name == DocumentTreeDestination.PART_NAME && !isDirectory) ||
        (name == BACKUP_FOLDER && isDirectory) ||
        (name.endsWith(BACKUP_SUFFIX) && !isDirectory)

    fun needsCopy(remoteSize: Long, localSize: Long?): Boolean = localSize == null || remoteSize != localSize

    private const val BACKUP_FOLDER = ".mscbackup"
    private const val BACKUP_SUFFIX = "~"
}
