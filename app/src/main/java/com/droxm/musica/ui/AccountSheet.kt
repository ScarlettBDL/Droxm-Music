package com.droxm.musica.ui

import com.droxm.musica.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.AccountItem

/** Cuentas guardadas: se cambia de una a otra con un toque, o se agrega otra. */
@Composable
fun AccountSheet(
    accounts: List<AccountItem>,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
    onSignOut: (String) -> Unit,
    onShareLog: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassDialog(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
            Text(tr("Cuentas"), Modifier.padding(start = 22.dp, top = 22.dp, bottom = 8.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            accounts.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().clickable { onSwitch(item.key) }.padding(start = 22.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF1FA593), Color(0xFF00574D))))
                            .border(1.5.dp, if (item.active) Color.White else Color(0x40FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text(item.name.take(1).uppercase().ifEmpty { "♪" }, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(item.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (item.active) tr("En uso") else tr("Tocá para cambiar"), fontSize = 12.sp, color = Color(0x99FFFFFF))
                    }
                    if (item.active) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(22.dp))
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { onSignOut(item.key) }, contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, tr("Cerrar sesión de %s", item.name), Modifier.size(20.dp), tint = Color(0xB3FFFFFF))
                    }
                }
            }
            Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth().height(0.8.dp).background(Color(0x33FFFFFF)))
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PersonAdd, null, Modifier.size(22.dp))
                Text(tr("Agregar otra cuenta"), Modifier.padding(start = 16.dp), fontSize = 16.sp)
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onShareLog).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Share, null, Modifier.size(22.dp))
                Text(tr("Compartir registro"), Modifier.padding(start = 16.dp), fontSize = 16.sp)
            }
        }
    }
}

/** Pide el nombre de una playlist nueva. */
@Composable
fun NewPlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    title: String = tr("Nueva playlist"),
    confirm: String = tr("Crear"),
) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    GlassDialog(onDismiss) {
        Column(Modifier.padding(22.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box(
                Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x26FFFFFF))
                    .border(0.8.dp, Color(0x40FFFFFF), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                if (name.isEmpty()) Text(tr("Nombre"), color = Color(0x80FFFFFF), fontSize = 16.sp)
                BasicTextField(
                    name, { name = it.take(60) },
                    Modifier.fillMaxWidth().focusRequester(focus),
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onCreate(name) }),
                )
            }
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Box(Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(horizontal = 18.dp, vertical = 12.dp)) {
                    Text(tr("Cancelar"), color = Color(0xCCFFFFFF))
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(CircleShape).background(if (name.isBlank()) Color(0x26FFFFFF) else Color.White)
                        .clickable(enabled = name.isNotBlank()) { onCreate(name) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) { Text(confirm, color = if (name.isBlank()) Color(0x80FFFFFF) else Color.Black, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
