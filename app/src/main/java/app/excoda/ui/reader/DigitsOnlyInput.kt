package app.excoda.ui.reader

import androidx.compose.foundation.text.input.InputTransformation

internal val DigitsOnlyInputTransformation = InputTransformation {
    val text = asCharSequence()
    if (text.any { it !in '0'..'9' }) replace(0, length, text.filter { it in '0'..'9' })
}
