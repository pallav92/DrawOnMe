package com.draw.onme.presentation.coloring.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.ui.theme.DrawOnMeTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Coach mark introducing the Number / Free mode switcher.
 *
 * Dims the studio except for the real switcher, and hangs a speech bubble off it with one looping
 * picture per mode, so a child who cannot read yet still sees the difference. The switcher stays
 * live inside the spotlight: touches there go straight through to it, and picking a picture in the
 * bubble moves the switcher below. Back, the scrim, or the button all dismiss.
 *
 * @param visible Whether the coach mark is displayed.
 * @param anchorBounds Bounds of the mode switcher in root coordinates, or null until it is laid
 * out. A lambda so that following the switcher's size animation only re-runs this overlay.
 * @param currentMode The currently selected coloring mode.
 * @param onSelectMode Called when one of the mode pictures is tapped.
 * @param onDismiss Called when the coach mark is dismissed.
 */
@Composable
fun ColoringModeCoachMark(
    visible: Boolean,
    anchorBounds: () -> Rect?,
    currentMode: ColoringMode,
    onSelectMode: (ColoringMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        BackHandler(enabled = visible, onBack = onDismiss)

        var overlayOrigin by remember { mutableStateOf(Offset.Zero) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { overlayOrigin = it.positionInRoot() }
        ) {
            val anchor = anchorBounds()?.translate(-overlayOrigin) ?: return@BoxWithConstraints
            val density = LocalDensity.current
            val isWide = maxWidth > maxHeight

            val spotlight = with(density) { anchor.inflate(SpotlightPadding.toPx()) }

            SpotlightScrim(spotlight = spotlight)
            SpotlightTouchBlockers(
                spotlight = spotlight,
                width = constraints.maxWidth.toFloat(),
                height = constraints.maxHeight.toFloat(),
                onTap = onDismiss
            )

            // On a phone the bubble nearly fills the width, so center it on screen; with room to
            // spare, center it on the switcher instead. Either way the tail points at the switcher.
            val bubbleWidth = minOf(
                if (isWide) BubbleMaxWidthWide else BubbleMaxWidth,
                maxWidth - ScreenMargin * 2
            )
            val anchorCenterX = with(density) { anchor.center.x.toDp() }
            val bubbleCenterX = if (bubbleWidth > maxWidth * 0.7f) maxWidth / 2 else anchorCenterX
            val bubbleX = (bubbleCenterX - bubbleWidth / 2)
                .coerceIn(ScreenMargin, (maxWidth - bubbleWidth - ScreenMargin).coerceAtLeast(ScreenMargin))
            val tailX = anchorCenterX - bubbleX
            val bubbleBottom = with(density) { spotlight.top.toDp() } - BubbleGap
            val topInset = with(density) { WindowInsets.safeDrawing.getTop(density).toDp() }

            Box(
                modifier = Modifier
                    .offset(x = bubbleX)
                    .width(bubbleWidth)
                    .padding(top = topInset + 8.dp)
                    .heightIn(max = (bubbleBottom - topInset - 8.dp).coerceAtLeast(0.dp))
                    .fillMaxHeight()
                    .animateEnterExit(
                        enter = scaleIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            initialScale = 0.8f,
                            transformOrigin = TransformOrigin(tailX / bubbleWidth, 1f)
                        ),
                        exit = scaleOut(
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(tailX / bubbleWidth, 1f)
                        )
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                CoachBubble(
                    tailX = tailX,
                    isWide = isWide,
                    currentMode = currentMode,
                    onSelectMode = onSelectMode,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/** Dim layer with a hole around the switcher and a ring that gently pulses outward. */
@Composable
private fun SpotlightScrim(
    spotlight: Rect,
    modifier: Modifier = Modifier
) {
    val scrimColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.66f)
    val pulse = rememberInfiniteTransition(label = "spotlight").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spotlight_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val radius = SpotlightRadius.toPx()
        val hole = Path().apply {
            addRoundRect(RoundRect(spotlight, CornerRadius(radius)))
        }
        clipPath(hole, ClipOp.Difference) {
            drawRect(scrimColor)
        }

        fun ring(grow: Float, alpha: Float, width: Float) {
            val rect = spotlight.inflate(grow)
            drawRoundRect(
                color = Color.White.copy(alpha = alpha),
                topLeft = rect.topLeft,
                size = rect.size,
                cornerRadius = CornerRadius(radius + grow),
                style = Stroke(width)
            )
        }
        ring(grow = 0f, alpha = 1f, width = 3.dp.toPx())
        ring(grow = 10.dp.toPx() * pulse.value, alpha = 0.7f * (1f - pulse.value), width = 3.dp.toPx())
    }
}

/**
 * Covers everything except [spotlight] with touch targets. Nothing sits over the hole itself, so
 * touches there reach the real switcher underneath.
 */
@Composable
private fun SpotlightTouchBlockers(
    spotlight: Rect,
    width: Float,
    height: Float,
    onTap: () -> Unit
) {
    val currentOnTap by rememberUpdatedState(onTap)
    val density = LocalDensity.current
    val blockers = listOf(
        Rect(0f, 0f, width, spotlight.top),
        Rect(0f, spotlight.bottom, width, height),
        Rect(0f, spotlight.top, spotlight.left, spotlight.bottom),
        Rect(spotlight.right, spotlight.top, width, spotlight.bottom)
    )
    for (rect in blockers) {
        val blockerSize = with(density) {
            rect.width.coerceAtLeast(0f).toDp() to rect.height.coerceAtLeast(0f).toDp()
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(blockerSize.first, blockerSize.second)
                // Not clickable(): the button and Back already cover dismissal for screen readers.
                .pointerInput(Unit) { detectTapGestures { currentOnTap() } }
        )
    }
}

@Composable
private fun CoachBubble(
    tailX: Dp,
    isWide: Boolean,
    currentMode: ColoringMode,
    onSelectMode: (ColoringMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = remember(tailX) { BubbleShape(tailX) },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                paneTitle = "Two ways to color"
                dismiss { onDismiss(); true }
            }
            // Taps on the bubble's own padding must not fall through to the scrim.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val content = Modifier
            .padding(bottom = TailHeight)
            .verticalScroll(rememberScrollState())
            .padding(20.dp)

        if (isWide) {
            Row(
                modifier = content,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CoachHeadline(textAlign = TextAlign.Start)
                    CoachButton(onDismiss)
                }
                ModePictures(currentMode, onSelectMode, Modifier.weight(1.5f))
            }
        } else {
            Column(
                modifier = content,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                CoachHeadline(textAlign = TextAlign.Center)
                ModePictures(currentMode, onSelectMode)
                CoachButton(onDismiss)
            }
        }
    }
}

@Composable
private fun CoachHeadline(textAlign: TextAlign, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Two ways to color",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() }
        )
        Text(
            text = "Switch any time with this button",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CoachButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
    ) {
        Text(
            text = "Let's color!",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
private fun ModePictures(
    currentMode: ColoringMode,
    onSelectMode: (ColoringMode) -> Unit,
    modifier: Modifier = Modifier
) {
    // One clock for both pictures, so they color in step.
    val clock = rememberInfiniteTransition(label = "mode_pictures").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 5200, easing = LinearEasing)),
        label = "mode_pictures_clock"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ColoringMode.entries.forEach { mode ->
            ModePicture(
                mode = mode,
                selected = mode == currentMode,
                clock = clock,
                onClick = { onSelectMode(mode) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun ModePicture(
    mode: ColoringMode,
    selected: Boolean,
    clock: State<Float>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hint = when (mode) {
        ColoringMode.NUMBER -> "Match the numbers"
        ColoringMode.FREE -> "Pick any color"
    }
    val shape = RoundedCornerShape(20.dp)

    Surface(
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .clip(shape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = mode.spokenLabel }
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box {
                ModeIllustration(
                    mode = mode,
                    clock = clock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.2f)
                        .clip(RoundedCornerShape(14.dp))
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = (-4).dp, y = (-4).dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(3.dp)
                    )
                }
            }
            // Large text drops the name below the icon rather than clipping it
            FlowRow(
                itemVerticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Image(
                    painter = painterResource(mode.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
            )
        }
    }
}

/**
 * The same flower in both modes, on white paper: Number Mode fills it by matching the numbered
 * dots, Free Mode gives every petal its own color while a crayon scribbles alongside.
 */
@Composable
private fun ModeIllustration(
    mode: ColoringMode,
    clock: State<Float>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val scribble = remember { PathMeasure().apply { setPath(scribblePath(), false) } }
    Canvas(modifier = modifier) {
        drawRect(Color.White)
        val fit = minOf(size.width / ArtWidth, size.height / ArtHeight)
        translate((size.width - ArtWidth * fit) / 2f, (size.height - ArtHeight * fit) / 2f) {
            scale(fit, pivot = Offset.Zero) {
                drawFlower(mode, clock.value, textMeasurer)
                when (mode) {
                    ColoringMode.NUMBER -> drawNumberedDots(clock.value, textMeasurer)
                    ColoringMode.FREE -> drawCrayonScribble(clock.value, scribble)
                }
            }
        }
    }
}

private fun DrawScope.drawFlower(mode: ColoringMode, t: Float, textMeasurer: TextMeasurer) {
    val outline = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val isNumber = mode == ColoringMode.NUMBER

    fun part(number: Int, fill: Color, step: Int, labelAt: Offset, draw: DrawScope.(Color, Boolean) -> Unit) {
        val amount = paintAmount(t, step)
        draw(Color.White, false)
        draw(fill.copy(alpha = amount), false)
        draw(InkColor, true)
        if (isNumber && amount < 0.5f) drawDigit(textMeasurer, number, labelAt, 10f, InkColor)
    }

    // Stem and leaves
    drawLine(InkColor, Offset(46f, 62f), Offset(46f, 94f), strokeWidth = 3f, cap = StrokeCap.Round)
    val leafColors = if (isNumber) listOf(PaintGreen, PaintGreen) else listOf(PaintGreen, PaintTeal)
    listOf(-1f, 1f).forEachIndexed { index, side ->
        val leaf = Path().apply {
            moveTo(46f, 90f)
            quadraticTo(46f + side * 6f, 70f, 46f + side * 27f, 72f)
            quadraticTo(46f + side * 22f, 91f, 46f, 90f)
            close()
        }
        part(3, leafColors[index], step = 6 + index, labelAt = Offset(46f + side * 16f, 80f)) { color, ink ->
            if (ink) drawPath(leaf, color, style = outline) else drawPath(leaf, color)
        }
    }

    // Petals
    val center = Offset(46f, 38f)
    for (i in 0 until 5) {
        val angle = (-90.0 + 72.0 * i) * PI / 180.0
        val petal = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * 19f
        val fill = if (isNumber) PaintRed else FreePetals[i]
        part(1, fill, step = i, labelAt = center + (petal - center) * 1.1f) { color, ink ->
            if (ink) drawCircle(color, 12.5f, petal, style = outline) else drawCircle(color, 12.5f, petal)
        }
    }

    // Center
    part(2, PaintYellow, step = 5, labelAt = center) { color, ink ->
        if (ink) drawCircle(color, 10f, center, style = outline) else drawCircle(color, 10f, center)
    }
}

/** The numbered palette; the dot being used grows while its parts are filling in. */
private fun DrawScope.drawNumberedDots(t: Float, textMeasurer: TextMeasurer) {
    val activeStep = ((t - PaintStart) / PaintStepLength).toInt().takeIf { t >= PaintStart } ?: -1
    val activeDot = when (activeStep) {
        in 0..4 -> 0
        5 -> 1
        in 6..7 -> 2
        else -> -1
    }
    listOf(PaintRed, PaintYellow, PaintGreen).forEachIndexed { index, color ->
        val center = Offset(101f, 24f + index * 26f)
        val radius = if (index == activeDot) 11.5f else 9.5f
        drawCircle(color, radius, center)
        if (index == activeDot) drawCircle(InkColor, radius, center, style = Stroke(2f))
        drawDigit(textMeasurer, index + 1, center, 11f, if (index == 1) InkColor else Color.White)
    }
}

private fun DrawScope.drawCrayonScribble(t: Float, measure: PathMeasure) {
    // Fades with the flower, then redraws alongside it.
    val progress = ((t - PaintStart) / (PaintStepLength * PaintSteps)).coerceIn(0f, 1f)
    val restartAlpha = if (t < PaintStart) 1f - t / PaintStart else 1f
    val drawn = if (t < PaintStart) 1f else progress

    val segment = Path()
    measure.getSegment(0f, measure.length * drawn, segment, true)
    drawPath(
        path = segment,
        color = PaintPurple.copy(alpha = restartAlpha),
        style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    val tip = measure.getPosition(measure.length * drawn)
    translate(tip.x, tip.y) {
        rotate(degrees = 24f, pivot = Offset.Zero) {
            val nib = Path().apply {
                moveTo(0f, 0f)
                lineTo(-4.5f, -9f)
                lineTo(4.5f, -9f)
                close()
            }
            drawPath(nib, PaintPurple)
            drawRoundRect(PaintPurpleDark, Offset(-5.5f, -32f), Size(11f, 23.5f), CornerRadius(2.5f))
            drawRect(PaintPurple, Offset(-5.5f, -26f), Size(11f, 12f))
        }
    }
}

private fun DrawScope.drawDigit(
    textMeasurer: TextMeasurer,
    number: Int,
    center: Offset,
    heightUnits: Float,
    color: Color
) {
    // Sized in art units (px before the art is scaled), so it ignores the system font scale and
    // always fits inside its shape.
    val fontSize = heightUnits.toSp()
    val layout = textMeasurer.measure(
        text = number.toString(),
        style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.ExtraBold, color = color)
    )
    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

/**
 * How painted the part at [step] is at time [t]. Starts and ends the loop fully painted (so it is
 * seamless, and a finished picture shows when system animations are off), wiping clean in between.
 */
private fun paintAmount(t: Float, step: Int): Float {
    if (t < PaintStart) return 1f - (t / (PaintStart * 0.6f)).coerceAtMost(1f)
    val local = (t - PaintStart) / PaintStepLength - step
    return local.coerceIn(0f, 1f)
}

private fun scribblePath(): Path = Path().apply {
    // Bottom to top, so the crayon always leans away from what it has already drawn.
    moveTo(84f, 90f)
    cubicTo(94f, 94f, 112f, 90f, 112f, 82f)
    cubicTo(112f, 73f, 86f, 84f, 86f, 75f)
    cubicTo(86f, 66f, 112f, 76f, 112f, 66f)
    cubicTo(112f, 58f, 98f, 58f, 90f, 60f)
}

/** Rounded rectangle with a soft tail on its bottom edge pointing at [tailX]. */
private class BubbleShape(private val tailX: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        with(density) {
            val corner = BubbleCorner.toPx()
            val tailHeight = TailHeight.toPx()
            val halfTail = TailHalfWidth.toPx()
            val bottom = size.height - tailHeight
            val minX = corner + halfTail
            val maxX = (size.width - corner - halfTail).coerceAtLeast(minX)
            val tipX = tailX.toPx().coerceIn(minX, maxX)
            val soften = halfTail * 0.22f

            val body = Path().apply {
                addRoundRect(RoundRect(0f, 0f, size.width, bottom, CornerRadius(corner)))
            }
            val tail = Path().apply {
                moveTo(tipX - halfTail, bottom - 1f)
                lineTo(tipX - halfTail, bottom)
                lineTo(tipX - soften, size.height - soften)
                quadraticTo(tipX, size.height, tipX + soften, size.height - soften)
                lineTo(tipX + halfTail, bottom)
                lineTo(tipX + halfTail, bottom - 1f)
                close()
            }
            return Outline.Generic(Path.combine(PathOperation.Union, body, tail))
        }
    }
}

private val ScreenMargin = 16.dp
private val SpotlightPadding = 6.dp
private val SpotlightRadius = 24.dp
private val BubbleGap = 10.dp
private val BubbleMaxWidth = 400.dp
private val BubbleMaxWidthWide = 620.dp
private val BubbleCorner = 28.dp
private val TailHeight = 16.dp
private val TailHalfWidth = 18.dp

private const val ArtWidth = 120f
private const val ArtHeight = 100f

private const val PaintStart = 0.14f
private const val PaintStepLength = 0.075f
private const val PaintSteps = 8

private val InkColor = Color(0xFF2B2B33)
private val PaintRed = Color(0xFFF4516C)
private val PaintYellow = Color(0xFFFFC533)
private val PaintGreen = Color(0xFF22A565)
private val PaintTeal = Color(0xFF26B5B0)
private val PaintPurple = Color(0xFF8E5CF0)
private val PaintPurpleDark = Color(0xFF6B3FCB)
private val FreePetals = listOf(
    Color(0xFF2F7DF6),
    Color(0xFFFF8A3D),
    Color(0xFF8E5CF0),
    Color(0xFFF4516C),
    Color(0xFF26B5B0)
)

@Preview(name = "Portrait", widthDp = 360, heightDp = 720)
@Preview(name = "Portrait large text", widthDp = 360, heightDp = 720, fontScale = 1.5f)
@Preview(name = "Landscape", widthDp = 760, heightDp = 360)
@Composable
private fun ColoringModeCoachMarkPreview() {
    DrawOnMeTheme(dynamicColor = false) {
        val density = LocalDensity.current
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val top = maxHeight - 130.dp
            ColoringModeCoachMark(
                visible = true,
                anchorBounds = {
                    with(density) { Rect(24.dp.toPx(), top.toPx(), 190.dp.toPx(), (top + 48.dp).toPx()) }
                },
                currentMode = ColoringMode.NUMBER,
                onSelectMode = {},
                onDismiss = {}
            )
        }
    }
}
