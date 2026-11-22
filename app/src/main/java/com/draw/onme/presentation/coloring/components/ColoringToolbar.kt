package com.draw.onme.presentation.coloring.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.draw.onme.domain.model.ColoringTool
import com.draw.onme.domain.model.StrokeColor
import com.draw.onme.presentation.coloring.ColoringAction
import com.draw.onme.presentation.coloring.ColoringUiState
import com.draw.onme.presentation.components.colorpicker.ColorPickerButton
import com.draw.onme.presentation.components.colorpicker.UniversalColorPickerDialog
import kotlin.math.abs

/**
 * Bottom floating toolbar for Coloring Book Studio.
 *
 * Portrait stacks up to three rows, anchored at the bottom so the mode switcher and the swatches
 * never move when the mode changes: crayon tools (Free Mode only), then mode switcher and
 * undo/redo/clear, then color swatches. Landscape puts everything on one row to leave the canvas
 * as tall as possible.
 *
 * @param modeSwitcherModifier Applied to the mode switcher, so callers can track where it is.
 */
@Composable
fun ColoringToolbar(
    uiState: ColoringUiState,
    onAction: (ColoringAction) -> Unit,
    modifier: Modifier = Modifier,
    modeSwitcherModifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showColorPicker by rememberSaveable { mutableStateOf(false) }

    // Template pages choose between Bucket and Crayon in Free Mode. Number Mode is Bucket-only and
    // blank canvases are Crayon-only, so neither has a tool to pick.
    val showToolSwitcher = uiState.supportsBucketFill && !uiState.isPaintByNumber
    val showStrokeWidths = !uiState.isPaintByNumber &&
        (uiState.selectedTool == ColoringTool.MAGIC_CRAYON || !uiState.supportsBucketFill)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isLandscape) 16.dp else 12.dp,
                vertical = if (isLandscape) 4.dp else 8.dp
            ),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.supportsBucketFill) {
                    ColoringModeSwitcher(
                        mode = uiState.coloringMode,
                        onSelectMode = { onAction(ColoringAction.SelectColoringMode(it)) },
                        modifier = modeSwitcherModifier
                    )
                }
                if (showToolSwitcher) {
                    ColoringToolSwitcher(
                        selectedTool = uiState.selectedTool,
                        onSelectTool = { onAction(ColoringAction.SelectTool(it)) }
                    )
                }
                if (showStrokeWidths) {
                    StrokeWidthSelector(uiState = uiState, onAction = onAction)
                }
                ColorSwatches(
                    uiState = uiState,
                    onAction = onAction,
                    onOpenColorPicker = { showColorPicker = true },
                    modifier = Modifier.weight(1f)
                )
                ToolbarActions(uiState = uiState, onAction = onAction)
            }
        } else {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                AnimatedVisibility(
                    visible = showToolSwitcher,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ColoringToolSwitcher(
                            selectedTool = uiState.selectedTool,
                            onSelectTool = { onAction(ColoringAction.SelectTool(it)) }
                        )
                        AnimatedVisibility(
                            visible = showStrokeWidths,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            StrokeWidthSelector(uiState = uiState, onAction = onAction)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (uiState.supportsBucketFill) {
                        ColoringModeSwitcher(
                            mode = uiState.coloringMode,
                            onSelectMode = { onAction(ColoringAction.SelectColoringMode(it)) },
                            labels = ColoringModeLabels.fitting(
                                screenWidthDp = configuration.screenWidthDp,
                                fontScale = LocalDensity.current.fontScale
                            ),
                            modifier = modeSwitcherModifier
                        )
                    } else {
                        StrokeWidthSelector(uiState = uiState, onAction = onAction)
                    }
                    ToolbarActions(uiState = uiState, onAction = onAction)
                }

                ColorSwatches(
                    uiState = uiState,
                    onAction = onAction,
                    onOpenColorPicker = { showColorPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        }
    }

    if (showColorPicker) {
        UniversalColorPickerDialog(
            initialColor = uiState.selectedColor,
            onColorSelected = { color ->
                onAction(ColoringAction.SelectColor(color))
            },
            onDismiss = { showColorPicker = false }
        )
    }
}

@Composable
private fun ColorSwatches(
    uiState: ColoringUiState,
    onAction: (ColoringAction) -> Unit,
    onOpenColorPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Switching modes swaps the whole palette and selects its first color, so start over at the left.
    key(uiState.coloringMode) {
        Row(
            modifier = modifier
                .horizontalScroll(rememberScrollState())
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val numberByColorArgb = if (uiState.isPaintByNumber) uiState.numberByColorArgb else emptyMap()
            uiState.availableColors.forEachIndexed { index, color ->
                ColorSwatch(
                    color = color,
                    number = numberByColorArgb[color.argb],
                    position = index + 1,
                    selected = color.argb == uiState.selectedColor.argb,
                    onClick = { onAction(ColoringAction.SelectColor(color)) }
                )
            }

            // Hidden for Paint by Number so free color choice can't bypass the numbered matching.
            if (!uiState.isPaintByNumber) {
                ColorPickerButton(
                    onClick = onOpenColorPicker,
                    modifier = Modifier.padding(horizontal = 4.dp),
                    size = 36.dp,
                    iconSize = 18.dp
                )
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: StrokeColor,
    number: Int?,
    position: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val composeColor = Color(color.argb)
    val contrastColor = contrastingInk(composeColor)
    val ringColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "swatch_ring"
    )

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "Color ${number ?: position}" }
            .padding(1.dp)
            .border(3.dp, ringColor, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(composeColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (number != null) {
            Text(
                text = number.toString(),
                color = contrastColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clearAndSetSemantics {}
            )
        } else if (selected) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(contrastColor)
            )
        }
    }
}

@Composable
private fun StrokeWidthSelector(
    uiState: ColoringUiState,
    onAction: (ColoringAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        uiState.availableStrokeWidths.forEachIndexed { index, width ->
            val selected = abs(uiState.strokeWidth - width) < 1f
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onAction(ColoringAction.SetStrokeWidth(width)) }
                    )
                    .semantics {
                        contentDescription = "Crayon size ${index + 1} of ${uiState.availableStrokeWidths.size}"
                    }
                    .padding(3.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        // One step per size: scaling the real widths makes the two largest identical.
                        .size((6 + index * 5).dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            CircleShape
                        )
                )
            }
        }
    }
}

@Composable
private fun ToolbarActions(
    uiState: ColoringUiState,
    onAction: (ColoringAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { onAction(ColoringAction.Undo) },
            enabled = uiState.canUndo,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Undo",
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = { onAction(ColoringAction.Redo) },
            enabled = uiState.canRedo,
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Redo,
                contentDescription = "Redo",
                modifier = Modifier.size(22.dp)
            )
        }

        VerticalDivider(
            modifier = Modifier
                .height(22.dp)
                .padding(horizontal = 4.dp)
        )

        IconButton(
            onClick = { onAction(ColoringAction.RequestClear) },
            enabled = uiState.hasArtwork,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            ),
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Clear Canvas",
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Toggles between Bucket (Fill) and Crayon (Drawing) in Free Mode.
 */
@Composable
private fun ColoringToolSwitcher(
    selectedTool: ColoringTool,
    onSelectTool: (ColoringTool) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(ToolbarGroupShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ColoringToolSegment(
            selected = selectedTool == ColoringTool.BUCKET,
            icon = Icons.Default.FormatColorFill,
            contentDescription = "Bucket Fill",
            onClick = { onSelectTool(ColoringTool.BUCKET) }
        )
        ColoringToolSegment(
            selected = selectedTool == ColoringTool.MAGIC_CRAYON,
            icon = Icons.Default.Draw,
            contentDescription = "Magic Crayon",
            onClick = { onSelectTool(ColoringTool.MAGIC_CRAYON) }
        )
    }
}

@Composable
private fun ColoringToolSegment(
    selected: Boolean,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "tool_segment_container"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tool_segment_content"
    )

    Box(
        modifier = modifier
            .size(ToolbarGroupHeight)
            .clip(ToolbarGroupShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp)
            .background(containerColor, ToolbarItemShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** Near-black or white, whichever reads better on top of [background]. */
internal fun contrastingInk(background: Color): Color =
    if (background.luminance() > 0.4f) Color(0xFF212121) else Color.White
