package mg.bazary.budget.ui.splash

import android.content.Context
import android.provider.Settings
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import mg.bazary.budget.R

private val SplashGold = Color(0xFFECC641)

/**
 * Splash vidéo plein écran, muet. Se termine à la fin de la vidéo,
 * au premier tap, ou après un délai de secours.
 */
@Composable
fun SplashVideo(onFinished: () -> Unit) {
    val context = LocalContext.current
    val reduceMotion = remember { isReduceMotionEnabled(context) }
    var finished by remember { mutableStateOf(false) }
    var fading by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (fading) 0f else 1f,
        animationSpec = tween(durationMillis = 260),
        label = "splashAlpha",
    )

    fun finish() {
        if (!finished) {
            finished = true
            fading = true
        }
    }

    LaunchedEffect(fading) {
        if (fading) {
            delay(280)
            onFinished()
        }
    }

    if (reduceMotion) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(
                MediaItem.fromUri("android.resource://${context.packageName}/${R.raw.bazary_splash}"),
            )
            volume = 0f
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) finish()
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                finish()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        delay(8_000)
        finish()
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setShutterBackgroundColor(android.graphics.Color.parseColor("#ECC641"))
                this.player = player
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .background(SplashGold)
            .graphicsLayer { this.alpha = alpha }
            .pointerInput(Unit) { detectTapGestures { finish() } },
    )
}

private fun isReduceMotionEnabled(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
} catch (e: Exception) {
    false
}
