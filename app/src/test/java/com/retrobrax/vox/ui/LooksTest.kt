// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** The looks as written in the resources: each fills in every role, and its texts can be read. */
class LooksTest {
    private val roles = elements("src/main/res/values/attrs.xml", "attr").map { it.getAttribute("name") }
    private val looks: Map<String, Map<String, String>> =
        (elements("src/main/res/values/themes.xml", "style") + elements("src/debug/res/values/looks.xml", "style"))
            .associate { style ->
                val items = style.getElementsByTagName("item")
                style.getAttribute("name") to (0 until items.length).map { items.item(it) as Element }
                    .associate { it.getAttribute("name") to it.textContent.trim() }
            }

    @Test
    fun `every look fills in every role itself`() {
        assertEquals(setOf("Theme.Vox", "Theme.Vox.Toyota"), looks.keys)
        for ((name, look) in looks) {
            assertEquals(name, emptyList<String>(), (roles + "colorAccent").filter { it !in look })
        }
    }

    @Test
    fun `texts have a contrast of 4,5 or more over what is behind them, controls 3`() {
        val surfaces = listOf("voxBg", "voxSurface", "voxSurfaceRaised")
        val texts = listOf("voxText", "voxTextMuted", "voxTextSubtle", "voxAccentText")
        val pairs = texts.flatMap { text -> surfaces.map { Triple(text, it, 4.5) } } +
            listOf("voxScreenMuted", "voxScreenLit").map { Triple(it, "voxScreen", 4.5) } +
            Triple("voxOnAccent", "colorAccent", 4.5) +
            listOf("voxOk", "voxWarning", "voxCritical").flatMap { lamp -> surfaces.map { Triple(lamp, it, 3.0) } } +
            // A field and a switch that is off are the background's colour, on the settings' surface.
            listOf("voxBg", "voxSurface").map { Triple("voxBorderStrong", it, 3.0) }
        val low = looks.flatMap { (name, look) ->
            pairs.mapNotNull { (front, back, least) ->
                val contrast = contrast(look.getValue(front), look.getValue(back))
                if (contrast < least) "$name: $front over $back is %.2f".format(contrast) else null
            }
        }
        assertEquals(emptyList<String>(), low)
    }

    @Test
    fun `the Toyota look stays out of a release`() {
        val main = File("src/main").walk().filter { it.extension in setOf("xml", "kt") }
        assertTrue(main.none { "Theme.Vox.Toyota" in it.readText() || "Theme_Vox_Toyota" in it.readText() })
        assertTrue("emptyList" in File("src/release/java/com/retrobrax/vox/ui/BuildLooks.kt").readText())
    }

    private fun elements(path: String, tag: String): List<Element> {
        val found = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path)).getElementsByTagName(tag)
        return (0 until found.length).map { found.item(it) as Element }
    }

    /** WCAG's contrast of two #RRGGBB colours. */
    private fun contrast(a: String, b: String): Double {
        val (dark, light) = listOf(luminance(a), luminance(b)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun luminance(colour: String): Double {
        val (r, g, b) = colour.removePrefix("#").chunked(2).map { it.toInt(16) / 255.0 }
            .map { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
