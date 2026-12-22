package app.excoda.ui.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch

@Immutable
class GestureToggle internal constructor(val onToggle: () -> Unit, val consentDialog: @Composable () -> Unit)

@Composable
fun rememberGestureToggle(controller: FaceGestureController, onUserToggle: (Boolean) -> Unit): GestureToggle {
    val scope = rememberCoroutineScope()
    val consentVisible = rememberSaveable { mutableStateOf(false) }
    val currentOnUserToggle = rememberUpdatedState(onUserToggle)

    return remember(controller, scope, consentVisible) {
        val onToggle: () -> Unit = {
            scope.launch {
                if (controller.requestToggle() == ToggleOutcome.ConsentRequired) {
                    consentVisible.value = true
                } else {
                    currentOnUserToggle.value(controller.isEnabled.value)
                }
            }
        }

        val consentDialog: @Composable () -> Unit = {
            if (consentVisible.value) {
                GestureConsentDialog(
                    onAccept = {
                        consentVisible.value = false
                        scope.launch {
                            controller.acceptConsentAndEnable()
                            currentOnUserToggle.value(controller.isEnabled.value)
                        }
                    },
                    onDecline = { consentVisible.value = false },
                )
            }
        }

        GestureToggle(onToggle, consentDialog)
    }
}
