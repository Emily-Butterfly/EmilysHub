package de.emilyshub.ui.warum

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.emilyshub.R
import de.emilyshub.warum.Reasons
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * The Gründe of Mein Warum as a calm slideshow (SPEC.md §18; #176): one after the other, as large as when one is opened,
 * in the board's order and round again, fading into the next every [SLIDE_MILLIS]. Tapping pauses and resumes it, swiping
 * leafs through, back ends it. No buttons show but briefly after a tap; the screen stays on while it runs. With the
 * phone's animations removed, the next comes without a fade. Nothing keeps that it ran.
 */
@Composable
fun SlideshowScreen(reasons: Reasons, onBack: () -> Unit) {
    val board by remember(reasons) { reasons.board() }.collectAsState(initial = null)
    val shown = board ?: return
    LaunchedEffect(shown.isEmpty()) { if (shown.isEmpty()) onBack() }
    if (shown.isEmpty()) return
    KeepScreenOn()
    val still = withoutAnimations()
    // Round and round: far enough from both ends that no one gets to them, starting at the first reason.
    val pager = rememberPagerState(initialPage = remember { ROUNDS / 2 - (ROUNDS / 2) % shown.size }) { ROUNDS }
    var paused by rememberSaveable { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var controls by remember { mutableStateOf(false) }

    LaunchedEffect(pager.settledPage, paused) {
        // One reason alone stays, rather than fading into itself.
        if (paused || shown.size < 2) return@LaunchedEffect
        delay(SLIDE_MILLIS)
        val next = pager.currentPage + 1
        if (still) pager.scrollToPage(next) else pager.animateScrollToPage(next, animationSpec = tween(FADE_MILLIS))
    }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        controls = true
        delay(CONTROLS_MILLIS)
        controls = false
    }

    val toggle = stringResource(if (paused) R.string.warum_slideshow_resume else R.string.warum_slideshow_pause)
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // The tap, also for TalkBack, which has no buttons to find.
            .semantics {
                onClick(label = toggle) {
                    paused = !paused
                    taps++
                    true
                }
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    paused = !paused
                    taps++
                }
            },
    ) {
        // The next one laid out already, its photo read, before it fades in.
        HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
            val reason = shown[page % shown.size]
            val place = stringResource(R.string.warum_reason_of, page % shown.size + 1, shown.size)
            Box(Modifier.fillMaxSize().then(if (still) Modifier else Modifier.fading(pager, page))) {
                if (reason.photo == null) Large(reason, place) else LargePhoto(reasons, reason, reason.photo, place, zoomable = false)
            }
        }
        AnimatedVisibility(
            visible = controls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(8.dp)) {
                val ground = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), CircleShape)
                IconButton(onClick = onBack, modifier = ground) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.warum_slideshow_end))
                }
                Box(Modifier.weight(1f))
                IconButton(
                    onClick = {
                        paused = !paused
                        taps++
                    },
                    modifier = ground,
                ) {
                    Icon(
                        if (paused) rememberVectorPainter(Icons.Filled.PlayArrow) else painterResource(R.drawable.ic_pause),
                        contentDescription = stringResource(if (paused) R.string.warum_slideshow_resume else R.string.warum_slideshow_pause),
                    )
                }
            }
        }
    }
}

/** The [page] staying where it is while it fades into the next, instead of sliding. */
private fun Modifier.fading(pager: PagerState, page: Int) = graphicsLayer {
    val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
    // Only the two fading into each other share the screen; the one laid out beforehand stays beside it.
    if (abs(offset) < 1f) {
        translationX = offset * size.width
        alpha = 1f - abs(offset)
    }
}

/** Whether the phone's animations are removed ("Animationen entfernen"): its animator scale is 0. */
@Composable
private fun withoutAnimations(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** Keeps the screen on while the slideshow shows. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** How long each reason shows (SPEC.md §18). */
internal const val SLIDE_MILLIS = 8_000L

/** How long one fades into the next. */
internal const val FADE_MILLIS = 1_200

/** How long the buttons show after a tap. */
private const val CONTROLS_MILLIS = 3_000L

/** As many pages as the slideshow could ever be swiped through, to go round and round. */
private const val ROUNDS = 1_000_000
