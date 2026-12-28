package mg.bazary.budget.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import mg.bazary.budget.ai.GroqClient
import java.io.File

private enum class VoiceState { IDLE, LISTENING, RECORDING, PROCESSING }

/** Modes de dictée enregistrés dans AppSettings.voiceInputMode. */
object VoiceInputModes {
    const val AUTO = "AUTO"
    const val SYSTEM = "SYSTEM"
    const val WHISPER = "WHISPER"
}

/**
 * Bouton de dictée hybride :
 * - mode AUTO : reconnaissance vocale Android si disponible, sinon (ou en cas
 *   d'échec) enregistrement local puis transcription Groq Whisper ;
 * - mode SYSTEM : reconnaissance Android uniquement ;
 * - mode WHISPER : Groq Whisper uniquement.
 */
@Composable
fun VoiceInputButton(
    apiKey: String,
    mode: String,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnText by rememberUpdatedState(onText)
    val currentApiKey by rememberUpdatedState(apiKey)
    val currentMode by rememberUpdatedState(mode)

    var state by remember { mutableStateOf(VoiceState.IDLE) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    var startRequest by remember { mutableIntStateOf(0) }
    var fallbackRequest by remember { mutableIntStateOf(0) }

    val systemAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }
    val recognizer = remember(context) {
        if (systemAvailable) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    fun showError(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val listener = remember {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (state == VoiceState.IDLE) return
                val canFallback = currentMode == VoiceInputModes.AUTO && currentApiKey.isNotBlank()
                if (canFallback && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS &&
                    error != SpeechRecognizer.ERROR_CLIENT
                ) {
                    fallbackRequest++
                } else {
                    state = VoiceState.IDLE
                    showError("Dictée indisponible (code $error).")
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                    .trim()
                state = VoiceState.IDLE
                if (text.isNotBlank()) currentOnText(text)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    DisposableEffect(recognizer) {
        onDispose {
            runCatching { recognizer?.destroy() }
            runCatching { recorder?.release() }
        }
    }

    fun beginWhisper() {
        val key = currentApiKey.trim()
        if (key.isBlank() && mg.bazary.budget.BuildConfig.GROQ_PROXY_URL.isBlank()) {
            state = VoiceState.IDLE
            showError("Connecte-toi avec Google pour la dictée Whisper.")
            return
        }
        try {
            val dir = File(context.cacheDir, "voice").apply { mkdirs() }
            val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
            val newRecorder = if (android.os.Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            newRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            newRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            newRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            newRecorder.setAudioSamplingRate(44_100)
            newRecorder.setAudioEncodingBitRate(128_000)
            newRecorder.setOutputFile(file.absolutePath)
            newRecorder.prepare()
            newRecorder.start()
            recorder = newRecorder
            audioFile = file
            state = VoiceState.RECORDING
        } catch (e: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            state = VoiceState.IDLE
            showError("Impossible de démarrer l'enregistrement : ${e.message}")
        }
    }

    fun finishWhisper() {
        val current = recorder ?: run {
            state = VoiceState.IDLE
            return
        }
        val file = audioFile
        recorder = null
        val stopped = runCatching { current.stop() }.isSuccess
        runCatching { current.release() }
        if (!stopped || file == null || !file.exists() || file.length() < 1024L) {
            file?.delete()
            state = VoiceState.IDLE
            showError("Enregistrement trop court.")
            return
        }
        state = VoiceState.PROCESSING
        scope.launch {
            try {
                val text = GroqClient().transcribe(
                    apiKey = currentApiKey.trim(),
                    file = file,
                    mime = "audio/mp4",
                    language = "fr",
                ).trim()
                if (text.isNotBlank()) currentOnText(text) else showError("Transcription vide.")
            } catch (e: Exception) {
                showError("Transcription impossible : ${e.message ?: "erreur réseau"}")
            } finally {
                file.delete()
                state = VoiceState.IDLE
            }
        }
    }

    fun beginRequested() {
        if (state != VoiceState.IDLE) {
            when (state) {
                VoiceState.LISTENING -> {
                    state = VoiceState.PROCESSING
                    runCatching { recognizer?.stopListening() }
                }
                VoiceState.RECORDING -> finishWhisper()
                else -> Unit
            }
            return
        }
        val activeMode = currentMode
        val useSystem = activeMode != VoiceInputModes.WHISPER && systemAvailable && recognizer != null
        if (useSystem) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            try {
                recognizer?.setRecognitionListener(listener)
                state = VoiceState.LISTENING
                recognizer?.startListening(intent)
            } catch (e: Exception) {
                state = VoiceState.IDLE
                if (activeMode == VoiceInputModes.AUTO && currentApiKey.isNotBlank()) {
                    fallbackRequest++
                } else {
                    showError("Dictée système indisponible : ${e.message}")
                }
            }
        } else if (activeMode == VoiceInputModes.SYSTEM) {
            showError("Reconnaissance vocale Android indisponible sur cet appareil.")
        } else {
            beginWhisper()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRequest++
        } else {
            showError("Permission micro refusée.")
        }
    }

    LaunchedEffect(startRequest) {
        if (startRequest > 0) beginRequested()
    }

    LaunchedEffect(fallbackRequest) {
        if (fallbackRequest > 0) {
            state = VoiceState.IDLE
            runCatching { recognizer?.cancel() }
            val mode = currentMode
            if (mode == VoiceInputModes.AUTO && currentApiKey.isNotBlank()) {
                beginWhisper()
            } else {
                showError("Dictée indisponible.")
            }
        }
    }

    IconButton(
        onClick = {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPermission) {
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else if (state == VoiceState.IDLE) {
                startRequest++
            } else {
                beginRequested()
            }
        },
        enabled = enabled && state != VoiceState.PROCESSING,
        modifier = modifier,
    ) {
        when (state) {
            VoiceState.PROCESSING -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            VoiceState.LISTENING, VoiceState.RECORDING -> Icon(
                Icons.Filled.Stop,
                contentDescription = "Arrêter la dictée",
                tint = MaterialTheme.colorScheme.error,
            )
            VoiceState.IDLE -> Icon(
                Icons.Filled.Mic,
                contentDescription = "Dicter",
                tint = if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
