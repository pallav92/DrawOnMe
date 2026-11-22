package com.draw.onme.presentation.coloring.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.draw.onme.R
import com.draw.onme.domain.model.ColoringMode
import com.draw.onme.ui.theme.DrawOnMeTheme

/** Icon shared by the toolbar switcher and the coach mark, so both show the same picture. */
@get:DrawableRes
internal val ColoringMode.iconRes: Int
    get() = when (this) {
        ColoringMode.NUMBER -> R.drawable.ic_coloring_mode_numbers
        ColoringMode.FREE -> R.drawable.ic_coloring_mode_free
    }

/** Short name shown next to [iconRes]. */
internal val ColoringMode.shortLabel: String
    get() = when (this) {
        ColoringMode.NUMBER -> "Numbers"
        ColoringMode.FREE -> "Free"
    }

/** Spoken name for screen readers. */
internal val ColoringMode.spokenLabel: String
    get() = when (this) {
        ColoringMode.NUMBER -> "Paint by Number Mode"
        ColoringMode.FREE -> "Free Color Mode"
    }

enum class ColoringModeLabels {
    ALL,
    SELECTED,
    NONE;

    companion object {
        /**
         * The most labels that still leave room for the toolbar's undo/redo/clear buttons on a
         * portrait screen [screenWidthDp] wide: the fixed parts take about 290dp, and each label
         * grows with [fontScale].
         */
        fun fitting(screenWidthDp: Int, fontScale: Float): ColoringModeLabels {
            val room = (screenWidthDp - 290) / fontScale
            return when {
                room >= 95f -> ALL
                room >= 58f -> SELECTED
                else -> NONE
            }
        }
    }
}

/**
 * Segmented control toggling between Number Mode (numbered swatches, strict matching) and
 * Free Mode (any color, crayon allowed).
 *
 * @param labels Which segments are labeled; fewer labels keep the control narrow on small phones.
 */
@Composable
fun ColoringModeSwitcher(
    mode: ColoringMode,
    onSelectMode: (ColoringMode) -> Unit,
    modifier: Modifier = Modifier,
    labels: ColoringModeLabels = ColoringModeLabels.SELECTED
) {
    Row(
        modifier = modifier
            .clip(ToolbarGroupShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ColoringMode.entries.forEach { option ->
            ColoringModeSegment(
                mode = option,
                selected = option == mode,
                showLabel = when (labels) {
                    ColoringModeLabels.ALL -> true
                    ColoringModeLabels.SELECTED -> option == mode
                    ColoringModeLabels.NONE -> false
                },
                onClick = { onSelectMode(option) }
            )
        }
    }
}

@Composable
private fun ColoringModeSegment(
    mode: ColoringMode,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        label = "mode_segment_container"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "mode_segment_label"
    )

    Row(
        modifier = modifier
            .height(ToolbarGroupHeight)
            .clip(ToolbarGroupShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(4.dp)
            .background(containerColor, ToolbarItemShape)
            .padding(horizontal = 8.dp)
            .animateContentSize(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(mode.iconRes),
            contentDescription = mode.spokenLabel,
            modifier = Modifier.size(28.dp)
        )
        if (showLabel) {
            Text(
                text = mode.shortLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = labelColor,
                maxLines = 1,
                softWrap = false,
                // The icon already carries the full spoken name.
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

internal val ToolbarGroupHeight = 48.dp
internal val ToolbarGroupShape = RoundedCornerShape(18.dp)
internal val ToolbarItemShape = RoundedCornerShape(14.dp)

@Preview(showBackground = true)
@Composable
private fun ColoringModeSwitcherPreview() {
    DrawOnMeTheme(dynamicColor = false) {
        ColoringModeSwitcher(
            mode = ColoringMode.NUMBER,
            onSelectMode = {},
            labels = ColoringModeLabels.ALL,
            modifier = Modifier.padding(16.dp)
        )
    }
}
