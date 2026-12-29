package com.stash.feature.listening.recap

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Bitmap
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size as CoilSize
import coil3.toBitmap
import com.stash.core.ui.ambient.Ground
import com.stash.core.ui.ambient.brandRoles
import com.stash.core.ui.ambient.PaletteCache
import com.stash.core.ui.ambient.PaletteKind
import com.stash.core.ui.ambient.roles
import com.stash.core.ui.layout.isCut
import com.stash.core.ui.layout.scrollsWhenCut
import com.stash.core.ui.layout.windowShape
import com.stash.core.ui.layout.WindowShape
import com.stash.core.ui.share.ShareImage
import com.stash.core.ui.text.heightForFont
import com.stash.core.ui.theme.LocalStashColors
import com.stash.core.ui.theme.StashDarkColorScheme
import com.stash.core.ui.theme.StashExtendedColorsDark
import com.stash.core.ui.theme.StashTypography
import com.stash.feature.listening.R
import com.stash.feature.listening.listeningWords
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.reflect.KProperty

private const val TAG = "RecapScreen"

/** The Recap story's base colour, under the cover glow. */
private val RecapBase = Color(0xFF07070D)

/** The idle look (neutral grey, D9: purple is gone), for a card without a cover. */
private val BrandColors = brandRoles(Ground.DARK).let { CardColors(accent = it.accent, glow = it.vib, deep = it.dom) }

/** The largest font the story is laid out with: a card can't scroll (a tap or a drag moves the story), so past it its words wouldn't fit. */
private const val STORY_MAX_FONT = 1.3f

/** A press held this long pauses the story. */
private const val HOLD_MS = 220L

/** The quiz moves on this long after it's answered. */
private const val QUIZ_AFTER_ANSWER_MS = 2_600L

/** The buttons' share of the width beside the card, on a phone on its side. */
private const val ACTIONS_SIDE_SHARE = 0.36f

/** A card's most width there: it is drawn for a phone held upright, and its lines are short. */
private val CardMaxWidth = 460.dp

/**
 * The Recap story (DESIGN.md Screen 3, PHASE3-STORY-SPEC): full screen, one card at a time with
 * segmented progress bars; tap the right two thirds for the next card, the left third to go back,
 * press and hold to pause (the music too), swipe down or Back to close. Cards move on by
 * themselves (longer on reveals; the quiz waits for an answer) unless TalkBack or "remove
 * animations" is on. Every card can be shared as a 1080 x 1920 image.
 */
@Composable
fun RecapScreen(
    onClose: () -> Unit,
    /** Settings › Accounts, where Last.fm is connected (a Last.fm recap with no account). */
    onOpenLastFmSettings: () -> Unit = {},
    viewModel: RecapViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val close by rememberUpdatedState {
        viewModel.closeAudio()
        onClose()
    }
    LaunchedEffect(viewModel) {
        launch { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }
        viewModel.closeRequests.collect { onClose() }
    }
    // end() from the close action AND from leaving composition (RecapAudio's contract), but not
    // when the activity is only being recreated (rotation, dark mode): the ViewModel and the story
    // live on, and closing there would leave it silent over the user's music.
    val activity = LocalContext.current.findActivity()
    DisposableEffect(viewModel) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.closeAudio() }
    }
    BackHandler { close() }
    LightStatusBarIcons()

    CompositionLocalProvider(LocalStashColors provides StashExtendedColorsDark) {
        MaterialTheme(colorScheme = StashDarkColorScheme, typography = StashTypography) {
            Box(Modifier.fillMaxSize().background(RecapBase)) {
                when (val s = state) {
                    RecapUiState.Loading -> CircularProgressIndicator(
                        color = RecapInk.tertiary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(28.dp).align(Alignment.Center),
                    )
                    is RecapUiState.Fetching -> FetchingRecap(s, onClose = close)
                    is RecapUiState.Empty -> EmptyRecap(s, onClose = close, onRetry = viewModel::retry, onOpenSettings = onOpenLastFmSettings)
                    // The cards (and the share images drawn from them) speak in the story's voice.
                    is RecapUiState.Ready -> CompositionLocalProvider(LocalRecapVoice provides s.voice, LocalDensity provides storyDensity()) {
                        Story(s, viewModel, onClose = close)
                    }
                }
            }
        }
    }
}

/** The phone's density with its font no larger than [STORY_MAX_FONT], on the phone's own curve (Android scales big texts less). */
@Composable
private fun storyDensity(): Density {
    val density = LocalDensity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(density, context, configuration) {
        if (density.fontScale <= STORY_MAX_FONT) return@remember density
        val capped = Configuration(configuration).apply { fontScale = STORY_MAX_FONT }
        Density(context.createConfigurationContext(capped))
    }
}

/** The story is always dark: light status bar icons while it's open, the app's own after. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun EmptyRecap(s: RecapUiState.Empty, onClose: () -> Unit, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    val words = listeningWords()
    StoryMessage(onClose) {
        Text(s.title?.text(words) ?: words.text(R.string.recap_title_plain), style = RecapType.statement, color = RecapInk.primary)
        Spacer(Modifier.height(10.dp))
        Text(
            words.text(s.message, RecapAvailability.MIN_PLAYS),
            style = RecapType.body,
            color = RecapInk.secondary,
        )
        if (s.canRetry) {
            Spacer(Modifier.height(20.dp))
            GlassPill(words.text(R.string.recap_try_again), null, onClick = onRetry)
        }
        if (s.openSettings) {
            Spacer(Modifier.height(20.dp))
            GlassPill(words.text(R.string.recap_open_settings), null, onClick = onOpenSettings)
        }
    }
}

/** A Last.fm recap reading its scrobbles: the title, a quiet spinner and how far it has got. */
@Composable
private fun FetchingRecap(s: RecapUiState.Fetching, onClose: () -> Unit) {
    val words = listeningWords()
    StoryMessage(onClose) {
        Text(s.title.text(words), style = RecapType.statement, color = RecapInk.primary)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = RecapInk.tertiary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            // Announced as it changes (politely): TalkBack users hear the read progress.
            Text(
                LastFmRecapVoice.progressLine(s.progress, words),
                style = RecapType.body,
                color = RecapInk.secondary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** The story's page while it has no cards: Close, and [content] a little above the middle. It scrolls when it doesn't fit. */
@Composable
private fun StoryMessage(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(28.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_close), tint = RecapInk.primary) }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            Column(Modifier.scrollsWhenCut().fillMaxWidth().heightIn(min = maxHeight)) {
                Spacer(Modifier.weight(1f))
                content()
                Spacer(Modifier.weight(1.4f))
            }
        }
    }
}

/** A card index kept within 0..[last] on every read and write ([index] in [Story]). */
private class CoercedIndex(private val state: MutableState<Int>, private val last: Int) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): Int = state.value.coerceIn(0, last)
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
        state.value = value.coerceIn(0, last)
    }
}

/** A share in progress: the card, its colours and its images, decoded in software. */
private data class ShareJob(val index: Int, val colors: CardColors, val images: Map<String, ImageBitmap>, val quizAnswer: Int?)

@Composable
private fun Story(s: RecapUiState.Ready, viewModel: RecapViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val words = listeningWords()
    val title = s.title.text(words)
    val density = LocalDensity.current
    val muted by viewModel.muted.collectAsStateWithLifecycle()
    val quizAnswer by viewModel.quizAnswer.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val cards = s.cards
    val last = cards.lastIndex

    // Restored after process death the deck may be shorter (a listen deleted): never past its end.
    val savedIndex = rememberSaveable { mutableStateOf(0) }
    val coercedIndex: CoercedIndex = remember(last) { CoercedIndex(savedIndex, last) }
    var index by coercedIndex
    // Bumped when the card showing restarts (back on the first card), so its timer starts over.
    var restartTick by remember { mutableStateOf(0) }
    var held by remember { mutableStateOf(false) }
    var shareJob by remember { mutableStateOf<ShareJob?>(null) }
    var dragY by remember { mutableStateOf(0f) }
    val progress = remember { Animatable(0f) }
    val (autoAdvance, animate) = rememberMotionPrefs()
    val shape = windowShape()
    // One a card, for a window too short for them (see StoryCard).
    val scrolls = remember(cards) { List(cards.size) { ScrollState(0) } }

    // Colours per cover, read once each (PaletteCache), the neutral idle look until (or unless) they load.
    val palettes = remember { mutableStateMapOf<String, CardColors>() }
    LaunchedEffect(cards) {
        cards.mapNotNull { it.tint }.distinct().forEach { model ->
            if (model.key in palettes) return@forEach
            val palette = PaletteCache.load(context, artData(model)) ?: return@forEach
            // A colourless cover (black, white, grey) would dress the card in grey: the idle look instead.
            if (palette.kind == PaletteKind.NEUTRAL) {
                palettes[model.key] = BrandColors
                return@forEach
            }
            val roles = palette.roles(Ground.DARK)
            palettes[model.key] = CardColors(accent = roles.accent, glow = roles.vib, deep = roles.dom)
        }
    }
    fun colorsOf(card: RecapCard) = card.tint?.let { palettes[it.key] } ?: BrandColors
    val current = cards[index]
    val target = colorsOf(current)
    val glow by animateColorAsState(target.glow, tween(900), label = "glow")
    val deep by animateColorAsState(target.deep, tween(900), label = "deep")
    val accent by animateColorAsState(target.accent, tween(700), label = "accent")
    val colors = CardColors(accent, glow, deep)

    // Audio: start once the story shows; each card's song; hold pauses it.
    LaunchedEffect(Unit) { viewModel.startAudio() }
    LaunchedEffect(index) { viewModel.onCard(index) }
    // Off screen (the share sheet, another app) the story waits where it was.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val onScreen = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val paused = held || shareJob != null || !onScreen
    LaunchedEffect(paused) { viewModel.setHeld(paused) }

    fun go(to: Int) {
        val next = to.coerceIn(0, last)
        // Same card (back on the first one): restart its timer through the effect's key, not a
        // snapTo that would cancel the running animation and leave it stalled.
        if (next == index) restartTick++ else index = next
    }

    // The quiz waits for its answer, and a card that has to be scrolled for the tap that leaves it.
    val waits = current is RecapCard.Quiz && quizAnswer == null || scrolls[index].isCut
    // Read through State inside the loop below (a plain value would be the one from when it started).
    val pausedNow = rememberUpdatedState(paused)
    val waitsNow = rememberUpdatedState(waits)
    // The progress bar of the card showing: runs while not held, moves on at the end.
    LaunchedEffect(index, restartTick) {
        progress.snapTo(0f)
        snapshotFlow { Triple(pausedNow.value, autoAdvance, waitsNow.value) }.collectLatest { (p, auto, wait) ->
            if (p || !auto || wait) return@collectLatest
            val card = cards[index]
            val duration = if (card is RecapCard.Quiz) QUIZ_AFTER_ANSWER_MS else RecapDeck.durationMs(card)
            val remaining = ((1f - progress.value) * duration).toLong().coerceAtLeast(1)
            progress.animateTo(1f, tween(remaining.toInt(), easing = LinearEasing))
            if (index < last) index++
        }
    }

    fun share(i: Int) {
        if (shareJob != null) return
        val card = cards[i]
        scope.launch {
            val images = loadShareImages(context, card.images + listOfNotNull(card.tint), hero = card.hero)
            shareJob = ShareJob(i, colorsOf(card), images, quizAnswer)
        }
    }

    val dismissPx = with(density) { 140.dp.toPx() }
    // The cards: taps, holds and the swipe down are read here (buttons inside take theirs first).
    val cardBox: @Composable (Modifier) -> Unit = { modifier ->
        Box(
            modifier
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(words.text(R.string.recap_next_card)) { go(index + 1); true },
                        CustomAccessibilityAction(words.text(R.string.recap_previous_card)) { go(index - 1); true },
                    )
                }
                .pointerInput(cards) {
                    storyGestures(
                        slop = viewConfiguration.touchSlop,
                        onTap = { x -> if (x < size.width / 3f) go(index - 1) else go(index + 1) },
                        onHold = { held = it },
                        onDrag = { dragY = it },
                        onDragEnd = { dy ->
                            if (dy > dismissPx) onClose() else dragY = 0f
                        },
                    )
                },
        ) {
            Crossfade(targetState = index, animationSpec = tween(com.stash.core.ui.theme.StashMotion.SCREEN_SWAP_MS), label = "card") { i ->
                val card = cards[i]
                StoryCard(shape, scrolls[i]) { cardModifier ->
                    RecapCardContent(
                        card = card,
                        title = s.title,
                        colors = if (i == index) colors else colorsOf(card),
                        mode = CardMode(active = i == index, animate = animate),
                        quizAnswer = quizAnswer,
                        onQuizAnswer = { choice ->
                            viewModel.answerQuiz(choice)
                            val q = card as? RecapCard.Quiz
                            haptics.performHapticFeedback(
                                if (q != null && choice == q.correctIndex) HapticFeedbackType.Confirm else HapticFeedbackType.Reject,
                            )
                        },
                        modifier = cardModifier.padding(horizontal = 28.dp),
                    )
                }
            }
        }
    }
    val actions: @Composable (Modifier) -> Unit = { modifier ->
        BottomActions(
            card = current,
            endActions = s.voice.endActions,
            quizAnswer = quizAnswer,
            saved = saved,
            sharing = shareJob != null,
            onShare = { share(index) },
            onSkipQuiz = viewModel::skipQuiz,
            onPlayTop = { viewModel.playTopSongs(words) },
            onSave = { viewModel.saveAsPlaylist(words) },
            modifier = modifier,
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY
                val shrink = (dragY / (size.height.coerceAtLeast(1f))).coerceIn(0f, 0.2f)
                scaleX = 1f - shrink * 0.3f
                scaleY = 1f - shrink * 0.3f
            },
    ) {
        StoryBackground(colors)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            ProgressSegments(count = cards.size, index = index, progress = { progress.value })
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = RecapType.small.copy(fontSize = 14.sp), color = RecapInk.secondary, modifier = Modifier.weight(1f))
                IconButton(onClick = viewModel::toggleMute) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = words.text(if (muted) R.string.recap_music_on else R.string.recap_music_off),
                        tint = RecapInk.primary,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.recap_close), tint = RecapInk.primary)
                }
            }
            if (shape == WindowShape.SIDEWAYS) {
                Row(Modifier.weight(1f)) {
                    cardBox(Modifier.weight(1f).fillMaxHeight())
                    actions(Modifier.fillMaxWidth(ACTIONS_SIDE_SHARE).align(Alignment.CenterVertically))
                }
            } else {
                cardBox(Modifier.weight(1f).fillMaxWidth())
                actions(Modifier)
            }
        }
    }

    shareJob?.let { job ->
        ShareCapture(job = job, card = cards[job.index], title = s.title) { bitmap ->
            scope.launch {
                try {
                    if (bitmap != null) {
                        val file = "${s.voice.filePrefix} $title ${words.text(shareStem(cards[job.index]))}"
                        ShareImage.share(context, bitmap, file, words.text(R.string.recap_share_title))
                    } else {
                        Toast.makeText(context, words.text(R.string.recap_share_image_failed), Toast.LENGTH_SHORT).show()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "share failed", e)
                    Toast.makeText(context, words.text(R.string.recap_share_failed), Toast.LENGTH_SHORT).show()
                } finally {
                    // Written to the PNG (or failed): the 1080x1920 bitmap isn't needed any more.
                    bitmap?.recycle()
                    shareJob = null
                }
            }
        }
    }
}

/**
 * A card in the story's middle. The cards are drawn for the height of a phone held upright; with it on its side one that
 * doesn't fit keeps its own height and scrolls, and none runs the whole width of the screen.
 */
@Composable
private fun StoryCard(shape: WindowShape, scroll: ScrollState, card: @Composable (Modifier) -> Unit) {
    if (shape == WindowShape.TALL) {
        card(Modifier)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        card(Modifier.widthIn(max = CardMaxWidth).scrollsWhenCut(scroll).heightIn(min = maxHeight))
    }
}

/** The file name's tail for a card's share image. */
@StringRes
private fun shareStem(card: RecapCard): Int = when (card) {
    is RecapCard.Intro -> R.string.recap_file_intro
    is RecapCard.Minutes -> R.string.recap_file_time
    is RecapCard.Genres -> R.string.recap_file_genres
    is RecapCard.TopArtist -> R.string.recap_file_top_artist
    is RecapCard.TopArtists -> R.string.recap_file_top_artists
    is RecapCard.Quiz -> R.string.recap_file_quiz
    is RecapCard.TopSong -> R.string.recap_file_top_song
    is RecapCard.TopSongs -> R.string.recap_file_top_songs
    is RecapCard.OnRepeat -> R.string.recap_file_on_repeat
    is RecapCard.Clock -> R.string.recap_file_clock
    is RecapCard.Streak -> R.string.recap_file_streak
    is RecapCard.Discoveries -> R.string.recap_file_new_to_you
    is RecapCard.Summary -> R.string.recap_file_summary
}

/** Auto-advance and count-ups, off with TalkBack (touch exploration) or "remove animations". */
@Composable
private fun rememberMotionPrefs(): Pair<Boolean, Boolean> {
    val context = LocalContext.current
    return remember(context) {
        val talkBack = context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        val animationsOff = runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        val on = !talkBack && !animationsOff
        on to on
    }
}

/**
 * The story's gestures, in one pointer loop so they never fight: a quick tap ([onTap] with its x),
 * a press held [HOLD_MS] or longer ([onHold] true, then false on release) and a downward drag
 * ([onDrag] with the distance, [onDragEnd] on release). A press a button inside took is ignored.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.storyGestures(
    slop: Float,
    onTap: (Float) -> Unit,
    onHold: (Boolean) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        var holding = false
        var dragging = false
        var total = Offset.Zero
        var lastTime = down.uptimeMillis
        while (true) {
            // A finger held still still sends small moves: the hold is timed from the press, not
            // from the last event.
            val wait = (HOLD_MS - (lastTime - down.uptimeMillis)).coerceAtLeast(1)
            val event = if (holding || dragging) awaitPointerEvent() else withTimeoutOrNull(wait) { awaitPointerEvent() }
            if (event == null) {
                holding = true
                onHold(true)
                continue
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            lastTime = change.uptimeMillis
            if (!holding && !dragging && change.pressed && lastTime - down.uptimeMillis >= HOLD_MS &&
                abs(total.x) < slop && abs(total.y) < slop
            ) {
                holding = true
                onHold(true)
            }
            if (change.isConsumed && !dragging) {
                if (holding) onHold(false)
                break
            }
            total += change.positionChange()
            if (!dragging && total.y > slop && abs(total.y) > abs(total.x)) {
                dragging = true
                // The story (and its song) waits while it's being dragged down.
                if (!holding) {
                    holding = true
                    onHold(true)
                }
            }
            if (dragging) {
                onDrag(total.y.coerceAtLeast(0f))
                change.consume()
            }
            if (!change.pressed) {
                when {
                    dragging -> {
                        onHold(false)
                        onDragEnd(total.y)
                    }
                    holding -> onHold(false)
                    abs(total.x) < slop && abs(total.y) < slop -> onTap(change.position.x)
                }
                break
            }
        }
    }
}

/** The ground: near-black with the card's cover colours glowing from the top and bottom corners. */
@Composable
private fun StoryBackground(colors: CardColors) {
    Canvas(Modifier.fillMaxSize()) { drawStoryBackground(colors) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStoryBackground(colors: CardColors) {
    drawRect(RecapBase)
    drawRect(
        Brush.radialGradient(
            colors = listOf(colors.glow.copy(alpha = 0.62f), colors.glow.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(size.width * 0.15f, size.height * 0.02f),
            radius = size.height * 0.62f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            colors = listOf(colors.deep.copy(alpha = 0.50f), Color.Transparent),
            center = Offset(size.width * 0.95f, size.height * 0.98f),
            radius = size.height * 0.55f,
        ),
    )
    // A soft veil so white text holds on the brightest covers.
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.32f))))
}

/** One thin bar per card: past cards full, the current one filling, the rest empty. */
@Composable
private fun ProgressSegments(count: Int, index: Int, progress: () -> Float) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)
            .height(3.dp),
    ) {
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (count - 1)) / count
        val r = CornerRadius(size.height / 2, size.height / 2)
        val p = progress()
        for (i in 0 until count) {
            val x = i * (w + gap)
            drawRoundRect(Color.White.copy(alpha = 0.24f), topLeft = Offset(x, 0f), size = Size(w, size.height), cornerRadius = r)
            val fill = when {
                i < index -> 1f
                i == index -> p
                else -> 0f
            }
            if (fill > 0f) drawRoundRect(Color.White, topLeft = Offset(x, 0f), size = Size(w * fill, size.height), cornerRadius = r)
        }
    }
}

/** Under the card, or beside it on a phone on its side: Share (Skip on an unanswered quiz); with the summary, the end actions. */
@Composable
private fun BottomActions(
    card: RecapCard,
    endActions: Boolean,
    quizAnswer: Int?,
    saved: Boolean,
    sharing: Boolean,
    onShare: () -> Unit,
    onSkipQuiz: () -> Unit,
    onPlayTop: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summaryActions = card is RecapCard.Summary && endActions
    Box(modifier.fillMaxWidth().heightIn(min = if (summaryActions) 132.dp else 76.dp).padding(horizontal = 24.dp, vertical = 12.dp)) {
        when {
            card is RecapCard.Quiz && quizAnswer == null ->
                GlassPill(stringResource(R.string.recap_skip), null, onClick = onSkipQuiz, modifier = Modifier.align(Alignment.Center))
            // A Last.fm recap's summary has Share only (its songs may not be in the library).
            summaryActions -> Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    onClick = onPlayTop,
                    shape = RoundedCornerShape(24.dp),
                    color = RecapInk.primary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = RecapBase, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.recap_play_top), style = RecapType.name.copy(fontSize = 16.sp), color = RecapBase, textAlign = TextAlign.Center)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassPill(
                        stringResource(if (saved) R.string.recap_saved else R.string.recap_save),
                        if (saved) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd,
                        onClick = onSave,
                        modifier = Modifier.weight(1f),
                    )
                    GlassPill(stringResource(R.string.recap_share), Icons.Rounded.IosShare, onClick = onShare, enabled = !sharing, modifier = Modifier.weight(1f))
                }
            }
            else -> GlassPill(stringResource(R.string.recap_share), Icons.Rounded.IosShare, onClick = onShare, enabled = !sharing, modifier = Modifier.align(Alignment.Center))
        }
    }
}

@Composable
private fun GlassPill(label: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(24.dp),
        color = RecapInk.glass,
        border = BorderStroke(1.dp, RecapInk.glassBorder),
        modifier = modifier.heightForFont(44.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = RecapInk.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = RecapType.name.copy(fontSize = 14.sp), color = RecapInk.primary, textAlign = TextAlign.Center)
        }
    }
}

// ── Share images ────────────────────────────────────────────────────────────

/** Share image size and safe zones, in pixels (DESIGN.md: top 250, bottom 340, sides 65). */
internal object ShareSpec {
    const val WIDTH = 1080
    const val HEIGHT = 1920
    const val SAFE_TOP = 250
    const val SAFE_BOTTOM = 340
    const val SAFE_SIDES = 65

    /**
     * Drawn at 2.5 px per dp, so the card's dp layout is 432 x 768 whatever the phone: its safe
     * area (about 380 x 530 dp) holds every card at the sizes it has on screen.
     */
    const val DENSITY = 2.5f
}

/**
 * Draws [card] off screen at exactly 1080 x 1920 (no chrome; safe zones kept; [title]'s footer
 * "Aincrad Music · October 2026" or "Aincrad Music · Last.fm · October 2026"), records it into a graphics layer and hands back a software bitmap
 * (null on failure). Images come preloaded in [job] (Coil hardware bitmaps can't be read back).
 */
@Composable
private fun ShareCapture(job: ShareJob, card: RecapCard, title: RecapTitle, onDone: (Bitmap?) -> Unit) {
    val layer = rememberGraphicsLayer()
    val done by rememberUpdatedState(onDone)
    Box(
        Modifier
            .layout { measurable, _ ->
                val p = measurable.measure(Constraints.fixed(ShareSpec.WIDTH, ShareSpec.HEIGHT))
                layout(p.width, p.height) { p.place(0, 0) }
            }
            .drawWithContent {
                layer.record(size = IntSize(ShareSpec.WIDTH, ShareSpec.HEIGHT)) { this@drawWithContent.drawContent() }
                // Not drawn on screen: only recorded.
            },
    ) {
        CompositionLocalProvider(
            LocalDensity provides Density(ShareSpec.DENSITY, 1f),
            LocalShareImages provides job.images,
        ) {
            ShareCard(card, title, job.colors, job.quizAnswer)
        }
    }
    LaunchedEffect(job) {
        val bitmap = try {
            // Two frames: composed and laid out, then drawn (recorded).
            withFrameNanos { }
            withFrameNanos { }
            val image = layer.toImageBitmap().asAndroidBitmap()
            if (image.config == Bitmap.Config.HARDWARE) {
                image.copy(Bitmap.Config.ARGB_8888, false).also { image.recycle() }
            } else {
                image
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "share capture failed", e)
            null
        }
        done(bitmap)
    }
}

/** The share image's layout: the card in its final state inside the safe zones, the footer at the bottom of them. */
@Composable
private fun ShareCard(card: RecapCard, title: RecapTitle, colors: CardColors, quizAnswer: Int?) {
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize().drawBehind { drawStoryBackground(colors) }) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    start = with(d) { ShareSpec.SAFE_SIDES.toDp() },
                    end = with(d) { ShareSpec.SAFE_SIDES.toDp() },
                    top = with(d) { ShareSpec.SAFE_TOP.toDp() },
                    bottom = with(d) { ShareSpec.SAFE_BOTTOM.toDp() },
                ),
        ) {
            RecapCardContent(
                card = card,
                title = title,
                colors = colors,
                mode = CardMode.Share,
                quizAnswer = quizAnswer,
                onQuizAnswer = {},
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.height(14.dp))
            Text(title.footer(listeningWords()), style = RecapType.small.copy(fontSize = 14.sp), color = RecapInk.secondary)
        }
    }
}

/** Decodes [models] in software (allowHardware(false)) for a share image; missing ones are left out. */
private suspend fun loadShareImages(context: Context, models: List<ArtModel>, hero: ArtModel?): Map<String, ImageBitmap> = coroutineScope {
    (models + listOfNotNull(hero)).distinct().map { model ->
        async {
            try {
                // Decoded at the size drawn: only the card's one big image is large.
                val px = if (model == hero) SHARE_HERO_PX else SHARE_ART_PX
                val request = ImageRequest.Builder(context)
                    .data(artData(model))
                    .size(CoilSize(px, px))
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                (result as? SuccessResult)?.let { model.key to it.image.toBitmap().asImageBitmap() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }.awaitAll().filterNotNull().toMap()
}

/** Decode size of a share image's big image (the #1 cover is ~580 px there). */
private const val SHARE_HERO_PX = 640

/** Decode size of every other image in a share image (covers of 50-80 dp at 2.5 px/dp). */
private const val SHARE_ART_PX = 200
