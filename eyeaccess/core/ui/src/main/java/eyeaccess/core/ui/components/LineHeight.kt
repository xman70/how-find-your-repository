package eyeaccess.core.ui.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/**
 * The height of a line in this style, for layouts that keep room for text. On a phone set to
 * larger type, large letters grow less than small ones, and Compose keeps the line in proportion
 * to its letters (`resolveLineHeightInPx` in AndroidX). The line is then higher than
 * `lineHeight.toDp()`, by a fifth for the typed text at twice the type size.
 */
fun TextStyle.lineHeightIn(density: Density): Dp = with(density) {
    maxOf(lineHeight.toDp(), fontSize.toDp() * (lineHeight.value / fontSize.value))
}
