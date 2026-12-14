package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BarHeight = 52.dp

/** True cuando el encabezado grande ya salió de la pantalla. */
@Composable
fun rememberScrolledPast(listState: LazyListState, distance: Dp): State<Boolean> {
    val pixels = with(LocalDensity.current) { distance.roundToPx() }
    return remember(listState, pixels) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > pixels
        }
    }
}

/**
 * Barra superior: el fondo y el título chico aparecen al hacer scroll.
 * Con [onBack], el botón de volver queda siempre visible.
 */
@Composable
fun CollapsingBar(
    title: String,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth()) {
        AnimatedVisibility(collapsed, enter = fadeIn(), exit = fadeOut()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(GlassColor)
                    // Que los toques no lleguen a las filas tapadas.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Box(
                    Modifier.fillMaxWidth().statusBarsPadding().height(BarHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        title,
                        Modifier.padding(horizontal = 64.dp),
                        fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = GlassBorder)
            }
        }
        if (onBack != null) {
            Box(Modifier.statusBarsPadding().height(BarHeight), contentAlignment = Alignment.CenterStart) {
                IconButton(
                    onBack,
                    Modifier
                        .padding(start = 12.dp)
                        .size(42.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (collapsed) Color.Transparent else Color(0x80000000)),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Volver"), tint = Color.White)
                }
            }
        }
    }
}

/** Píldora que se desliza hasta la pestaña elegida. Va detrás de los botones. */
@Composable
fun SlidingSelection(selected: Int, count: Int, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val width = maxWidth / count
        val x by animateDpAsState(
            targetValue = width * selected,
            animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
            label = "tabSelection",
        )
        Box(
            Modifier
                .offset(x = x)
                .width(width)
                .fillMaxHeight()
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(Color(0x24FFFFFF)),
        )
    }
}
