package com.example.ui.studio

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.HashUtils
import com.example.core.database.CandidateProfileEntity
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionCard
import androidx.compose.ui.graphics.ImageBitmap
import com.example.ui.components.StatusBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_LOCAL_IMAGE_PX = 512

private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDimPx: Int): Int {
    var inSampleSize = 1
    while (rawWidth / inSampleSize > maxDimPx || rawHeight / inSampleSize > maxDimPx) {
        inSampleSize *= 2
    }
    return inSampleSize
}

@Composable
internal fun LocalFileImage(
    path: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = if (path.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (!file.exists()) return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_LOCAL_IMAGE_PX)
                    }
                    BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    bitmap?.let { img ->
        Image(
            bitmap = img,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}

/**
 * Copies a zero-permission PickVisualMedia URI into local app-private storage (no Firebase Storage)
 * on [Dispatchers.IO] so large photos never block the UI thread.
 */
internal suspend fun copyPickedImageToLocal(
    context: Context,
    uri: Uri,
    subDir: String,
    prefix: String
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dir = File(context.filesDir, subDir).apply { mkdirs() }
        val target = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return@withContext null
        target.absolutePath
    }.getOrNull()
}

@Composable
fun CandidateProfileScreen(
    profiles: List<CandidateProfileEntity>,
    onSaveProfile: (CandidateProfileEntity) -> Unit,
    onDeleteProfile: (CandidateProfileEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CandidateProfileEntity?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<CandidateProfileEntity?>(null) }

    BackHandler(enabled = showForm) {
        showForm = false
        editing = null
    }

    var candidateName by remember(editing?.id, showForm) { mutableStateOf(editing?.candidateNameBn.orEmpty()) }
    var photoPath by remember(editing?.id, showForm) { mutableStateOf(editing?.photoLocalPath.orEmpty()) }
    var partyName by remember(editing?.id, showForm) { mutableStateOf(editing?.partyNameBn.orEmpty()) }
    var partyLogoPath by remember(editing?.id, showForm) { mutableStateOf(editing?.partyLogoLocalPath.orEmpty()) }
    var symbol by remember(editing?.id, showForm) { mutableStateOf(editing?.electionSymbolBn.orEmpty()) }
    var electionName by remember(editing?.id, showForm) { mutableStateOf(editing?.electionNameBn.orEmpty()) }
    var constituency by remember(editing?.id, showForm) { mutableStateOf(editing?.constituencyBn.orEmpty()) }
    var position by remember(editing?.id, showForm) { mutableStateOf(editing?.positionBn.orEmpty()) }
    var biography by remember(editing?.id, showForm) { mutableStateOf(editing?.biographyBn.orEmpty()) }
    var verifiedInfo by remember(editing?.id, showForm) { mutableStateOf(editing?.verifiedPublicInfoBn.orEmpty()) }
    var sourceRef by remember(editing?.id, showForm) { mutableStateOf(editing?.sourceReference.orEmpty()) }

    val candidatePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                copyPickedImageToLocal(context, uri, "candidate_media", "candidate")?.let { photoPath = it }
            }
        }
    }

    val partyLogoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                copyPickedImageToLocal(context, uri, "candidate_media", "party_logo")?.let { partyLogoPath = it }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(title = "পৃথক প্রার্থী তথ্য প্রোফাইল") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "এই অংশটি ব্যক্তিগত ভোটার রেকর্ড থেকে সম্পূর্ণ আলাদা। এখানে কেবল ব্যবহারকারী-প্রদত্ত ও যাচাইকৃত পাবলিক তথ্য স্থানীয়ভাবে সংরক্ষিত হয়।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        editing = null
                        showForm = !showForm
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("toggle_candidate_form_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text(if (showForm && editing == null) " ফর্ম লুকান" else " নতুন প্রার্থী প্রোফাইল যোগ করুন")
                }
            }
        }

        if (showForm) {
            item {
                SectionCard(title = if (editing != null) "প্রার্থী প্রোফাইল সম্পাদনা" else "নতুন প্রার্থী প্রোফাইল") {
                    OutlinedTextField(
                        value = candidateName,
                        onValueChange = { candidateName = it },
                        label = { Text("প্রার্থীর নাম (বাংলা) *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("candidate_name_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                candidatePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = null)
                            Text(" প্রার্থীর ছবি")
                        }
                        OutlinedButton(
                            onClick = {
                                partyLogoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Text(" দলের লোগো")
                        }
                    }
                    if (photoPath.isNotBlank() || partyLogoPath.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (photoPath.isNotBlank()) {
                                LocalFileImage(
                                    path = photoPath,
                                    contentDescription = "প্রার্থীর নির্বাচিত ছবি",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                )
                            }
                            if (partyLogoPath.isNotBlank()) {
                                LocalFileImage(
                                    path = partyLogoPath,
                                    contentDescription = "দলের নির্বাচিত লোগো",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(partyName, { partyName = it }, label = { Text("রাজনৈতিক দল / স্বতন্ত্র") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(symbol, { symbol = it }, label = { Text("নির্বাচনী প্রতীক") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(electionName, { electionName = it }, label = { Text("নির্বাচনের নাম") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(constituency, { constituency = it }, label = { Text("আসন / ওয়ার্ড") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(position, { position = it }, label = { Text("পদবি") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(biography, { biography = it }, label = { Text("সংক্ষিপ্ত পাবলিক জীবনী") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(verifiedInfo, { verifiedInfo = it }, label = { Text("যাচাইকৃত পাবলিক তথ্য") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(sourceRef, { sourceRef = it }, label = { Text("তথ্যের উৎস / রেফারেন্স") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { editing = null; showForm = false },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("বাতিল") }
                        Button(
                            onClick = {
                                onSaveProfile(
                                    CandidateProfileEntity(
                                        id = editing?.id ?: 0L,
                                        candidateNameBn = candidateName.trim(),
                                        photoLocalPath = photoPath,
                                        partyNameBn = partyName.trim(),
                                        partyLogoLocalPath = partyLogoPath,
                                        electionSymbolBn = symbol.trim(),
                                        electionNameBn = electionName.trim(),
                                        constituencyBn = constituency.trim(),
                                        positionBn = position.trim(),
                                        biographyBn = biography.trim(),
                                        verifiedPublicInfoBn = verifiedInfo.trim(),
                                        sourceReference = sourceRef.trim(),
                                        createdByUid = editing?.createdByUid ?: "local"
                                    )
                                )
                                editing = null
                                showForm = false
                            },
                            enabled = candidateName.isNotBlank(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_candidate_button")
                        ) { Text("সংরক্ষণ") }
                    }
                }
            }
        }

        if (profiles.isEmpty() && !showForm) {
            item {
                EmptyStateView(
                    title = "কোনো প্রার্থী প্রোফাইল নেই",
                    subtitle = "অ্যাপ নিজে থেকে কোনো প্রার্থীর তথ্য তৈরি করে না। প্রয়োজন হলে উপরের বোতামে ক্লিক করে যাচাইকৃত পাবলিক তথ্য যোগ করুন।"
                )
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                SectionCard(
                    title = profile.candidateNameBn,
                    trailing = {
                        StatusBadge(
                            label = profile.electionSymbolBn.ifBlank { "প্রার্থী" },
                            tone = BadgeTone.INFO
                        )
                    }
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (profile.photoLocalPath.isNotBlank()) {
                            LocalFileImage(
                                path = profile.photoLocalPath,
                                contentDescription = profile.candidateNameBn,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            if (profile.partyNameBn.isNotBlank()) {
                                Text("দল: ${profile.partyNameBn}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            }
                            if (profile.electionNameBn.isNotBlank() || profile.positionBn.isNotBlank()) {
                                Text("${profile.positionBn} • ${profile.electionNameBn}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (profile.constituencyBn.isNotBlank()) {
                                Text("এলাকা/আসন: ${profile.constituencyBn}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (profile.biographyBn.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(profile.biographyBn, style = MaterialTheme.typography.bodySmall)
                    }
                    if (profile.sourceReference.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("উৎস: ${profile.sourceReference}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "সর্বশেষ হালনাগাদ: ${HashUtils.formatTimestampBn(profile.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editing = profile; showForm = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null)
                            Text(" সম্পাদনা")
                        }
                        OutlinedButton(
                            onClick = { confirmDelete = profile },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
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

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("প্রার্থী প্রোফাইল মুছে ফেলবেন?") },
            text = { Text("${target.candidateNameBn} স্থানীয় ডেটাবেস থেকে মুছে যাবে।") },
            confirmButton = {
                TextButton(onClick = { onDeleteProfile(target); confirmDelete = null }) { Text("মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("বাতিল") }
            }
        )
    }
}
