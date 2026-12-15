package com.droxm.musica.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droxm.musica.i18n.tr
import com.droxm.musica.update.Release

/** Aviso de versión nueva: qué cambió, ir a descargarla o dejarlo para más tarde. */
@Composable
fun UpdateDialog(release: Release, installed: String, onDownload: () -> Unit, onLater: () -> Unit) {
    GlassDialog(onLater) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 22.dp)) {
            Text(tr("Nueva versión disponible"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                tr("Versión %s (tenés la %s)", release.version, installed),
                Modifier.padding(top = 4.dp), fontSize = 14.sp, color = Color(0x99FFFFFF),
            )
            Text(
                tr("Novedades"),
                Modifier.padding(top = 18.dp, bottom = 6.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = Color(0xB3FFFFFF),
            )
            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                Text(release.notes.ifBlank { tr("Esta versión no trae notas.") }, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Button(onDownload, Modifier.fillMaxWidth().padding(top = 20.dp)) { Text(tr("Descargar")) }
            TextButton(onLater, Modifier.fillMaxWidth().align(Alignment.CenterHorizontally)) {
                Text(tr("Recordar más tarde"))
            }
        }
    }
}
