package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.SkillFile
import com.example.data.skills.SkillFileCodec
import com.example.ui.state.SkillCreatorUiState
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SkillFilesSheet(
    skills: List<SkillFile>,
    language: AppLanguage,
    creatorState: SkillCreatorUiState,
    onToggleSkill: (String, Boolean) -> Unit,
    onSaveSkill: (SkillFile) -> Unit,
    onDeleteSkill: (String) -> Unit,
    onImportSkillUri: (Uri) -> Unit,
    onExportSkillUri: (SkillFile, Uri) -> Unit,
    onGenerateSkillWithAi: (String) -> Unit,
    onConsumeGeneratedDraft: () -> Unit,
    onDismissDraftError: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editingSkill by remember { mutableStateOf<SkillFile?>(null) }
    var showCreateEditor by remember { mutableStateOf(false) }
    var pendingExportSkill by remember { mutableStateOf<SkillFile?>(null) }

    val importSkillLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportSkillUri(uri)
        }
    }

    val exportSkillLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        val target = pendingExportSkill
        pendingExportSkill = null
        if (uri != null && target != null) {
            onExportSkillUri(target, uri)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (language == AppLanguage.BN) "স্কিল ফাইল (SKILL.md)" else "AI Skill Files",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val enabledCount = skills.count { it.isEnabled }
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "${enabledCount}টি সক্রিয় স্কিল · AI-কে নির্দিষ্ট নিয়মে চালায়"
                        } else {
                            "$enabledCount active · Injected into AI instructions when enabled"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close skills")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showCreateEditor = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_skill_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (language == AppLanguage.BN) "নতুন / AI স্কিল" else "Create / AI Skill")
                }
                OutlinedButton(
                    onClick = {
                        importSkillLauncher.launch(arrayOf("text/markdown", "text/plain", "application/json", "*/*"))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("import_skill_file_button")
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (language == AppLanguage.BN) "ফাইল ইমপোর্ট" else "Import .md")
                }
            }

            if (skills.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No skill files yet. Tap Create / AI Skill or import a SKILL.md file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(skills, key = { it.id }) { skill ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_card_${skill.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (skill.isEnabled) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                1.dp,
                                if (skill.isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = if (skill.isEnabled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = skill.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (skill.description.isNotBlank()) {
                                            Text(
                                                text = skill.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = skill.isEnabled,
                                        onCheckedChange = { enabled -> onToggleSkill(skill.id, enabled) },
                                        modifier = Modifier.testTag("skill_toggle_${skill.id}")
                                    )
                                }

                                Text(
                                    text = skill.instructions.lineSequence().take(2).joinToString(" ").take(120),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    FilledTonalButton(
                                        onClick = { editingSkill = skill },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Edit")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportSkill = skill
                                            exportSkillLauncher.launch(SkillFileCodec.suggestedFileName(skill.name))
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text("Export .md")
                                    }
                                    if (!skill.isBuiltIn) {
                                        IconButton(onClick = { onDeleteSkill(skill.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete skill",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateEditor || editingSkill != null) {
        SkillEditorDialog(
            initial = editingSkill,
            language = language,
            creatorState = creatorState,
            onGenerateWithAi = onGenerateSkillWithAi,
            onConsumeDraft = onConsumeGeneratedDraft,
            onDismissError = onDismissDraftError,
            onDismiss = {
                showCreateEditor = false
                editingSkill = null
            },
            onSave = { saved ->
                onSaveSkill(saved)
                showCreateEditor = false
                editingSkill = null
            }
        )
    }
}

@Composable
fun SkillEditorDialog(
    initial: SkillFile?,
    language: AppLanguage,
    creatorState: SkillCreatorUiState,
    onGenerateWithAi: (String) -> Unit,
    onConsumeDraft: () -> Unit,
    onDismissError: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (SkillFile) -> Unit
) {
    var aiGoal by remember { mutableStateOf("") }
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var description by remember(initial?.id) { mutableStateOf(initial?.description ?: "") }
    var instructions by remember(initial?.id) { mutableStateOf(initial?.instructions ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(creatorState.generatedDraft) {
        val draft = creatorState.generatedDraft ?: return@LaunchedEffect
        name = draft.name
        description = draft.description
        instructions = draft.instructions
        validationError = null
        onConsumeDraft()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    if (language == AppLanguage.BN) "নতুন স্কিল ফাইল তৈরি" else "Create Skill File (SKILL.md)"
                } else {
                    if (language == AppLanguage.BN) "স্কিল সম্পাদনা" else "Edit Skill File"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (language == AppLanguage.BN) "AI দিয়ে স্কিল তৈরি করুন" else "Draft skill file with AI",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedTextField(
                            value = aiGoal,
                            onValueChange = {
                                aiGoal = it
                                onDismissError()
                            },
                            label = { Text("Describe what this skill should teach AI") },
                            placeholder = { Text("e.g., Strict Kotlin code reviewer checking coroutines") },
                            minLines = 2,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_ai_goal_input")
                        )
                        FilledTonalButton(
                            onClick = { onGenerateWithAi(aiGoal) },
                            enabled = aiGoal.isNotBlank() && !creatorState.isGeneratingDraft,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("skill_generate_ai_button")
                        ) {
                            if (creatorState.isGeneratingDraft) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Generating SKILL.md…")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (language == AppLanguage.BN) "AI দিয়ে ড্রাফট করুন" else "Generate with AI")
                            }
                        }
                        if (!creatorState.errorMessage.isNullOrBlank()) {
                            Text(
                                text = creatorState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text("Skill name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (when to use)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_desc_input")
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = {
                        instructions = it
                        validationError = null
                    },
                    label = { Text("SKILL.md instructions") },
                    placeholder = { Text("## Rules\n1. Always explain edge cases...") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("skill_instructions_input")
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when {
                        name.isBlank() -> validationError = "Please enter a skill name."
                        instructions.isBlank() -> validationError = "Please enter skill instructions."
                        else -> onSave(
                            initial?.copy(
                                name = name.trim(),
                                description = description.trim(),
                                instructions = instructions.trim(),
                                isBuiltIn = false
                            ) ?: SkillFile(
                                name = name.trim(),
                                description = description.trim(),
                                instructions = instructions.trim(),
                                isEnabled = true,
                                isBuiltIn = false
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_skill_dialog_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ChatSkillDraftCard(
    name: String,
    description: String,
    instructions: String,
    onSaveAndEnable: ((String, String, String) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var savedLocally by remember(name, instructions) { mutableStateOf(false) }

    val draftSkill = remember(name, description, instructions) {
        SkillFile(
            name = name,
            description = description,
            instructions = instructions,
            isEnabled = true
        )
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val md = SkillFileCodec.toSkillMarkdown(draftSkill)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(md.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("chat_skill_draft_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = "Skill file",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "SKILL.md · ${name.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = instructions,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onSaveAndEnable != null) {
                    Button(
                        onClick = {
                            savedLocally = true
                            onSaveAndEnable(name, description, instructions)
                        },
                        enabled = !savedLocally,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_skill_from_chat_button")
                    ) {
                        Icon(
                            imageVector = if (savedLocally) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (savedLocally) "Saved & Active" else "Save & Enable Skill")
                    }
                }
                OutlinedButton(
                    onClick = { exportLauncher.launch(SkillFileCodec.suggestedFileName(name)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("export_skill_from_chat_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Export .md")
                }
            }
        }
    }
}
