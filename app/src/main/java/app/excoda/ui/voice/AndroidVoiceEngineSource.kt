package app.excoda.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class AndroidVoiceEngineSource(private val context: Context) : VoiceEngineSource {

    override fun isSupported(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }

    override fun create(onEvent: (VoiceEngineEvent) -> Unit): VoiceEngine {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) throw UnsupportedOperationException(NO_ON_DEVICE_ENGINE)
        val executor = ContextCompat.getMainExecutor(context)
        return AndroidVoiceEngine(context, SpeechRecognizer.createOnDeviceSpeechRecognizer(context), executor, onEvent)
    }

    private companion object {
        const val NO_ON_DEVICE_ENGINE = "On-device speech recognition needs Android 12"
    }
}

private const val LANGUAGE = "en-US"

private class AndroidVoiceEngine(
    private val context: Context,
    private val recognizer: SpeechRecognizer,
    private val executor: Executor,
    private val emit: (VoiceEngineEvent) -> Unit,
) : VoiceEngine {

    private companion object {
        const val SAMPLE_RATE = 16000
        val SEGMENT_SILENCE: Duration = 200.milliseconds
    }

    private var activeStream: SegmentedAudioStream? = null
    private var lastStream: SegmentedAudioStream? = null
    private var destroyed = false

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onError(error: Int) {
            if (destroyed) return
            stopAudioStream()
            emit(VoiceEngineEvent.Failed(failureOf(error)))
        }

        override fun onResults(results: Bundle?) {
            if (destroyed) return
            emit(VoiceEngineEvent.Heard(transcriptOf(results), final = true))
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (destroyed) return
            emit(VoiceEngineEvent.Heard(transcriptOf(partialResults), final = false))
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (destroyed) return
            emit(VoiceEngineEvent.Segment(transcriptOf(segmentResults)))
        }

        override fun onEndOfSegmentedSession() {
            if (destroyed) return
            stopAudioStream()
            emit(VoiceEngineEvent.Failed(VoiceFailure.Interrupted))
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    override fun prepare() {
        if (destroyed) return
        recognizer.setRecognitionListener(listener)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            emit(VoiceEngineEvent.Ready)
        } else {
            OnDeviceSupport(
                bridge = AndroidOnDeviceSupportBridge(recognizer, baseIntent(), executor),
                isDestroyed = { destroyed },
                emit = emit,
            ).probe()
        }
    }

    override fun start() {
        if (destroyed) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            recognizer.startListening(baseIntent())
            return
        }
        startSegmentedSession()
    }

    override fun cancel() {
        stopAudioStream()
        recognizer.cancel()
    }

    override fun destroy() {
        destroyed = true
        stopAudioStream()
        lastStream = null
        recognizer.destroy()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun startSegmentedSession() {
        stopAudioStream()
        val opener = AndroidSegmentedStreamOpener(context)
        val stream = SegmentedAudioStream(
            opener = opener,
            executor = executor,
            previous = lastStream,
            onOpened = { opened, readEnd ->
                if (!destroyed && activeStream === opened) {
                    val descriptor = (readEnd as AndroidReadEnd).descriptor
                    recognizer.startListening(segmentedIntent(descriptor))
                }
            },
            onOpenFailed = { failed ->
                if (!destroyed && activeStream === failed) {
                    stopAudioStream()
                    emit(VoiceEngineEvent.Failed(VoiceFailure.Unavailable))
                }
            },
            onHeartbeat = { live ->
                if (!destroyed && activeStream === live) emit(VoiceEngineEvent.Heartbeat)
            },
            onStreamFailed = { failed ->
                if (!destroyed && activeStream === failed) {
                    stopAudioStream()
                    emit(VoiceEngineEvent.Failed(VoiceFailure.Interrupted))
                }
            },
        )
        activeStream = stream
        lastStream = stream
        stream.start()
    }

    private fun stopAudioStream() {
        activeStream?.stop()
        activeStream = null
    }

    private fun baseIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun segmentedIntent(readEnd: ParcelFileDescriptor): Intent = baseIntent().apply {
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readEnd)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SAMPLE_RATE)
        putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
        putExtra(
            RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
            SEGMENT_SILENCE.inWholeMilliseconds,
        )
        putExtra(
            RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
            SEGMENT_SILENCE.inWholeMilliseconds,
        )
    }
}

internal interface StreamReadEnd {
    fun close()
}

internal interface OpenedAudioStream {
    val readEnd: StreamReadEnd

    fun startRecording()

    fun read(buffer: ShortArray): Int

    fun write(bytes: ByteArray, total: Int, isActive: () -> Boolean): Boolean

    fun closeWriterAndRecord(closeReadEnd: Boolean)
}

internal interface SegmentedStreamOpener {
    fun open(): OpenedAudioStream
}

internal class AndroidReadEnd(val descriptor: ParcelFileDescriptor) : StreamReadEnd {
    override fun close() {
        runCatching { descriptor.close() }
    }
}

internal class AndroidSegmentedStreamOpener(private val context: Context) : SegmentedStreamOpener {

    private companion object {
        const val SAMPLE_RATE = 16000
        const val RECORD_BUFFERS = 4
    }

    @Suppress("TooGenericExceptionCaught")
    override fun open(): OpenedAudioStream {
        var created: AudioRecord? = null
        var pipes: Array<ParcelFileDescriptor>? = null
        try {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            check(minBuffer > 0) { "AudioRecord.getMinBufferSize failed: $minBuffer" }
            created = openRecord(minBuffer)
            pipes = ParcelFileDescriptor.createPipe()
            return AndroidOpenedAudioStream(created, pipes[0], pipes[1])
        } catch (openFailure: Exception) {
            created?.let { failed -> runCatching { failed.release() } }
            pipes?.forEach { end -> runCatching { end.close() } }
            throw openFailure
        }
    }

    private fun openRecord(minBuffer: Int): AudioRecord {
        val granted = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        check(granted) { "RECORD_AUDIO is not granted" }
        var source = MediaRecorder.AudioSource.VOICE_RECOGNITION
        var created = AudioRecord(
            source,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuffer * RECORD_BUFFERS,
        )
        if (created.state != AudioRecord.STATE_INITIALIZED) {
            created.release()
            source = MediaRecorder.AudioSource.MIC
            created = AudioRecord(
                source,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuffer * RECORD_BUFFERS,
            )
        }
        check(created.state == AudioRecord.STATE_INITIALIZED) { "AudioRecord not initialized state=${created.state}" }
        return created
    }
}

private class AndroidOpenedAudioStream(
    private val record: AudioRecord,
    readDescriptor: ParcelFileDescriptor,
    writeDescriptor: ParcelFileDescriptor,
) : OpenedAudioStream {

    private companion object {
        const val WRITE_POLL_MILLIS = 200
    }

    override val readEnd: StreamReadEnd = AndroidReadEnd(readDescriptor)
    private val out: FileOutputStream = ParcelFileDescriptor.AutoCloseOutputStream(writeDescriptor)
    private val poll = arrayOf(StructPollfd())
    private val writePollMillis = WRITE_POLL_MILLIS

    override fun startRecording() = record.startRecording()

    override fun read(buffer: ShortArray): Int = record.read(buffer, 0, buffer.size)

    override fun write(bytes: ByteArray, total: Int, isActive: () -> Boolean): Boolean {
        var written = 0
        var open = true
        while (open && written < total) {
            open = isActive()
            if (open) {
                poll[0].fd = out.fd
                poll[0].events = OsConstants.POLLOUT.toShort()
                if (Os.poll(poll, writePollMillis) > 0) {
                    val wrote = Os.write(out.fd, bytes, written, total - written)
                    if (wrote <= 0) open = false else written += wrote
                }
            }
        }
        return written >= total
    }

    override fun closeWriterAndRecord(closeReadEnd: Boolean) {
        runCatching { out.close() }
        runCatching { record.stop() }
        runCatching { record.release() }
        if (closeReadEnd) readEnd.close()
    }
}

internal class SegmentedAudioStream(
    private val opener: SegmentedStreamOpener,
    private val executor: Executor,
    private val previous: SegmentedAudioStream? = null,
    private val onOpened: (SegmentedAudioStream, StreamReadEnd) -> Unit,
    private val onOpenFailed: (SegmentedAudioStream) -> Unit,
    private val onHeartbeat: (SegmentedAudioStream) -> Unit,
    private val onStreamFailed: (SegmentedAudioStream) -> Unit,
    private val heartbeatInterval: Duration = HEARTBEAT,
    private val emptyReadPause: Duration = EMPTY_READ_PAUSE,
    private val previousCloseWait: Duration = PREVIOUS_CLOSE_WAIT,
    private val nanoTime: () -> Long = System::nanoTime,
    private val sleep: (Duration) -> Unit = { duration -> Thread.sleep(duration.inWholeMilliseconds) },
) {
    @Volatile
    private var stopped = false

    private val exited = CountDownLatch(1)
    private var ownedReadEnd: StreamReadEnd? = null

    fun start() {
        Thread(::runStream).apply {
            name = THREAD_NAME
            start()
        }
    }

    fun stop() {
        stopped = true
        ownedReadEnd?.let { end ->
            ownedReadEnd = null
            end.close()
        }
    }

    fun awaitExit(timeout: Duration): Boolean = exited.await(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)

    @Suppress("TooGenericExceptionCaught", "ReturnCount")
    private fun runStream() {
        var opened: OpenedAudioStream? = null
        var readEndHandedOff = false
        try {
            previous?.awaitExit(previousCloseWait)
            if (stopped) return
            opened = opener.open()
            if (stopped) return
            opened.startRecording()
            if (stopped) return
            deliverReadEnd(opened.readEnd)
            readEndHandedOff = true
            streamPcm(opened)
        } catch (failure: Exception) {
            if (!stopped) reportFailure(readEndHandedOff, failure)
        } finally {
            opened?.closeWriterAndRecord(closeReadEnd = !readEndHandedOff)
            exited.countDown()
        }
    }

    private fun reportFailure(readEndHandedOff: Boolean, failure: Exception) {
        if (readEndHandedOff) {
            VoiceLog.e(VoiceLog.TAG, "Segmented stream failed", failure)
            executor.execute { if (!stopped) onStreamFailed(this) }
        } else {
            VoiceLog.e(VoiceLog.TAG, "Segmented stream failed to open", failure)
            executor.execute { if (!stopped) onOpenFailed(this) }
        }
    }

    private fun deliverReadEnd(readEnd: StreamReadEnd) {
        executor.execute {
            if (stopped) {
                readEnd.close()
            } else {
                ownedReadEnd = readEnd
                onOpened(this, readEnd)
            }
        }
    }

    private fun streamPcm(opened: OpenedAudioStream) {
        val buffer = ShortArray(CHUNK_SAMPLES)
        val bytes = ByteArray(buffer.size * 2)
        val pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val heartbeatAt = heartbeatInterval.inWholeNanoseconds
        var nextHeartbeat = nanoTime() + heartbeatAt
        while (!stopped) {
            val read = opened.read(buffer)
            if (read < 0) {
                if (!stopped) executor.execute { if (!stopped) onStreamFailed(this) }
                return
            }
            if (read == 0) {
                if (!stopped) sleep(emptyReadPause)
                continue
            }
            if (!writeChunk(opened, pcm, buffer, read)) return
            val now = nanoTime()
            if (now >= nextHeartbeat) {
                nextHeartbeat = now + heartbeatAt
                executor.execute { if (!stopped) onHeartbeat(this) }
            }
        }
    }

    private fun writeChunk(opened: OpenedAudioStream, pcm: ByteBuffer, buffer: ShortArray, read: Int): Boolean {
        pcm.clear()
        for (i in 0 until read) pcm.putShort(buffer[i])
        return opened.write(pcm.array(), read * 2) { !stopped }
    }

    internal companion object {
        const val THREAD_NAME = "voice-audio-stream"
        const val CHUNK_SAMPLES = 320
        val HEARTBEAT: Duration = 3.seconds
        val EMPTY_READ_PAUSE: Duration = 20.milliseconds
        val PREVIOUS_CLOSE_WAIT: Duration = 500.milliseconds
    }
}

internal enum class DownloadFailure {
    CannotListen,
    Other,
}

internal interface OnDeviceSupportBridge {
    fun checkSupport(
        onResult: (installed: List<String>, pending: List<String>, supported: List<String>) -> Unit,
        onError: () -> Unit,
    )

    fun triggerLegacyDownload()

    fun triggerMonitoredDownload(
        onScheduled: () -> Unit,
        onProgress: () -> Unit,
        onSuccess: () -> Unit,
        onError: (DownloadFailure) -> Unit,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class AndroidOnDeviceSupportBridge(
    private val recognizer: SpeechRecognizer,
    private val intent: Intent,
    private val executor: Executor,
) : OnDeviceSupportBridge {

    override fun checkSupport(
        onResult: (installed: List<String>, pending: List<String>, supported: List<String>) -> Unit,
        onError: () -> Unit,
    ) {
        recognizer.checkRecognitionSupport(
            intent,
            executor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(recognitionSupport: RecognitionSupport) = onResult(
                    recognitionSupport.installedOnDeviceLanguages,
                    recognitionSupport.pendingOnDeviceLanguages,
                    recognitionSupport.supportedOnDeviceLanguages,
                )

                override fun onError(error: Int) = onError()
            },
        )
    }

    override fun triggerLegacyDownload() = recognizer.triggerModelDownload(intent)

    override fun triggerMonitoredDownload(
        onScheduled: () -> Unit,
        onProgress: () -> Unit,
        onSuccess: () -> Unit,
        onError: (DownloadFailure) -> Unit,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        recognizer.triggerModelDownload(
            intent,
            executor,
            object : ModelDownloadListener {
                override fun onScheduled() = onScheduled()

                override fun onProgress(completedPercent: Int) = onProgress()

                override fun onSuccess() = onSuccess()

                override fun onError(error: Int) {
                    val failure = if (error == SpeechRecognizer.ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS) {
                        DownloadFailure.CannotListen
                    } else {
                        DownloadFailure.Other
                    }
                    onError(failure)
                }
            },
        )
    }
}

internal class OnDeviceSupport(
    private val bridge: OnDeviceSupportBridge,
    private val isDestroyed: () -> Boolean,
    private val emit: (VoiceEngineEvent) -> Unit,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) {
    fun probe() {
        bridge.checkSupport(
            onResult = { installed, pending, supported ->
                if (isDestroyed()) return@checkSupport
                when {
                    offers(installed) -> emit(VoiceEngineEvent.Ready)
                    offers(pending) -> emit(VoiceEngineEvent.DownloadScheduled)
                    offers(supported) -> download()
                    else -> emit(VoiceEngineEvent.Failed(VoiceFailure.Unavailable))
                }
            },
            onError = {
                if (!isDestroyed()) emit(VoiceEngineEvent.Ready)
            },
        )
    }

    private fun offers(languages: List<String>) = languages.any { it.equals(LANGUAGE, ignoreCase = true) }

    private fun download() {
        if (sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            bridge.triggerLegacyDownload()
            emit(VoiceEngineEvent.DownloadScheduled)
        } else {
            emit(VoiceEngineEvent.DownloadProgress)
            bridge.triggerMonitoredDownload(
                onScheduled = { if (!isDestroyed()) emit(VoiceEngineEvent.DownloadScheduled) },
                onProgress = { if (!isDestroyed()) emit(VoiceEngineEvent.DownloadProgress) },
                onSuccess = { if (!isDestroyed()) emit(VoiceEngineEvent.Ready) },
                onError = { failure ->
                    if (isDestroyed()) return@triggerMonitoredDownload
                    if (failure == DownloadFailure.CannotListen) {
                        bridge.triggerLegacyDownload()
                        emit(VoiceEngineEvent.DownloadScheduled)
                    } else {
                        emit(VoiceEngineEvent.Failed(VoiceFailure.Unavailable))
                    }
                },
            )
        }
    }
}

private fun failureOf(error: Int): VoiceFailure = when (error) {
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> VoiceFailure.NoSpeech

    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceFailure.Permission

    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
    -> VoiceFailure.Unavailable

    else -> VoiceFailure.Interrupted
}

private fun transcriptOf(results: Bundle?): String =
    results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
