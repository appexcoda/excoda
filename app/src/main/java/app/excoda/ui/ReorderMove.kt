package app.excoda.ui

internal fun <T> reorderMove(items: List<T>, fromLazyIndex: Int, toLazyIndex: Int): List<T>? {
    val sourceInRange = fromLazyIndex in items.indices
    val targetInRange = toLazyIndex in 0..items.size
    if (!sourceInRange || !targetInRange) return null
    val target = toLazyIndex.coerceAtMost(items.lastIndex)
    return items.toMutableList().apply { add(target, removeAt(fromLazyIndex)) }
}
