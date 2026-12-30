package com.example.ui.studio

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TemplateElementType(val labelBn: String) {
    HEADING("শিরোনাম"),
    SUBTITLE("উপ-শিরোনাম"),
    BODY_TEXT("সাধারণ লেখা"),
    DIVIDER("বিভাজক রেখা"),
    LOGO_IMAGE("লোগো / ছবি")
}

enum class TextAlignOption(val labelBn: String) {
    LEFT("বামে"),
    CENTER("মাঝে"),
    RIGHT("ডানে")
}

enum class FontFamilyOption(val labelBn: String) {
    BENGALI("বাংলা (Hind Siliguri)"),
    DEFAULT("সিস্টেম (Sans)")
}

enum class PageSizeOption(val labelBn: String, val widthPt: Int, val heightPt: Int) {
    A4("A4 (210×297 mm)", 595, 842),
    A5("A5 (148×210 mm)", 420, 595),
    A6("A6 (105×148 mm)", 298, 420),
    CUSTOM("কাস্টম", 595, 842);

    companion object {
        fun fromCode(code: String): PageSizeOption =
            entries.firstOrNull { it.name == code } ?: A4
    }
}

enum class OrientationOption(val labelBn: String) {
    PORTRAIT("পোর্ট্রেট"),
    LANDSCAPE("ল্যান্ডস্কেপ");

    companion object {
        fun fromCode(code: String): OrientationOption =
            entries.firstOrNull { it.name == code } ?: PORTRAIT
    }
}

data class PageDimensionsPt(val widthPt: Int, val heightPt: Int)

fun resolvePageDimensionsPt(
    pageSizeCode: String,
    orientationCode: String,
    customWidthMm: Int = 210,
    customHeightMm: Int = 297
): PageDimensionsPt {
    val size = PageSizeOption.fromCode(pageSizeCode)
    val baseW = if (size == PageSizeOption.CUSTOM) {
        (customWidthMm.coerceIn(60, 420) * 72f / 25.4f).toInt()
    } else {
        size.widthPt
    }
    val baseH = if (size == PageSizeOption.CUSTOM) {
        (customHeightMm.coerceIn(80, 594) * 72f / 25.4f).toInt()
    } else {
        size.heightPt
    }
    return if (OrientationOption.fromCode(orientationCode) == OrientationOption.LANDSCAPE) {
        PageDimensionsPt(maxOf(baseW, baseH), minOf(baseW, baseH))
    } else {
        PageDimensionsPt(minOf(baseW, baseH), maxOf(baseW, baseH))
    }
}

data class TemplateElement(
    val id: String = UUID.randomUUID().toString(),
    val type: TemplateElementType,
    val content: String = "",
    val fontSizeSp: Int = 14,
    val bold: Boolean = false,
    val alignment: TextAlignOption = TextAlignOption.LEFT,
    val fontFamily: FontFamilyOption = FontFamilyOption.BENGALI,
    val spacingBottomDp: Int = 8,
    val visible: Boolean = true,
    val imageLocalPath: String = ""
)

object TemplateElementsCodec {
    fun encode(elements: List<TemplateElement>): String {
        val array = JSONArray()
        elements.forEach { el ->
            array.put(
                JSONObject().apply {
                    put("id", el.id)
                    put("type", el.type.name)
                    put("content", el.content)
                    put("fontSizeSp", el.fontSizeSp)
                    put("bold", el.bold)
                    put("alignment", el.alignment.name)
                    put("fontFamily", el.fontFamily.name)
                    put("spacingBottomDp", el.spacingBottomDp)
                    put("visible", el.visible)
                    put("imageLocalPath", el.imageLocalPath)
                }
            )
        }
        return array.toString()
    }

    fun decode(json: String): List<TemplateElement> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val type = TemplateElementType.entries.firstOrNull { it.name == o.optString("type") }
                        ?: TemplateElementType.BODY_TEXT
                    val align = TextAlignOption.entries.firstOrNull { it.name == o.optString("alignment") }
                        ?: TextAlignOption.LEFT
                    val font = FontFamilyOption.entries.firstOrNull { it.name == o.optString("fontFamily") }
                        ?: FontFamilyOption.BENGALI
                    add(
                        TemplateElement(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            type = type,
                            content = o.optString("content", ""),
                            fontSizeSp = o.optInt("fontSizeSp", 14).coerceIn(8, 36),
                            bold = o.optBoolean("bold", false),
                            alignment = align,
                            fontFamily = font,
                            spacingBottomDp = o.optInt("spacingBottomDp", 8).coerceIn(0, 48),
                            visible = o.optBoolean("visible", true),
                            imageLocalPath = o.optString("imageLocalPath", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun defaultNeutralElements(): List<TemplateElement> = listOf(
        TemplateElement(
            type = TemplateElementType.HEADING,
            content = "৬ নং ওয়ার্ড প্রশাসনিক বিজ্ঞপ্তি",
            fontSizeSp = 20,
            bold = true,
            alignment = TextAlignOption.CENTER,
            spacingBottomDp = 6
        ),
        TemplateElement(
            type = TemplateElementType.SUBTITLE,
            content = "স্থানীয় তথ্য ও নাগরিক সেবা সংকলন",
            fontSizeSp = 13,
            alignment = TextAlignOption.CENTER,
            spacingBottomDp = 10
        ),
        TemplateElement(type = TemplateElementType.DIVIDER, spacingBottomDp = 10),
        TemplateElement(
            type = TemplateElementType.BODY_TEXT,
            content = "এখানে আপনার প্রয়োজনীয় নিরপেক্ষ তথ্য বা বিজ্ঞপ্তির বিবরণ লিখুন। এই টেমপ্লেটটি স্থানীয়ভাবে সংরক্ষিত থাকে।",
            fontSizeSp = 12,
            alignment = TextAlignOption.LEFT,
            spacingBottomDp = 12
        )
    )
}
