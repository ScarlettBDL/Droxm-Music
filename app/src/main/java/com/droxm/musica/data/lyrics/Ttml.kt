package com.droxm.musica.data.lyrics

import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource

/** Lee documentos TTML (el formato de las letras de Apple Music): líneas, y palabras si hay sílabas. */
object Ttml {
    fun parseResult(source: String, xml: String): LyricsResult? {
        val lines = parse(xml)
        if (lines.isEmpty()) return null
        return LyricsResult(source, lines, if (lines.any { it.words.isNotEmpty() }) Sync.WORD else Sync.LINE)
    }

    /** Lo que traiga el documento: sincronizado si hay tiempos, y si no, sus párrafos como texto. */
    fun result(source: String, xml: String): LyricsResult? = parseResult(source, xml)
        ?: parsePlain(xml).takeIf { it.isNotEmpty() }?.let { LyricsResult(source, it, Sync.NONE) }

    /** Texto de los párrafos, sin tiempos: hay catálogos que publican TTML sin sincronizar. */
    fun parsePlain(xml: String): List<LyricLine> {
        val root = document(xml) ?: return emptyList()
        val paragraphs = mutableListOf<Element>()
        collect(root, "p", paragraphs)
        return paragraphs.mapNotNull { paragraph ->
            val text = paragraph.textContent.orEmpty().replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) null else LyricLine(0, text)
        }
    }

    private fun document(xml: String): Element? = runCatching {
        val factory = DocumentBuilderFactory.newInstance()
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        factory.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
    }.getOrNull()

    fun parse(xml: String): List<LyricLine> {
        val root = document(xml) ?: return emptyList()

        val paragraphs = mutableListOf<Element>()
        collect(root, "p", paragraphs)
        val agents = mutableListOf<String>()
        val lines = mutableListOf<LyricLine>()
        for (p in paragraphs) {
            val agent = attr(p, "agent")
            if (agent != null && agent !in agents) agents += agent
            val alignment = if (agent != null && agents.indexOf(agent) > 0) Alignment.OTHER else Alignment.MAIN

            val main = mutableListOf<Syl>()
            val background = mutableListOf<Syl>()
            val loose = StringBuilder()
            walk(p, main, background, loose, false)

            val words = Syllables.combine(main)
            val text = if (words.isNotEmpty()) Syllables.lineText(words)
            else loose.toString().replace(Regex("\\s+"), " ").trim()
            val begin = time(p.getAttribute("begin")) ?: main.firstOrNull()?.startMs
            val end = time(p.getAttribute("end")) ?: words.lastOrNull()?.endMs
            if (begin != null && text.isNotEmpty()) lines += LyricLine(begin, text, words, end, alignment)

            if (background.isNotEmpty()) {
                val bgWords = Syllables.combine(background)
                val bgText = Syllables.lineText(bgWords).removePrefix("(").removeSuffix(")").trim()
                if (bgText.isNotEmpty()) {
                    lines += LyricLine(background.first().startMs, bgText, bgWords, bgWords.lastOrNull()?.endMs, alignment, backing = true)
                }
            }
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun localName(node: Node): String = node.nodeName.substringAfter(':')

    private fun collect(node: Node, name: String, out: MutableList<Element>) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            if (localName(child) == name) out += child as Element else collect(child, name, out)
        }
    }

    /** Atributo por nombre local (`ttm:agent` → `agent`). */
    private fun attr(element: Element, name: String): String? {
        val attributes = element.attributes
        for (i in 0 until attributes.length) {
            val attribute = attributes.item(i)
            if (attribute.nodeName.substringAfter(':') == name) return attribute.nodeValue?.takeIf { it.isNotBlank() }
        }
        return null
    }

    private fun hasTimedSpan(element: Element): Boolean {
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            if (localName(child) == "span" && (child as Element).getAttribute("begin").isNotBlank()) return true
            if (hasTimedSpan(child as Element)) return true
        }
        return false
    }

    private fun walk(node: Node, main: MutableList<Syl>, bg: MutableList<Syl>, loose: StringBuilder, inBackground: Boolean) {
        val children = node.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            when (child.nodeType) {
                Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> {
                    val text = child.nodeValue.orEmpty()
                    val target = if (inBackground) bg else main
                    if (text.isBlank()) {
                        // Un espacio entre dos spans separa palabras.
                        if (target.isNotEmpty()) {
                            val last = target.last()
                            if (!last.text.last().isWhitespace()) target[target.lastIndex] = Syl(last.text + " ", last.startMs, last.endMs)
                        }
                        loose.append(' ')
                    } else loose.append(text)
                }
                Node.ELEMENT_NODE -> {
                    val element = child as Element
                    when (localName(element)) {
                        "br" -> loose.append(' ')
                        "span" -> {
                            val inBg = inBackground || attr(element, "role") == "x-bg"
                            val begin = time(element.getAttribute("begin"))
                            if (begin != null && !hasTimedSpan(element)) {
                                val text = element.textContent.orEmpty()
                                if (text.isNotEmpty()) {
                                    val target = if (inBg) bg else main
                                    target.add(Syl(text, begin, time(element.getAttribute("end"))))
                                }
                            } else walk(element, main, bg, loose, inBg)
                        }
                        else -> walk(element, main, bg, loose, inBackground)
                    }
                }
            }
        }
    }

    /** "1:23.456", "01:02:03.5", "12.5s", "800ms" o "12.5" → milisegundos. */
    fun time(value: String?): Long? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        return try {
            when {
                text.endsWith("ms") -> text.removeSuffix("ms").toDouble().toLong()
                text.endsWith("s") -> Math.round(text.removeSuffix("s").toDouble() * 1000)
                text.contains(':') -> {
                    val parts = text.split(':')
                    var seconds = 0.0
                    for (part in parts) seconds = seconds * 60 + part.toDouble()
                    Math.round(seconds * 1000)
                }
                else -> Math.round(text.toDouble() * 1000)
            }
        } catch (e: NumberFormatException) {
            null
        }
    }
}
