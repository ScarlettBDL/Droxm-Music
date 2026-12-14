package com.droxm.musica.i18n

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class I18nTest {
    /** Los textos escritos como tr("...") en el código. */
    private val used: Set<String> = File("src/main/java").walkTopDown()
        .filter { it.extension == "kt" && it.parentFile.name != "i18n" }
        .flatMap { Regex("""(?<![\w.])tr\("((?:[^"\\]|\\.)*)"""").findAll(it.readText()) }
        .map { it.groupValues[1].replace("\\\"", "\"") }
        .toSet()

    @Test
    fun everyTextIsTranslated() {
        assert(used.size > 100) { "No se encontraron los textos: ${used.size}" }
        I18n.TABLES.forEach { (code, table) -> assertEquals(code, emptySet<String>(), used - table.keys) }
    }

    @Test
    fun translationsKeepTheirPlaceholders() {
        I18n.TABLES.forEach { (code, table) ->
            table.forEach { (es, other) ->
                assertEquals("$code: $es", es.split("%s").size, other.split("%s").size)
            }
        }
    }
}
