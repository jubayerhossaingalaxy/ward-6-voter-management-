package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.theme.AppIconSize
import com.example.ui.theme.AppRadius
import com.example.ui.theme.AppSpacing
import com.example.ui.theme.WardTheme

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String = "search_input"
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(placeholder) },
        leadingIcon = { Icon(AppIcons.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(AppIcons.Clear, contentDescription = "অনুসন্ধান পরিষ্কার করুন")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(AppRadius.medium),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}

@Composable
fun UserAvatar(
    displayName: String,
    modifier: Modifier = Modifier
) {
    val initials = displayName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().toString() }
        .ifBlank { "W6" }

    Box(
        modifier = modifier
            .size(AppSpacing.xxl + AppSpacing.lg)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
fun DestructiveButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    testTag: String? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError
        ),
        modifier = modifier
            .heightIn(min = AppSpacing.minTouchTarget)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
            Spacer(Modifier.width(AppSpacing.sm))
        }
        Text(label)
    }
}

@Composable
fun AppConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String = "বাতিল",
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (isDestructive) {
                Button(
                    onClick = onConfirm,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                ) { Text(confirmLabel) }
            } else {
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
                ) { Text(confirmLabel) }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)
            ) { Text(dismissLabel) }
        }
    )
}

@Composable
fun SuccessStateView(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val semantic = WardTheme.semantic
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(AppSpacing.xxl)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(AppSpacing.xxxl * 2)
                .clip(CircleShape)
                .background(semantic.successContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.Success,
                contentDescription = title,
                tint = semantic.success,
                modifier = Modifier.size(AppIconSize.extraLarge)
            )
        }
        Spacer(Modifier.height(AppSpacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(AppSpacing.xs))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(AppSpacing.lg))
            Button(onClick = onAction, modifier = Modifier.heightIn(min = AppSpacing.minTouchTarget)) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun PermissionGuard(
    allowed: Boolean,
    deniedContent: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    if (allowed) content() else deniedContent?.invoke()
}

@Composable
fun FilePickerCard(
    title: String,
    description: String,
    limitsHint: String,
    buttonLabel: String,
    enabled: Boolean,
    onPickClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "file_picker_button"
) {
    SectionCard(title = title, modifier = modifier) {
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(AppSpacing.sm))
        StatusBadge(label = limitsHint, tone = BadgeTone.INFO, icon = AppIcons.Storage)
        Spacer(Modifier.height(AppSpacing.md))
        Button(
            onClick = onPickClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSpacing.minTouchTarget)
                .testTag(testTag)
        ) {
            Icon(AppIcons.FileOpen, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
            Spacer(Modifier.width(AppSpacing.sm))
            Text(buttonLabel)
        }
    }
}

@Composable
fun ProcessingStatusCard(
    fileName: String,
    currentPage: Int,
    totalPages: Int,
    operationLabel: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (totalPages > 0) (currentPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f) else 0f
    Card(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(AppRadius.card),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(AppSpacing.xs / 4, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(AppSpacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = operationLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                StatusBadge(
                    label = if (totalPages > 0) "$currentPage / $totalPages" else "প্রস্তুত হচ্ছে",
                    tone = BadgeTone.INFO
                )
            }
            if (fileName.isNotBlank()) {
                Spacer(Modifier.height(AppSpacing.xs))
                Text(fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(AppSpacing.md))
            if (totalPages > 0) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(AppSpacing.md))
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSpacing.minTouchTarget)
                    .testTag("cancel_pdf_processing_button")
            ) {
                Icon(AppIcons.Cancel, contentDescription = null, modifier = Modifier.size(AppIconSize.medium))
                Spacer(Modifier.width(AppSpacing.sm))
                Text("প্রসেসিং বাতিল করুন")
            }
        }
    }
}
