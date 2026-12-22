package app.excoda.ui.reader

interface ReaderNavigator {
    val currentPage: Int
    val pageCount: Int

    suspend fun goToPage(page: Int)

    suspend fun next()

    suspend fun previous()

    suspend fun first()

    suspend fun last()
}
