package com.droxm.musica.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcTest {
    @Test fun ordenaYDescartaVacias() {
        val lines = Lrc.parse("[00:10.50]segunda\n[00:01.00]primera\n[00:05.00]\nbasura")
        assertEquals(listOf("primera", "segunda"), lines.map { it.text })
        assertEquals(listOf(1000L, 10_500L), lines.map { it.timeMs })
    }

    @Test fun variasMarcasEnUnaLinea() {
        val lines = Lrc.parse("[00:01.00][00:20.00]coro")
        assertEquals(listOf(1000L, 20_000L), lines.map { it.timeMs })
    }

    @Test fun palabrasConTiempos() {
        val line = Lrc.parse("[00:01.00]<00:01.00>Hola <00:01.50>mundo").single()
        assertEquals("Hola mundo", line.text)
        assertEquals(listOf("Hola ", "mundo"), line.words.map { it.text })
        assertEquals(1500L, line.words[0].endMs)
        assertEquals(1500L, line.words[1].startMs)
    }

    @Test fun respetaOffset() {
        val lines = Lrc.parse("[offset:500]\n[00:02.00]linea")
        assertEquals(1500L, lines.single().timeMs)
    }

    @Test fun textoPlanoNoInventaTiempos() {
        val lines = Lrc.plain("\nuno\ndos\n\n")
        assertEquals(listOf("uno", "dos"), lines.map { it.text })
        assertTrue(lines.all { it.timeMs == 0L })
        assertTrue(Lrc.parse("uno\ndos").isEmpty())
    }

    @Test fun coroEntreParentesisEsVozDeFondo() {
        val lines = Lrc.parse("[00:01.00]I need you\n[00:02.00](I need you)\n[00:05.00]Mother (Mother)")
        assertEquals(listOf("I need you", "I need you", "Mother", "Mother"), lines.map { it.text })
        assertEquals(listOf(false, true, false, true), lines.map { it.backing })
    }

    @Test fun lineaVaciaConTiempoMarcaElFinDeLaAnterior() {
        val lines = Lrc.parse("[00:01.00]uno\n[00:04.00]\n[00:20.00]dos")
        assertEquals(4000L, lines[0].sungUntilMs)
        assertEquals(null, lines[1].sungUntilMs)
    }
}
