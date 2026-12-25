package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MikuDefaults
import com.example.data.model.StudioCategory
import com.example.data.model.StudioTemplate
import com.example.ui.components.RichMarkdownText
import com.example.ui.components.SampleModeBanner
import com.example.ui.state.StudioRunnerState

@Composable
fun StudioScreen(
    isLiveAiEnabled: Boolean,
    activeTemplate: StudioTemplate?,
    runnerState: StudioRunnerState,
    onOpenTemplate: (StudioTemplate) -> Unit,
    onCloseTemplate: () -> Unit,
    onRunTemplate: (String, String) -> Unit,
    onSaveOutput: (StudioTemplate, String, String, String) -> Unit,
    onContinueInChat: (StudioTemplate, String, String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<StudioCategory?>(null) }

    val filteredTemplates = remember(selectedCategory) {
        if (selectedCategory == null) MikuDefaults.studioTemplates
        else MikuDefaults.studioTemplates.filter { it.category == selectedCategory }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.studio_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isLiveAiEnabled) {
                item { SampleModeBanner() }
            }

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_studio_1797845598489),
                            contentDescription = "Prompt studio banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xE80B1014), Color(0x9A0B1014), Color(0x280B1014))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "6 Precision Workflows",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(0xFFEBF3F5)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tap any card to draft structured specs, code reviews, rewrites, or meeting digests.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB8CFD6),
                                modifier = Modifier.fillMaxWidth(0.78f)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                        modifier = Modifier.testTag("studio_filter_all")
                    )
                    StudioCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                            modifier = Modifier.testTag("studio_filter_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            items(filteredTemplates, key = { it.id }) { template ->
                StudioTemplateCard(
                    template = template,
                    onClick = { onOpenTemplate(template) }
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (activeTemplate != null) {
        StudioRunnerSheet(
            template = activeTemplate,
            isLiveAiEnabled = isLiveAiEnabled,
            runnerState = runnerState,
            onDismiss = onCloseTemplate,
            onRun = onRunTemplate,
            onSaveOutput = { input, opt, out ->
                onSaveOutput(activeTemplate, input, opt, out)
            },
            onContinueInChat = { input, out ->
                onContinueInChat(activeTemplate, input, out)
            },
            onCopyFeedback = onCopyFeedback
        )
    }
}

@Composable
private fun StudioTemplateCard(
    template: StudioTemplate,
    onClick: () -> Unit
) {
    val accent = Color(template.accentHex)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_card_${template.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = templateIcon(template.id),
                        contentDescription = template.title,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = template.category.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open workflow",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioRunnerSheet(
    template: StudioTemplate,
    isLiveAiEnabled: Boolean,
    runnerState: StudioRunnerState,
    onDismiss: () -> Unit,
    onRun: (String, String) -> Unit,
    onSaveOutput: (String, String, String) -> Unit,
    onContinueInChat: (String, String) -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember(template.id) { mutableStateOf("") }
    var selectedOption by remember(template.id) { mutableStateOf(template.options.first()) }
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = templateIcon(template.id),
                    contentDescription = null,
                    tint = Color(template.accentHex),
                    modifier = Modifier.size(26.dp)
                )
                Column {
                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = template.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!isLiveAiEnabled) {
                SampleModeBanner(compact = true)
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text(template.primaryLabel) },
                placeholder = { Text(template.primaryPlaceholder) },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_input_field"),
                shape = RoundedCornerShape(16.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = template.optionsLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    template.options.forEach { option ->
                        FilterChip(
                            selected = option == selectedOption,
                            onClick = { selectedOption = option },
                            label = { Text(option) }
                        )
                    }
                }
            }

            Button(
                onClick = { onRun(inputText, selectedOption) },
                enabled = runnerState !is StudioRunnerState.Generating,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("studio_generate_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (runnerState is StudioRunnerState.Generating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Generating…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.studio_generate))
                }
            }

            when (runnerState) {
                is StudioRunnerState.Error -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = runnerState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            FilledTonalButton(
                                onClick = { onRun(inputText, selectedOption) },
                                modifier = Modifier.testTag("studio_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }

                is StudioRunnerState.Ready -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RichMarkdownText(
                                content = runnerState.output,
                                onCopyCode = {
                                    clipboard.setText(AnnotatedString(it))
                                    onCopyFeedback("Code copied")
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onSaveOutput(runnerState.input, runnerState.option, runnerState.output)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("studio_save_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Save", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        onContinueInChat(runnerState.input, runnerState.output)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("studio_continue_chat_button")
                                ) {
                                    Text("Open in Chat", maxLines = 1)
                                }
                            }
                            TextButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(runnerState.output))
                                    onCopyFeedback("Copied output")
                                },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Copy full output")
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

private fun templateIcon(templateId: String): ImageVector = when (templateId) {
    "tpl_spec_writer" -> Icons.Rounded.Description
    "tpl_code_review" -> Icons.Rounded.Code
    "tpl_rewrite_tone" -> Icons.Rounded.EditNote
    "tpl_meeting_notes" -> Icons.Rounded.Description
    "tpl_concept_lab" -> Icons.Rounded.School
    else -> Icons.Rounded.Lightbulb
}
