package app.excoda.core.facegestures.calibration

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class GestureCalibrationViewModel @Inject constructor(
    val repository: GestureCalibrationRepository
) : ViewModel()
