package com.audiops.app.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Window width from which the Tools tab shows the tool grid and the open tool side by side (tablets, large
 * foldables in landscape). It is a little wider than Material's 840 dp "expanded" breakpoint, so the tool
 * keeps a comfortable width beside the 400 dp grid; an unfolded phone-sized foldable stays single pane.
 */
val TwoPaneMinWidth: Dp = 900.dp

fun usesTwoPanes(windowWidth: Dp): Boolean = windowWidth >= TwoPaneMinWidth
