package app.excoda.ui

import androidx.camera.core.Camera
import androidx.camera.core.CameraState
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer

internal class CameraFailureObserver(camera: Camera, lifecycleOwner: LifecycleOwner, onCameraError: (String) -> Unit) {

    private val cameraState: LiveData<CameraState> = camera.cameraInfo.cameraState
    private val observer: Observer<CameraState> = Observer { state ->
        state.error?.let { error ->
            cameraState.removeObserver(observer)
            onCameraError("Camera is ${state.type} with error ${error.code}")
        }
    }

    init {
        cameraState.observe(lifecycleOwner, observer)
    }

    fun stop() {
        cameraState.removeObserver(observer)
    }
}
