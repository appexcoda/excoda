package app.excoda.data.crop

data class PdfCropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    companion object {
        val FULL = PdfCropRect(0f, 0f, 1f, 1f)

        const val MIN_SIDE = 0.02f

        private const val MIN_SIDE_FLOAT_ERROR = 1e-5f

        fun of(left: Float, top: Float, right: Float, bottom: Float): PdfCropRect? {
            val finite = listOf(left, top, right, bottom).all(Float::isFinite)
            val fitsWidth = left >= 0f && right <= 1f
            val fitsHeight = top >= 0f && bottom <= 1f
            val wide = right - left >= MIN_SIDE - MIN_SIDE_FLOAT_ERROR
            val tall = bottom - top >= MIN_SIDE - MIN_SIDE_FLOAT_ERROR
            val usable = fitsWidth && fitsHeight && wide && tall
            return if (finite && usable) PdfCropRect(left, top, right, bottom) else null
        }

        fun union(a: PdfCropRect, b: PdfCropRect): PdfCropRect = PdfCropRect(
            minOf(a.left, b.left),
            minOf(a.top, b.top),
            maxOf(a.right, b.right),
            maxOf(a.bottom, b.bottom),
        )
    }
}
