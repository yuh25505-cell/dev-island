package com.island.phone.app.home.widget.custom

import androidx.compose.ui.unit.Constraints

internal fun Constraints.constrainWidth(width: Int): Int = width.coerceIn(minWidth, maxWidth)

internal fun Constraints.constrainHeight(height: Int): Int = height.coerceIn(minHeight, maxHeight)
