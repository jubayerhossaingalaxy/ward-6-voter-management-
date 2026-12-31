package com.example.printer.virtual

import com.example.printer.domain.PrinterProtocol

/**
 * Deterministic parsers for TSPL, ZPL II, and CPCL label command streams.
 * Parses commands produced by UniversalPrintRenderer PLUS standard label commands,
 * decodes embedded bitmap/hex payloads back into preview Bitmaps, and flags
 * unknown/malformed/truncated commands honestly.
 */
object TsplCommandParser {
    fun parse(data: ByteArray, decodeBitmaps: Boolean = true): ParsedCommandStream {
        if (data.isEmpty()) {
            return ParsedCommandStream(PrinterProtocol.TSPL, emptyList(), listOf("Empty TSPL payload."), isValid = false, errorSummary = "Empty payload")
        }
        val commands = mutableListOf<ParsedCommand>()
        val warnings = mutableListOf<String>()
        val rasters = mutableListOf<DecodedRasterImage>()
        val textLines = mutableListOf<String>()
        val barcodes = mutableListOf<String>()
        val qrCodes = mutableListOf<String>()
        var labelW: Int? = null
        var labelH: Int? = null
        var gapMm: Int? = null
        var copies = 1
        var maxWidthPx = 0
        var totalHeightPx = 0
        var hasPrint = false
        var fatalError: String? = null

        var pos = 0
        while (pos < data.size) {
            // Skip CR/LF
            while (pos < data.size && (data[pos] == 0x0D.toByte() || data[pos] == 0x0A.toByte())) pos++
            if (pos >= data.size) break

            // Check BITMAP first (binary payload follows header comma!)
            val prefixLen = minOf(12, data.size - pos)
            val prefix = data.copyOfRange(pos, pos + prefixLen).toString(Charsets.US_ASCII)
            if (prefix.startsWith("BITMAP ")) {
                // Find the 5th comma: BITMAP x,y,widthBytes,height,mode,<binary>
                var commaCount = 0
                var headerEnd = pos
                while (headerEnd < data.size && commaCount < 5) {
                    if (data[headerEnd] == ','.code.toByte()) commaCount++
                    headerEnd++
                }
                if (commaCount < 5) {
                    fatalError = "Malformed TSPL BITMAP header at offset $pos"
                    warnings.add(fatalError)
                    break
                }
                val headerText = data.copyOfRange(pos, headerEnd - 1).toString(Charsets.US_ASCII)
                val args = headerText.removePrefix("BITMAP ").split(",").map { it.trim() }
                val widthBytes = args.getOrNull(2)?.toIntOrNull() ?: 0
                val heightPx = args.getOrNull(3)?.toIntOrNull() ?: 0
                val widthPx = widthBytes * 8
                val expectedBytes = widthBytes * heightPx
                if (widthBytes <= 0 || heightPx <= 0 || widthPx > 4096 || heightPx > 4096) {
                    fatalError = "Invalid TSPL BITMAP dimensions: ${widthPx}x${heightPx}"
                    warnings.add(fatalError)
                    break
                }
                if (headerEnd + expectedBytes > data.size) {
                    fatalError = "Truncated TSPL BITMAP payload: expected $expectedBytes, got ${data.size - headerEnd}"
                    warnings.add(fatalError)
                    commands.add(ParsedCommand("BITMAP", "Bitmap (Truncated)", mapOf("expected" to "$expectedBytes", "actual" to "${data.size - headerEnd}"), pos, data.size - pos, supported = false, warning = fatalError))
                    break
                }
                val rawBits = data.copyOfRange(headerEnd, headerEnd + expectedBytes)
                // TSPL uses 0=black, 1=white -> invertBits = true
                val bmp = if (decodeBitmaps) {
                    VirtualPrinterOutputRenderer.decodePackedBitsToBitmap(widthPx, heightPx, widthBytes, rawBits, invertBits = true)
                } else null
                val normalized = ByteArray(rawBits.size) { idx -> rawBits[idx].toInt().inv().toByte() }
                rasters.add(DecodedRasterImage(widthPx, heightPx, widthBytes, normalized, bmp, "BITMAP"))
                if (widthPx > maxWidthPx) maxWidthPx = widthPx
                totalHeightPx += heightPx
                commands.add(
                    ParsedCommand(
                        "BITMAP",
                        "TSPL Raster Bitmap",
                        mapOf("x" to (args.getOrNull(0) ?: "0"), "y" to (args.getOrNull(1) ?: "0"), "widthBytes" to "$widthBytes", "heightPx" to "$heightPx", "mode" to (args.getOrNull(4) ?: "0")),
                        pos,
                        (headerEnd - pos) + expectedBytes
                    )
                )
                pos = headerEnd + expectedBytes
                continue
            }

            // Read ASCII line until CR or LF
            var lineEnd = pos
            while (lineEnd < data.size && data[lineEnd] != 0x0A.toByte() && data[lineEnd] != 0x0D.toByte()) lineEnd++
            val line = data.copyOfRange(pos, lineEnd).toString(Charsets.US_ASCII).trim()
            val lineStart = pos
            pos = lineEnd
            if (line.isEmpty()) continue

            val keyword = line.substringBefore(' ').uppercase()
            when (keyword) {
                "SIZE" -> {
                    val parts = line.removePrefix("SIZE").trim().split(",")
                    labelW = Regex("""\d+""").find(parts.getOrNull(0).orEmpty())?.value?.toIntOrNull()
                    labelH = Regex("""\d+""").find(parts.getOrNull(1).orEmpty())?.value?.toIntOrNull()
                    commands.add(ParsedCommand("SIZE", "Label Size", mapOf("widthMm" to "${labelW ?: "?"}", "heightMm" to "${labelH ?: "?"}"), lineStart, line.length))
                }
                "GAP" -> {
                    val parts = line.removePrefix("GAP").trim().split(",")
                    gapMm = Regex("""\d+""").find(parts.getOrNull(0).orEmpty())?.value?.toIntOrNull()
                    commands.add(ParsedCommand("GAP", "Label Gap", mapOf("gapMm" to "${gapMm ?: 0}"), lineStart, line.length))
                }
                "OFFSET", "DENSITY", "SPEED", "DIRECTION", "SET" -> {
                    commands.add(ParsedCommand(keyword, "TSPL Config ($keyword)", mapOf("value" to line.substringAfter(' ', "")), lineStart, line.length))
                }
                "CLS" -> commands.add(ParsedCommand("CLS", "Clear Buffer", byteOffset = lineStart, rawLength = line.length))
                "TEXT" -> {
                    val quoted = Regex(""""([^"]*)"""").findAll(line).lastOrNull()?.groupValues?.get(1).orEmpty()
                    textLines.add(quoted.ifBlank { line })
                    commands.add(ParsedCommand("TEXT", "Draw Text", mapOf("text" to quoted), lineStart, line.length))
                }
                "BARCODE" -> {
                    val quoted = Regex(""""([^"]*)"""").findAll(line).lastOrNull()?.groupValues?.get(1).orEmpty()
                    barcodes.add(quoted)
                    commands.add(ParsedCommand("BARCODE", "Draw Barcode", mapOf("data" to quoted), lineStart, line.length))
                }
                "QRCODE" -> {
                    val quoted = Regex(""""([^"]*)"""").findAll(line).lastOrNull()?.groupValues?.get(1).orEmpty()
                    qrCodes.add(quoted)
                    commands.add(ParsedCommand("QRCODE", "Draw QR Code", mapOf("data" to quoted), lineStart, line.length))
                }
                "PRINT" -> {
                    hasPrint = true
                    val sets = line.removePrefix("PRINT").trim().split(",").firstOrNull()?.trim()?.toIntOrNull() ?: 1
                    copies = sets.coerceAtLeast(1)
                    commands.add(ParsedCommand("PRINT", "Print Label", mapOf("sets" to "$copies"), lineStart, line.length))
                }
                else -> {
                    val msg = "Unsupported TSPL command '$keyword' at offset $lineStart"
                    warnings.add(msg)
                    commands.add(ParsedCommand(keyword, "Unsupported TSPL Command", mapOf("raw" to line.take(40)), lineStart, line.length, supported = false, warning = msg))
                }
            }
        }

        if (!hasPrint) {
            warnings.add("Missing PRINT terminator command in TSPL stream.")
        }
        val valid = fatalError == null && hasPrint && commands.isNotEmpty()
        return ParsedCommandStream(
            protocol = PrinterProtocol.TSPL,
            commands = commands,
            warnings = warnings,
            decodedRasters = rasters,
            textLines = textLines,
            barcodes = barcodes,
            qrCodes = qrCodes,
            widthPx = maxWidthPx,
            heightPx = totalHeightPx,
            labelWidthMm = labelW,
            labelHeightMm = labelH,
            gapMm = gapMm,
            copies = copies,
            isValid = valid,
            errorSummary = fatalError ?: if (!hasPrint) "Missing PRINT command" else null
        )
    }
}

object ZplCommandParser {
    private val TOKEN_REGEX = Regex("""\^(GFA|BQN|A0N|A0R|A0I|A0B|BCN|XA|XZ|FO|FT|FD|FS|PW|LL|PQ|BC|BQ|GF|A[0-9A-Z]?|[A-Z]{1,3})([^\^]*)""")

    fun parse(data: ByteArray, decodeBitmaps: Boolean = true): ParsedCommandStream {
        if (data.isEmpty()) {
            return ParsedCommandStream(PrinterProtocol.ZPL, emptyList(), listOf("Empty ZPL payload."), isValid = false, errorSummary = "Empty payload")
        }
        val text = data.toString(Charsets.US_ASCII)
        val commands = mutableListOf<ParsedCommand>()
        val warnings = mutableListOf<String>()
        val rasters = mutableListOf<DecodedRasterImage>()
        val textLines = mutableListOf<String>()
        val barcodes = mutableListOf<String>()
        val qrCodes = mutableListOf<String>()

        var hasXa = false
        var hasXz = false
        var widthPx = 0
        var heightPx = 0
        var copies = 1
        var pendingFieldType = "TEXT"
        var fatalError: String? = null

        val matches = TOKEN_REGEX.findAll(text).toList()
        if (matches.isEmpty()) {
            return ParsedCommandStream(PrinterProtocol.ZPL, emptyList(), listOf("No ZPL caret commands found."), isValid = false, errorSummary = "Invalid ZPL syntax")
        }

        matches.forEach { m ->
            val rawCmd = m.groupValues[1]
            val arg = m.groupValues[2].trimEnd('\r', '\n')
            val offset = m.range.first
            when {
                rawCmd == "XA" -> {
                    hasXa = true
                    commands.add(ParsedCommand("^XA", "Start Format", byteOffset = offset, rawLength = m.value.length))
                }
                rawCmd == "XZ" -> {
                    hasXz = true
                    commands.add(ParsedCommand("^XZ", "End Format", byteOffset = offset, rawLength = m.value.length))
                }
                rawCmd == "FO" || rawCmd == "FT" -> {
                    pendingFieldType = "TEXT"
                    commands.add(ParsedCommand("^$rawCmd", "Field Origin", mapOf("coords" to arg), offset, m.value.length))
                }
                rawCmd == "PW" -> {
                    widthPx = arg.toIntOrNull() ?: widthPx
                    commands.add(ParsedCommand("^PW", "Print Width", mapOf("dots" to arg), offset, m.value.length))
                }
                rawCmd == "LL" -> {
                    heightPx = arg.toIntOrNull() ?: heightPx
                    commands.add(ParsedCommand("^LL", "Label Length", mapOf("dots" to arg), offset, m.value.length))
                }
                rawCmd == "PQ" -> {
                    copies = arg.substringBefore(',').toIntOrNull()?.coerceAtLeast(1) ?: 1
                    commands.add(ParsedCommand("^PQ", "Print Quantity", mapOf("copies" to "$copies"), offset, m.value.length))
                }
                rawCmd == "FS" -> {
                    pendingFieldType = "TEXT"
                    commands.add(ParsedCommand("^FS", "Field Separator", byteOffset = offset, rawLength = m.value.length))
                }
                rawCmd == "BC" || rawCmd == "BCN" -> {
                    pendingFieldType = "BARCODE"
                    commands.add(ParsedCommand("^$rawCmd", "Code 128 Barcode", mapOf("params" to arg), offset, m.value.length))
                }
                rawCmd == "BQN" || rawCmd == "BQ" -> {
                    pendingFieldType = "QR"
                    commands.add(ParsedCommand("^$rawCmd", "QR Code", mapOf("params" to arg), offset, m.value.length))
                }
                rawCmd == "FD" -> {
                    when (pendingFieldType) {
                        "BARCODE" -> barcodes.add(arg)
                        "QR" -> qrCodes.add(arg.removePrefix("LA,").removePrefix("QA,"))
                        else -> textLines.add(arg)
                    }
                    commands.add(ParsedCommand("^FD", "Field Data", mapOf("kind" to pendingFieldType, "data" to arg.take(64)), offset, m.value.length))
                }
                rawCmd.startsWith("A") -> {
                    commands.add(ParsedCommand("^$rawCmd", "Scalable/Bitmapped Font", mapOf("params" to arg), offset, m.value.length))
                }
                rawCmd == "GFA" || rawCmd == "GF" -> {
                    val clean = if (rawCmd == "GFA") arg.removePrefix(",") else arg.removePrefix("A,")
                    val parts = clean.split(",", limit = 4)
                    val totalBytes = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
                    val rowBytes = parts.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
                    val hexData = parts.getOrNull(3)?.trim().orEmpty()
                    if (totalBytes <= 0 || rowBytes <= 0 || totalBytes % rowBytes != 0) {
                        fatalError = "Invalid ^GFA header dimensions: total=$totalBytes, rowBytes=$rowBytes"
                        warnings.add(fatalError)
                        commands.add(ParsedCommand("^GFA", "Graphic Field (Invalid)", mapOf("total" to "$totalBytes", "rowBytes" to "$rowBytes"), offset, m.value.length, supported = false, warning = fatalError))
                    } else {
                        val decoded = decodeHexStrict(hexData)
                        if (decoded == null || decoded.size != totalBytes) {
                            fatalError = "Truncated or invalid hex in ^GFA: expected $totalBytes bytes, got ${decoded?.size ?: -1}"
                            warnings.add(fatalError)
                            commands.add(ParsedCommand("^GFA", "Graphic Field (Corrupt)", mapOf("expected" to "$totalBytes", "actual" to "${decoded?.size ?: -1}"), offset, m.value.length, supported = false, warning = fatalError))
                        } else {
                            val hPx = totalBytes / rowBytes
                            val wPx = rowBytes * 8
                            val bmp = if (decodeBitmaps) {
                                VirtualPrinterOutputRenderer.decodePackedBitsToBitmap(wPx, hPx, rowBytes, decoded, invertBits = false)
                            } else null
                            rasters.add(DecodedRasterImage(wPx, hPx, rowBytes, decoded, bmp, "^GFA"))
                            if (wPx > widthPx) widthPx = wPx
                            heightPx += hPx
                            commands.add(ParsedCommand("^GFA", "Graphic Field ASCII", mapOf("widthPx" to "$wPx", "heightPx" to "$hPx", "bytes" to "$totalBytes"), offset, m.value.length))
                        }
                    }
                }
                else -> {
                    val msg = "Unsupported ZPL command ^$rawCmd at offset $offset"
                    warnings.add(msg)
                    commands.add(ParsedCommand("^$rawCmd", "Unsupported ZPL Command", mapOf("arg" to arg.take(32)), offset, m.value.length, supported = false, warning = msg))
                }
            }
        }

        if (!hasXa) { fatalError = fatalError ?: "Missing ^XA start delimiter"; warnings.add("Missing ^XA start delimiter") }
        if (!hasXz) { fatalError = fatalError ?: "Missing ^XZ end delimiter"; warnings.add("Missing ^XZ end delimiter") }

        return ParsedCommandStream(
            protocol = PrinterProtocol.ZPL,
            commands = commands,
            warnings = warnings,
            decodedRasters = rasters,
            textLines = textLines,
            barcodes = barcodes,
            qrCodes = qrCodes,
            widthPx = widthPx,
            heightPx = heightPx,
            copies = copies,
            isValid = fatalError == null && hasXa && hasXz,
            errorSummary = fatalError
        )
    }

    internal fun decodeHexStrict(hex: String): ByteArray? {
        val clean = hex.replace(Regex("""\s+"""), "")
        if (clean.length % 2 != 0) return null
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(clean[i * 2], 16)
            val lo = Character.digit(clean[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}

object CpclCommandParser {
    fun parse(data: ByteArray, decodeBitmaps: Boolean = true): ParsedCommandStream {
        if (data.isEmpty()) {
            return ParsedCommandStream(PrinterProtocol.CPCL, emptyList(), listOf("Empty CPCL payload."), isValid = false, errorSummary = "Empty payload")
        }
        val lines = data.toString(Charsets.US_ASCII).replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val commands = mutableListOf<ParsedCommand>()
        val warnings = mutableListOf<String>()
        val rasters = mutableListOf<DecodedRasterImage>()
        val textLines = mutableListOf<String>()
        val barcodes = mutableListOf<String>()
        val qrCodes = mutableListOf<String>()

        var hasHeader = false
        var hasPrint = false
        var copies = 1
        var labelHeightPx = 0
        var maxWidthPx = 0
        var fatalError: String? = null
        var offset = 0

        lines.forEach { rawLine ->
            val line = rawLine.trim()
            val curOffset = offset
            offset += rawLine.length + 1
            if (line.isEmpty()) return@forEach

            val tokens = line.split(Regex("""\s+"""))
            when (tokens[0].uppercase()) {
                "!" -> {
                    if (tokens.size >= 6) {
                        hasHeader = true
                        labelHeightPx = tokens[4].toIntOrNull() ?: 0
                        copies = tokens[5].toIntOrNull()?.coerceAtLeast(1) ?: 1
                        commands.add(ParsedCommand("!", "CPCL Header", mapOf("hRes" to tokens[2], "vRes" to tokens[3], "height" to "$labelHeightPx", "qty" to "$copies"), curOffset, line.length))
                    } else {
                        fatalError = "Malformed CPCL header: '$line'"
                        warnings.add(fatalError)
                        commands.add(ParsedCommand("!", "CPCL Header (Malformed)", byteOffset = curOffset, rawLength = line.length, supported = false, warning = fatalError))
                    }
                }
                "EG" -> {
                    if (tokens.size < 6) {
                        fatalError = "Malformed CPCL EG command"
                        warnings.add(fatalError)
                    } else {
                        val widthBytes = tokens[1].toIntOrNull() ?: 0
                        val heightPx = tokens[2].toIntOrNull() ?: 0
                        val hexData = tokens[5]
                        val expectedBytes = widthBytes * heightPx
                        val decoded = ZplCommandParser.decodeHexStrict(hexData)
                        if (widthBytes <= 0 || heightPx <= 0 || decoded == null || decoded.size != expectedBytes) {
                            fatalError = "Invalid/truncated CPCL EG payload: expected $expectedBytes bytes, got ${decoded?.size ?: -1}"
                            warnings.add(fatalError)
                            commands.add(ParsedCommand("EG", "Expanded Graphics (Invalid)", mapOf("expected" to "$expectedBytes", "actual" to "${decoded?.size ?: -1}"), curOffset, line.length, supported = false, warning = fatalError))
                        } else {
                            val wPx = widthBytes * 8
                            val bmp = if (decodeBitmaps) {
                                VirtualPrinterOutputRenderer.decodePackedBitsToBitmap(wPx, heightPx, widthBytes, decoded, invertBits = false)
                            } else null
                            rasters.add(DecodedRasterImage(wPx, heightPx, widthBytes, decoded, bmp, "EG"))
                            if (wPx > maxWidthPx) maxWidthPx = wPx
                            commands.add(ParsedCommand("EG", "Expanded Graphics", mapOf("widthPx" to "$wPx", "heightPx" to "$heightPx", "bytes" to "$expectedBytes"), curOffset, line.length))
                        }
                    }
                }
                "TEXT", "T" -> {
                    val txt = if (tokens.size > 5) tokens.drop(5).joinToString(" ") else line
                    textLines.add(txt)
                    commands.add(ParsedCommand("TEXT", "Draw Text", mapOf("text" to txt), curOffset, line.length))
                }
                "BARCODE", "B" -> {
                    if (tokens.getOrNull(1)?.uppercase() == "QR") {
                        qrCodes.add(line)
                        commands.add(ParsedCommand("B QR", "QR Code", mapOf("raw" to line), curOffset, line.length))
                    } else {
                        barcodes.add(tokens.lastOrNull().orEmpty())
                        commands.add(ParsedCommand("BARCODE", "Barcode", mapOf("data" to tokens.lastOrNull().orEmpty()), curOffset, line.length))
                    }
                }
                "FORM" -> commands.add(ParsedCommand("FORM", "Form Feed", byteOffset = curOffset, rawLength = line.length))
                "PRINT" -> {
                    hasPrint = true
                    commands.add(ParsedCommand("PRINT", "Print Label", byteOffset = curOffset, rawLength = line.length))
                }
                "ENDQR", "MA," -> commands.add(ParsedCommand(tokens[0], "QR Data", mapOf("data" to line), curOffset, line.length))
                else -> {
                    val msg = "Unsupported CPCL command '${tokens[0]}' at offset $curOffset"
                    warnings.add(msg)
                    commands.add(ParsedCommand(tokens[0], "Unsupported CPCL Command", mapOf("raw" to line.take(40)), curOffset, line.length, supported = false, warning = msg))
                }
            }
        }

        if (!hasHeader) { fatalError = fatalError ?: "Missing CPCL '!' header"; warnings.add("Missing CPCL '!' header") }
        if (!hasPrint) { fatalError = fatalError ?: "Missing CPCL PRINT command"; warnings.add("Missing CPCL PRINT command") }

        return ParsedCommandStream(
            protocol = PrinterProtocol.CPCL,
            commands = commands,
            warnings = warnings,
            decodedRasters = rasters,
            textLines = textLines,
            barcodes = barcodes,
            qrCodes = qrCodes,
            widthPx = maxWidthPx,
            heightPx = labelHeightPx,
            copies = copies,
            isValid = fatalError == null && hasHeader && hasPrint,
            errorSummary = fatalError
        )
    }
}

object VirtualProtocolParserRouter {
    fun parse(protocol: PrinterProtocol, rawBytes: ByteArray, decodeBitmaps: Boolean = true): ParsedCommandStream =
        when (protocol) {
            PrinterProtocol.ESC_POS, PrinterProtocol.RAW_JETDIRECT -> EscPosCommandParser.parse(rawBytes, decodeBitmaps)
            PrinterProtocol.TSPL -> TsplCommandParser.parse(rawBytes, decodeBitmaps)
            PrinterProtocol.ZPL -> ZplCommandParser.parse(rawBytes, decodeBitmaps)
            PrinterProtocol.CPCL -> CpclCommandParser.parse(rawBytes, decodeBitmaps)
            else -> ParsedCommandStream(
                protocol = protocol,
                commands = listOf(ParsedCommand("PDF/SYS", "System Print Payload", mapOf("bytes" to "${rawBytes.size}"))),
                isValid = rawBytes.isNotEmpty()
            )
        }
}
