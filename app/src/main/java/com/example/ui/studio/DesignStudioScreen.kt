package com.example.ui.studio

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.HashUtils
import com.example.core.database.DocumentTemplateEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignStudioScreen(
    templates: List<DocumentTemplateEntity>,
    onSaveTemplate: (DocumentTemplateEntity) -> Unit,
    onDuplicateTemplate: (DocumentTemplateEntity) -> Unit,
    onDeleteTemplate: (DocumentTemplateEntity) -> Unit,
    onExportPdf: (DocumentTemplateEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editingTemplate by remember { mutableStateOf<DocumentTemplateEntity?>(null) }
    var isEditorOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<DocumentTemplateEntity?>(null) }

    BackHandler(enabled = isEditorOpen) {
        isEditorOpen = false
        editingTemplate = null
    }

    // Editor state + Undo/Redo stacks
    var title by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.titleBn ?: "নতুন প্রশাসনিক টেমপ্লেট") }
    var templateType by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.templateType ?: "ADMIN_NOTICE") }
    var pageSize by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(PageSizeOption.fromCode(editingTemplate?.pageSize ?: "A4")) }
    var orientation by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(OrientationOption.fromCode(editingTemplate?.orientation ?: "PORTRAIT")) }
    var customWidthMm by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf((editingTemplate?.customWidthMm ?: 210).toString()) }
    var customHeightMm by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf((editingTemplate?.customHeightMm ?: 297).toString()) }
    var marginDp by remember(editingTemplate?.id, isEditorOpen) { mutableFloatStateOf((editingTemplate?.marginDp ?: 24).toFloat()) }
    var borderEnabled by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.borderEnabled ?: true) }
    var headerText by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.headerTextBn ?: "৬ নং ওয়ার্ড • স্থানীয় সংকলন") }
    var footerText by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.footerTextBn ?: "স্থানীয়ভাবে তৈরি • নিরপেক্ষ প্রশাসনিক নথি") }
    var logoPath by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf(editingTemplate?.logoLocalPath.orEmpty()) }
    var elements by remember(editingTemplate?.id, isEditorOpen) {
        val decoded = editingTemplate?.let { TemplateElementsCodec.decode(it.elementsJson) }.orEmpty()
        mutableStateOf(if (decoded.isEmpty()) TemplateElementsCodec.defaultNeutralElements() else decoded)
    }
    var undoStack by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf<List<List<TemplateElement>>>(emptyList()) }
    var redoStack by remember(editingTemplate?.id, isEditorOpen) { mutableStateOf<List<List<TemplateElement>>>(emptyList()) }

    val applyElementsChange: (List<TemplateElement>) -> Unit = { updated ->
        undoStack = undoStack + listOf(elements)
        redoStack = emptyList()
        elements = updated
    }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                copyPickedImageToLocal(context, uri, "template_media", "logo")?.let { logoPath = it }
            }
        }
    }

    val buildCurrentEntity: () -> DocumentTemplateEntity = {
        DocumentTemplateEntity(
            id = editingTemplate?.id ?: 0L,
            titleBn = title.trim().ifBlank { "শিরোনামহীন টেমপ্লেট" },
            templateType = templateType,
            pageSize = pageSize.name,
            customWidthMm = customWidthMm.toIntOrNull()?.coerceIn(60, 420) ?: 210,
            customHeightMm = customHeightMm.toIntOrNull()?.coerceIn(80, 594) ?: 297,
            orientation = orientation.name,
            marginDp = marginDp.toInt().coerceIn(8, 60),
            backgroundHex = "FFFFFF",
            borderEnabled = borderEnabled,
            headerTextBn = headerText.trim(),
            footerTextBn = footerText.trim(),
            logoLocalPath = logoPath,
            elementsJson = TemplateElementsCodec.encode(elements),
            createdByUid = editingTemplate?.createdByUid ?: "local"
        )
    }

    if (isEditorOpen) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(
                    title = if (editingTemplate != null) "টেমপ্লেট সম্পাদনা" else "নতুন কাস্টম টেমপ্লেট",
                    trailing = {
                        TextButton(onClick = { isEditorOpen = false; editingTemplate = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("তালিকায় ফিরুন")
                        }
                    }
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("টেমপ্লেট শিরোনাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("studio_title_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("কাগজের আকার:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PageSizeOption.entries.forEach { opt ->
                            FilterChip(
                                selected = pageSize == opt,
                                onClick = { pageSize = opt },
                                label = { Text(opt.name) }
                            )
                        }
                    }
                    if (pageSize == PageSizeOption.CUSTOM) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customWidthMm,
                                onValueChange = { customWidthMm = it.filter(Char::isDigit).take(3) },
                                label = { Text("প্রস্থ (mm)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customHeightMm,
                                onValueChange = { customHeightMm = it.filter(Char::isDigit).take(3) },
                                label = { Text("উচ্চতা (mm)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("পৃষ্ঠার দিকনির্দেশনা:", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OrientationOption.entries.forEach { opt ->
                            FilterChip(
                                selected = orientation == opt,
                                onClick = { orientation = opt },
                                label = { Text(opt.labelBn) }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("চারপাশের বর্ডার চালু", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = borderEnabled, onCheckedChange = { borderEnabled = it })
                    }
                    Text("মার্জিন: ${HashUtils.toBengaliDigits(marginDp.toInt())} dp", style = MaterialTheme.typography.labelMedium)
                    Slider(value = marginDp, onValueChange = { marginDp = it }, valueRange = 8f..48f)
                    OutlinedTextField(headerText, { headerText = it }, label = { Text("হেডার টেক্সট") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(footerText, { footerText = it }, label = { Text("ফুটার টেক্সট") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Text(if (logoPath.isBlank()) " লোগো / ছবি নির্বাচন (Zero-Permission)" else " লোগো পরিবর্তন করুন")
                    }
                }
            }

            // Live Preview
            item {
                SectionCard(title = "লাইভ প্রিভিউ (${pageSize.name} • ${orientation.labelBn})") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(6.dp),
                        border = if (borderEnabled) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding((marginDp.toInt().coerceIn(8, 28)).dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (headerText.isNotBlank()) {
                                Text(
                                    text = headerText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (logoPath.isNotBlank()) {
                                LocalFileImage(
                                    path = logoPath,
                                    contentDescription = "টেমপ্লেট লোগো",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(6.dp))
                                )
                            }
                            elements.filter { it.visible }.forEach { el ->
                                val align = when (el.alignment) {
                                    TextAlignOption.LEFT -> TextAlign.Start
                                    TextAlignOption.CENTER -> TextAlign.Center
                                    TextAlignOption.RIGHT -> TextAlign.End
                                }
                                if (el.type == TemplateElementType.DIVIDER) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                } else {
                                    Text(
                                        text = el.content,
                                        fontSize = el.fontSizeSp.sp,
                                        fontWeight = if (el.bold) FontWeight.Bold else FontWeight.Normal,
                                        fontFamily = if (el.fontFamily == FontFamilyOption.BENGALI) MaterialTheme.typography.bodyMedium.fontFamily else FontFamily.SansSerif,
                                        textAlign = align,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (el.spacingBottomDp > 0) Spacer(Modifier.height(el.spacingBottomDp.dp))
                            }
                            if (footerText.isNotBlank()) {
                                HorizontalDivider()
                                Text(
                                    text = footerText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Undo/Redo & Add Element Toolbar
            item {
                SectionCard(title = "উপাদান যোগ ও সম্পাদনা (${HashUtils.toBengaliDigits(elements.size)}টি)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val prev = undoStack.lastOrNull() ?: return@OutlinedButton
                                redoStack = redoStack + listOf(elements)
                                undoStack = undoStack.dropLast(1)
                                elements = prev
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null)
                            Text(" Undo")
                        }
                        OutlinedButton(
                            onClick = {
                                val next = redoStack.lastOrNull() ?: return@OutlinedButton
                                undoStack = undoStack + listOf(elements)
                                redoStack = redoStack.dropLast(1)
                                elements = next
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = null)
                            Text(" Redo")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TemplateElementType.entries.forEach { t ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    applyElementsChange(
                                        elements + TemplateElement(
                                            type = t,
                                            content = when (t) {
                                                TemplateElementType.HEADING -> "নতুন শিরোনাম"
                                                TemplateElementType.SUBTITLE -> "নতুন উপ-শিরোনাম"
                                                TemplateElementType.BODY_TEXT -> "নতুন অনুচ্ছেদ লিখুন"
                                                else -> ""
                                            },
                                            fontSizeSp = if (t == TemplateElementType.HEADING) 18 else 13,
                                            bold = t == TemplateElementType.HEADING
                                        )
                                    )
                                },
                                label = { Text("+ ${t.labelBn}") }
                            )
                        }
                    }
                }
            }

            items(elements, key = { it.id }) { el ->
                val idx = elements.indexOfFirst { it.id == el.id }
                SectionCard(
                    title = "${HashUtils.toBengaliDigits(idx + 1)}. ${el.type.labelBn}",
                    trailing = {
                        Row {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val mutable = elements.toMutableList()
                                        val tmp = mutable[idx - 1]
                                        mutable[idx - 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        applyElementsChange(mutable)
                                    }
                                },
                                enabled = idx > 0
                            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "উপরে নিন") }
                            IconButton(
                                onClick = {
                                    if (idx < elements.lastIndex) {
                                        val mutable = elements.toMutableList()
                                        val tmp = mutable[idx + 1]
                                        mutable[idx + 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        applyElementsChange(mutable)
                                    }
                                },
                                enabled = idx < elements.lastIndex
                            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "নিচে নিন") }
                            IconButton(
                                onClick = {
                                    applyElementsChange(elements.map { if (it.id == el.id) it.copy(visible = !it.visible) else it })
                                }
                            ) {
                                Icon(
                                    if (el.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    contentDescription = "দৃশ্যমানতা টগল"
                                )
                            }
                            IconButton(
                                onClick = {
                                    applyElementsChange(elements.filterNot { it.id == el.id })
                                }
                            ) { Icon(Icons.Rounded.Delete, contentDescription = "উপাদান মুছুন") }
                        }
                    }
                ) {
                    if (el.type != TemplateElementType.DIVIDER) {
                        OutlinedTextField(
                            value = el.content,
                            onValueChange = { text ->
                                elements = elements.map { if (it.id == el.id) it.copy(content = text) else it }
                            },
                            label = { Text("বিষয়বস্তু") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = el.bold,
                                onClick = { applyElementsChange(elements.map { if (it.id == el.id) it.copy(bold = !it.bold) else it }) },
                                label = { Text("বোল্ড") }
                            )
                            TextAlignOption.entries.forEach { a ->
                                FilterChip(
                                    selected = el.alignment == a,
                                    onClick = { applyElementsChange(elements.map { if (it.id == el.id) it.copy(alignment = a) else it }) },
                                    label = { Text(a.labelBn) }
                                )
                            }
                        }
                        Text("ফন্ট আকার: ${HashUtils.toBengaliDigits(el.fontSizeSp)} sp", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = el.fontSizeSp.toFloat(),
                            onValueChange = { sz ->
                                elements = elements.map { if (it.id == el.id) it.copy(fontSizeSp = sz.toInt()) else it }
                            },
                            valueRange = 10f..28f
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onSaveTemplate(buildCurrentEntity())
                            isEditorOpen = false
                            editingTemplate = null
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_template_button")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Text(" সংরক্ষণ")
                    }
                    OutlinedButton(
                        onClick = {
                            val entity = buildCurrentEntity()
                            onSaveTemplate(entity)
                            onExportPdf(entity)
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("export_template_pdf_button")
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Text(" PDF রপ্তানি")
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
        return
    }

    // Template List Mode
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "কাস্টম ডকুমেন্ট ডিজাইন স্টুডিও") {
                Text(
                    "স্থানীয় Room ডেটাবেসে টেমপ্লেট সংরক্ষণ করুন — A4, A5, A6, কাস্টম আকার, পোর্ট্রেট ও ল্যান্ডস্কেপ PDF রপ্তানিসহ। কোনো ফাইল ক্লাউডে আপলোড হয় না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        editingTemplate = null
                        isEditorOpen = true
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("new_template_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text(" নতুন টেমপ্লেট তৈরি করুন")
                }
            }
        }
        if (templates.isEmpty()) {
            item {
                EmptyStateView(
                    title = "কোনো সংরক্ষিত টেমপ্লেট নেই",
                    subtitle = "উপরের বোতামে ক্লিক করে আপনার প্রথম নিরপেক্ষ বিজ্ঞপ্তি বা তথ্য টেমপ্লেট তৈরি করুন।"
                )
            }
        } else {
            items(templates, key = { it.id }) { tpl ->
                SectionCard(
                    title = tpl.titleBn,
                    trailing = { StatusBadge("${tpl.pageSize} • ${tpl.orientation}", BadgeTone.INFO) }
                ) {
                    Text(
                        "সর্বশেষ হালনাগাদ: ${HashUtils.formatTimestampBn(tpl.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editingTemplate = tpl; isEditorOpen = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null)
                            Text(" সম্পাদনা")
                        }
                        OutlinedButton(
                            onClick = { onDuplicateTemplate(tpl) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Text(" কপি")
                        }
                        OutlinedButton(
                            onClick = { onExportPdf(tpl) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                            Text(" PDF")
                        }
                        TextButton(
                            onClick = { confirmDelete = tpl },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null)
                            Text(" মুছুন")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    confirmDelete?.let { tpl ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("টেমপ্লেট মুছে ফেলবেন?") },
            text = { Text("${tpl.titleBn} স্থানীয়ভাবে মুছে যাবে।") },
            confirmButton = {
                TextButton(onClick = { onDeleteTemplate(tpl); confirmDelete = null }) { Text("মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("বাতিল") }
            }
        )
    }
}
