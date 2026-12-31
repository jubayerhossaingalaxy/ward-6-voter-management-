package com.example.printer.virtual

import com.example.printer.domain.PrinterProtocol
import java.io.ByteArrayOutputStream

/**
 * Deterministic byte-level ESC/POS parser and printer state machine.
 * Handles all commands emitted by UniversalPrintRenderer plus common standard commands,
 * explicitly flagging unsupported, malformed, truncated, or oversized payloads.
 */
object EscPosCommandParser {

    const val MAX_RASTER_DIMENSION_PX = 4096

    fun parse(data: ByteArray, decodeBitmaps: Boolean = true): ParsedCommandStream {
        if (data.isEmpty()) {
            return ParsedCommandStream(
                protocol = PrinterProtocol.ESC_POS,
                commands = emptyList(),
                warnings = listOf("Empty ESC/POS payload."),
                isValid = false,
                errorSummary = "Empty payload"
            )
        }

        val commands = mutableListOf<ParsedCommand>()
        val warnings = mutableListOf<String>()
        val rasters = mutableListOf<DecodedRasterImage>()
        val textLines = mutableListOf<String>()
        val barcodes = mutableListOf<String>()
        val qrCodes = mutableListOf<String>()
        val textBuffer = ByteArrayOutputStream()

        // Printer state machine
        var alignment = "LEFT"
        var bold = false
        var underline = 0
        var charSize = "1x1"
        var maxWidthPx = 0
        var totalHeightPx = 0
        var fatalError: String? = null

        fun flushText(offset: Int) {
            if (textBuffer.size() > 0) {
                val str = textBuffer.toByteArray().toString(Charsets.UTF_8)
                if (str.isNotEmpty()) {
                    textLines.add(str)
                    commands.add(
                        ParsedCommand(
                            opcode = "TEXT",
                            name = "Print Text",
                            params = mapOf(
                                "text" to str.take(64),
                                "align" to alignment,
                                "bold" to bold.toString(),
                                "underline" to underline.toString(),
                                "size" to charSize
                            ),
                            byteOffset = (offset - textBuffer.size()).coerceAtLeast(0),
                            rawLength = textBuffer.size(),
                            supported = true
                        )
                    )
                }
                textBuffer.reset()
            }
        }

        var i = 0
        while (i < data.size) {
            val b = data[i].toInt() and 0xFF
            when (b) {
                0x1B -> { // ESC
                    flushText(i)
                    if (i + 1 >= data.size) {
                        val msg = "Truncated ESC sequence at offset $i"
                        warnings.add(msg)
                        commands.add(ParsedCommand("ESC ?", "Truncated ESC", byteOffset = i, rawLength = 1, supported = false, warning = msg))
                        fatalError = msg
                        break
                    }
                    val cmd = data[i + 1].toInt() and 0xFF
                    when (cmd) {
                        0x40 -> { // ESC @ Initialize
                            alignment = "LEFT"; bold = false; underline = 0; charSize = "1x1"
                            commands.add(ParsedCommand("ESC @", "Initialize Printer", byteOffset = i, rawLength = 2))
                            i += 2
                        }
                        0x61 -> { // ESC a n Alignment
                            if (i + 2 >= data.size) {
                                val msg = "Truncated ESC a at offset $i"
                                warnings.add(msg); fatalError = msg; break
                            }
                            val n = data[i + 2].toInt() and 0xFF
                            alignment = when (n) {
                                0, 48 -> "LEFT"
                                1, 49 -> "CENTER"
                                2, 50 -> "RIGHT"
                                else -> "UNKNOWN($n)"
                            }
                            commands.add(ParsedCommand("ESC a", "Justification", mapOf("align" to alignment, "raw" to "$n"), i, 3, supported = n in setOf(0, 1, 2, 48, 49, 50)))
                            if (alignment.startsWith("UNKNOWN")) warnings.add("Unknown ESC a alignment $n at offset $i")
                            i += 3
                        }
                        0x45 -> { // ESC E n Bold
                            if (i + 2 >= data.size) { fatalError = "Truncated ESC E at $i"; warnings.add(fatalError); break }
                            bold = (data[i + 2].toInt() and 1) == 1
                            commands.add(ParsedCommand("ESC E", "Emphasized (Bold)", mapOf("enabled" to bold.toString()), i, 3))
                            i += 3
                        }
                        0x2D -> { // ESC - n Underline
                            if (i + 2 >= data.size) { fatalError = "Truncated ESC - at $i"; warnings.add(fatalError); break }
                            underline = data[i + 2].toInt() and 0xFF
                            commands.add(ParsedCommand("ESC -", "Underline Mode", mapOf("mode" to "$underline"), i, 3))
                            i += 3
                        }
                        0x64 -> { // ESC d n Feed lines
                            if (i + 2 >= data.size) { fatalError = "Truncated ESC d at $i"; warnings.add(fatalError); break }
                            val lines = data[i + 2].toInt() and 0xFF
                            commands.add(ParsedCommand("ESC d", "Print & Feed Lines", mapOf("lines" to "$lines"), i, 3))
                            i += 3
                        }
                        0x70 -> { // ESC p m t1 t2 Cash Drawer Pulse
                            if (i + 4 >= data.size) { fatalError = "Truncated ESC p at $i"; warnings.add(fatalError); break }
                            commands.add(
                                ParsedCommand(
                                    "ESC p",
                                    "Cash Drawer Pulse",
                                    mapOf(
                                        "pin" to "${data[i + 2].toInt() and 0xFF}",
                                        "t1" to "${data[i + 3].toInt() and 0xFF}",
                                        "t2" to "${data[i + 4].toInt() and 0xFF}"
                                    ),
                                    i,
                                    5
                                )
                            )
                            i += 5
                        }
                        else -> {
                            val opcode = "ESC 0x${cmd.toString(16).uppercase().padStart(2, '0')}"
                            val msg = "Unsupported command $opcode at offset $i"
                            warnings.add(msg)
                            commands.add(ParsedCommand(opcode, "Unsupported ESC Command", byteOffset = i, rawLength = 2, supported = false, warning = msg))
                            i += 2
                        }
                    }
                }

                0x1D -> { // GS
                    flushText(i)
                    if (i + 1 >= data.size) {
                        val msg = "Truncated GS sequence at offset $i"
                        warnings.add(msg); fatalError = msg; break
                    }
                    val cmd = data[i + 1].toInt() and 0xFF
                    when (cmd) {
                        0x21 -> { // GS ! n Char size
                            if (i + 2 >= data.size) { fatalError = "Truncated GS ! at $i"; warnings.add(fatalError); break }
                            val n = data[i + 2].toInt() and 0xFF
                            val w = ((n ushr 4) and 0x07) + 1
                            val h = (n and 0x07) + 1
                            charSize = "${w}x${h}"
                            commands.add(ParsedCommand("GS !", "Character Size", mapOf("size" to charSize), i, 3))
                            i += 3
                        }
                        0x56 -> { // GS V m [n] Cut
                            if (i + 2 >= data.size) { fatalError = "Truncated GS V at $i"; warnings.add(fatalError); break }
                            val m = data[i + 2].toInt() and 0xFF
                            val hasFeedParam = m in setOf(65, 66)
                            if (hasFeedParam && i + 3 >= data.size) {
                                fatalError = "Truncated GS V feed byte at $i"; warnings.add(fatalError); break
                            }
                            val feed = if (hasFeedParam) data[i + 3].toInt() and 0xFF else 0
                            val len = if (hasFeedParam) 4 else 3
                            val cutType = when (m) {
                                0, 48 -> "FULL"
                                1, 49 -> "PARTIAL"
                                65 -> "FEED_AND_FULL"
                                66 -> "FEED_AND_PARTIAL"
                                else -> "MODE_$m"
                            }
                            commands.add(ParsedCommand("GS V", "Cut Paper", mapOf("type" to cutType, "feed" to "$feed"), i, len))
                            i += len
                        }
                        0x76 -> { // GS v 0 m xL xH yL yH d1..dk
                            if (i + 7 >= data.size || (data[i + 2].toInt() and 0xFF) != 0x30) {
                                val msg = "Malformed/truncated GS v 0 header at offset $i"
                                warnings.add(msg); fatalError = msg
                                commands.add(ParsedCommand("GS v 0", "Raster Bit Image (Invalid)", byteOffset = i, rawLength = minOf(8, data.size - i), supported = false, warning = msg))
                                break
                            }
                            val mode = data[i + 3].toInt() and 0xFF
                            val xL = data[i + 4].toInt() and 0xFF
                            val xH = data[i + 5].toInt() and 0xFF
                            val yL = data[i + 6].toInt() and 0xFF
                            val yH = data[i + 7].toInt() and 0xFF
                            val widthBytes = xL + (xH shl 8)
                            val heightPx = yL + (yH shl 8)
                            val widthPx = widthBytes * 8
                            val expectedLen = widthBytes * heightPx
                            val dataStart = i + 8

                            if (widthBytes <= 0 || heightPx <= 0 || widthPx > MAX_RASTER_DIMENSION_PX || heightPx > MAX_RASTER_DIMENSION_PX) {
                                val msg = "Invalid/oversized GS v 0 dimensions: ${widthPx}x${heightPx}px at offset $i"
                                warnings.add(msg); fatalError = msg
                                commands.add(ParsedCommand("GS v 0", "Raster Bit Image (Invalid Size)", mapOf("w" to "$widthPx", "h" to "$heightPx"), i, 8, supported = false, warning = msg))
                                break
                            }
                            if (dataStart + expectedLen > data.size) {
                                val available = (data.size - dataStart).coerceAtLeast(0)
                                val msg = "Truncated GS v 0 raster data: expected $expectedLen bytes, got $available"
                                warnings.add(msg); fatalError = msg
                                commands.add(ParsedCommand("GS v 0", "Raster Bit Image (Truncated)", mapOf("expected" to "$expectedLen", "actual" to "$available"), i, 8 + available, supported = false, warning = msg))
                                break
                            }

                            val packed = data.copyOfRange(dataStart, dataStart + expectedLen)
                            val bmp = if (decodeBitmaps) {
                                VirtualPrinterOutputRenderer.decodePackedBitsToBitmap(widthPx, heightPx, widthBytes, packed, invertBits = false)
                            } else null
                            rasters.add(DecodedRasterImage(widthPx, heightPx, widthBytes, packed, bmp, "GS v 0"))
                            if (widthPx > maxWidthPx) maxWidthPx = widthPx
                            totalHeightPx += heightPx
                            commands.add(
                                ParsedCommand(
                                    "GS v 0",
                                    "Raster Bit Image",
                                    mapOf("mode" to "$mode", "widthBytes" to "$widthBytes", "widthPx" to "$widthPx", "heightPx" to "$heightPx", "bytes" to "$expectedLen"),
                                    i,
                                    8 + expectedLen
                                )
                            )
                            i = dataStart + expectedLen
                        }
                        0x6B -> { // GS k barcode
                            if (i + 2 >= data.size) { fatalError = "Truncated GS k at $i"; warnings.add(fatalError); break }
                            val type = data[i + 2].toInt() and 0xFF
                            if (type >= 65) { // length-prefixed
                                if (i + 3 >= data.size) { fatalError = "Truncated GS k length at $i"; warnings.add(fatalError); break }
                                val len = data[i + 3].toInt() and 0xFF
                                val end = minOf(i + 4 + len, data.size)
                                val value = data.copyOfRange(i + 4, end).toString(Charsets.US_ASCII)
                                barcodes.add("TYPE_$type:$value")
                                commands.add(ParsedCommand("GS k", "Barcode", mapOf("type" to "$type", "data" to value), i, end - i))
                                i = end
                            } else { // NUL-terminated
                                var end = i + 3
                                while (end < data.size && data[end] != 0x00.toByte()) end++
                                val value = data.copyOfRange(i + 3, end).toString(Charsets.US_ASCII)
                                barcodes.add("TYPE_$type:$value")
                                val consumed = if (end < data.size) (end - i + 1) else (end - i)
                                commands.add(ParsedCommand("GS k", "Barcode", mapOf("type" to "$type", "data" to value), i, consumed))
                                i += consumed
                            }
                        }
                        0x28 -> { // GS ( k pL pH cn fn ... (QR / 2D)
                            if (i + 5 >= data.size) { fatalError = "Truncated GS ( at $i"; warnings.add(fatalError); break }
                            val sub = data[i + 2].toInt() and 0xFF
                            val pL = data[i + 3].toInt() and 0xFF
                            val pH = data[i + 4].toInt() and 0xFF
                            val pLen = pL + (pH shl 8)
                            val payloadStart = i + 5
                            val payloadEnd = minOf(payloadStart + pLen, data.size)
                            if (sub == 0x6B && payloadStart + 3 <= payloadEnd) {
                                val cn = data[payloadStart].toInt() and 0xFF
                                val fn = data[payloadStart + 1].toInt() and 0xFF
                                if (cn == 49 && fn == 80 && payloadStart + 3 < payloadEnd) {
                                    val qrText = data.copyOfRange(payloadStart + 3, payloadEnd).toString(Charsets.UTF_8)
                                    qrCodes.add(qrText)
                                }
                                commands.add(ParsedCommand("GS ( k", "QR / 2D Code", mapOf("cn" to "$cn", "fn" to "$fn", "len" to "$pLen"), i, payloadEnd - i))
                            } else {
                                val msg = "Unsupported GS ( subcommand 0x${sub.toString(16)} at offset $i"
                                warnings.add(msg)
                                commands.add(ParsedCommand("GS (", "Unsupported GS ( Command", byteOffset = i, rawLength = payloadEnd - i, supported = false, warning = msg))
                            }
                            i = payloadEnd
                        }
                        else -> {
                            val opcode = "GS 0x${cmd.toString(16).uppercase().padStart(2, '0')}"
                            val msg = "Unsupported command $opcode at offset $i"
                            warnings.add(msg)
                            commands.add(ParsedCommand(opcode, "Unsupported GS Command", byteOffset = i, rawLength = 2, supported = false, warning = msg))
                            i += 2
                        }
                    }
                }

                0x10 -> { // DLE EOT n status request
                    flushText(i)
                    if (i + 2 < data.size && (data[i + 1].toInt() and 0xFF) == 0x04) {
                        val n = data[i + 2].toInt() and 0xFF
                        commands.add(ParsedCommand("DLE EOT", "Real-Time Status Request", mapOf("n" to "$n"), i, 3))
                        i += 3
                    } else {
                        val msg = "Unsupported/truncated DLE sequence at offset $i"
                        warnings.add(msg)
                        commands.add(ParsedCommand("DLE", "Unsupported DLE", byteOffset = i, rawLength = 1, supported = false, warning = msg))
                        i++
                    }
                }

                0x0A -> { // LF
                    flushText(i)
                    commands.add(ParsedCommand("LF", "Line Feed", byteOffset = i, rawLength = 1))
                    i++
                }

                0x0D -> { // CR
                    i++
                }

                else -> {
                    if (b < 0x20 && b != 0x09) {
                        flushText(i)
                        val msg = "Unexpected control byte 0x${b.toString(16).uppercase().padStart(2, '0')} at offset $i"
                        warnings.add(msg)
                        commands.add(ParsedCommand("CTRL", msg, byteOffset = i, rawLength = 1, supported = false, warning = msg))
                    } else {
                        textBuffer.write(b)
                    }
                    i++
                }
            }
        }
        flushText(data.size)

        val isValid = fatalError == null && commands.isNotEmpty()
        return ParsedCommandStream(
            protocol = PrinterProtocol.ESC_POS,
            commands = commands,
            warnings = warnings,
            decodedRasters = rasters,
            textLines = textLines,
            barcodes = barcodes,
            qrCodes = qrCodes,
            widthPx = maxWidthPx,
            heightPx = totalHeightPx,
            isValid = isValid,
            errorSummary = fatalError
        )
    }
}
