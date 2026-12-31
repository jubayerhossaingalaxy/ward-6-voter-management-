package com.example.ui.ai

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.AsyncOperationState
import com.example.data.ai.AiTaskMode
import com.example.data.ai.BannerImageSize
import com.example.ui.components.BadgeTone
import com.example.ui.components.OfflineBanner
import com.example.ui.components.SectionCard
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    isOnline: Boolean,
    analysisState: AsyncOperationState,
    imageState: AsyncOperationState,
    generatedBitmap: Bitmap?,
    onAnalyze: (prompt: String, mode: AiTaskMode) -> Unit,
    onGenerateImage: (prompt: String, size: BannerImageSize) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf(AiTaskMode.HIGH_THINKING) }
    var imagePrompt by remember { mutableStateOf("Clean emerald green minimalist administrative notice header banner for Ward 6 Civic Document Archive, geometric lines, no text") }
    var selectedSize by remember { mutableStateOf(BannerImageSize.SIZE_1K) }

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("বুদ্ধিমত্তা বিশ্লেষণ") },
                icon = { Icon(Icons.Rounded.Psychology, contentDescription = null) }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("ব্যানার স্টুডিও") },
                icon = { Icon(Icons.Rounded.Image, contentDescription = null) }
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { OfflineBanner(visible = !isOnline) }
            item {
                StatusBadge(
                    label = "গোপনীয়তা সতর্কতা: কখনোই আসল NID বা ব্যক্তিগত ভোটার তথ্য AI-তে লিখবেন না।",
                    tone = BadgeTone.WARNING,
                    icon = Icons.Rounded.Security
                )
            }

            if (activeTab == 0) {
                item {
                    SectionCard(title = "Gemini AI বিশ্লেষণ মোড") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiTaskMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    label = { Text(mode.labelBn) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (selectedMode == AiTaskMode.HIGH_THINKING) {
                                "মডেল: ${selectedMode.modelLabel} (ThinkingLevel.HIGH — জটিল প্রশ্ন, PDF লেআউট ও আর্কিটেকচার বিশ্লেষণের জন্য)"
                            } else {
                                "মডেল: ${selectedMode.modelLabel} (Firebase AI Logic + App Check)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = { Text("আপনার প্রশাসনিক বা প্রযুক্তিগত প্রশ্ন লিখুন…") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onAnalyze(prompt, selectedMode) },
                            enabled = isOnline && prompt.isNotBlank() && analysisState !is AsyncOperationState.Loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("ai_analyze_button")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                            Text(" বিশ্লেষণ শুরু করুন")
                        }
                    }
                }
                item {
                    when (analysisState) {
                        is AsyncOperationState.Loading -> SectionCard(title = "চিন্তা ও বিশ্লেষণ চলছে…") {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("High Thinking মোডে বিস্তারিত যুক্তি তৈরিতে কিছুটা সময় লাগতে পারে।", style = MaterialTheme.typography.bodySmall)
                        }
                        is AsyncOperationState.Streaming -> SectionCard(title = "লাইভ উত্তর (Streaming)") {
                            Text(analysisState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        is AsyncOperationState.Success -> SectionCard(
                            title = "বিশ্লেষণ ফলাফল",
                            trailing = { StatusBadge(selectedMode.modelLabel, BadgeTone.SUCCESS) }
                        ) {
                            Text(analysisState.message, style = MaterialTheme.typography.bodyMedium)
                        }
                        is AsyncOperationState.Error -> SectionCard(title = "ত্রুটি") {
                            StatusBadge(analysisState.message, BadgeTone.ERROR)
                        }
                        AsyncOperationState.Idle -> {
                            SectionCard(title = "দ্রুত নমুনা প্রশ্ন") {
                                OutlinedButton(
                                    onClick = { prompt = "৩-কলাম বাংলা PDF-এ পাশের কলাম মার্জ হওয়া রোধ করার সেরা অ্যালগরিদম ব্যাখ্যা করুন।" },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { Text("৩-কলাম PDF লেআউট সমাধান জানুন") }
                            }
                        }
                    }
                }
            } else {
                item {
                    SectionCard(title = "প্রশাসনিক ব্যানার ও গ্রাফিক্স স্টুডিও") {
                        Text(
                            "মডেল: gemini-nano-banana-3 (নিরপেক্ষ প্রশাসনিক নোটিশ বা ডকুমেন্ট হেডার ব্যানার তৈরি করুন)।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("ছবির আকার (Resolution) নির্বাচন করুন:", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BannerImageSize.entries.forEach { size ->
                                FilterChip(
                                    selected = selectedSize == size,
                                    onClick = { selectedSize = size },
                                    label = { Text(size.label) },
                                    modifier = Modifier.testTag("img_size_${size.label}")
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = imagePrompt,
                            onValueChange = { imagePrompt = it },
                            label = { Text("ছবির বিবরণ (Prompt)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("ai_image_prompt_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { onGenerateImage(imagePrompt, selectedSize) },
                            enabled = isOnline && imagePrompt.isNotBlank() && imageState !is AsyncOperationState.Loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("ai_generate_image_button")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(" ${selectedSize.label} ব্যানার তৈরি করুন")
                        }
                    }
                }
                item {
                    when (imageState) {
                        is AsyncOperationState.Loading -> SectionCard(title = "ছবি তৈরি হচ্ছে…") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(10.dp))
                                Text("gemini-nano-banana-3 (${selectedSize.label}) — ৩০-৬০ সেকেন্ড সময় লাগতে পারে।", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is AsyncOperationState.Success -> {
                            if (generatedBitmap != null) {
                                SectionCard(
                                    title = "তৈরিকৃত ব্যানার (${selectedSize.label})",
                                    trailing = { StatusBadge("সফল", BadgeTone.SUCCESS) }
                                ) {
                                    Image(
                                        bitmap = generatedBitmap.asImageBitmap(),
                                        contentDescription = "তৈরিকৃত প্রশাসনিক ব্যানার",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 180.dp)
                                            .clip(RoundedCornerShape(14.dp)),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                        is AsyncOperationState.Error -> SectionCard(title = "ছবি তৈরি ব্যর্থ") {
                            StatusBadge(imageState.message, BadgeTone.ERROR)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
