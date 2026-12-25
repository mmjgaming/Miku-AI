package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.MikuDefaults
import com.example.data.model.StudentProfile
import com.example.ui.strings.MikuStrings
import com.example.ui.theme.BengaliFontFamily
import com.example.ui.theme.ReadingFontFamily
import com.example.ui.theme.WelcomeGradEndDark
import com.example.ui.theme.WelcomeGradEndLight
import com.example.ui.theme.WelcomeGradStartDark
import com.example.ui.theme.WelcomeGradStartLight
import com.example.ui.theme.WelcomeOnDark
import com.example.ui.theme.WelcomeOnLight
import com.example.ui.theme.WelcomeSubOnDark
import com.example.ui.theme.WelcomeSubOnLight
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeStage(
    language: AppLanguage,
    studentProfile: StudentProfile,
    onCompleteOnboarding: (Set<String>, String) -> Unit,
    onSkipOnboarding: () -> Unit,
    onAddCustomTopic: (String) -> String,
    onStarterClick: (String) -> Unit,
    onProStarterClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val readingFont = if (language == AppLanguage.BN) BengaliFontFamily else ReadingFontFamily

    val now = remember { Calendar.getInstance() }
    val hour = remember(now) { now.get(Calendar.HOUR_OF_DAY) }
    val weekday = remember(now, language) {
        val locale = if (language == AppLanguage.BN) Locale.forLanguageTag("bn-BD") else Locale.ENGLISH
        SimpleDateFormat("EEEE", locale).format(now.time)
    }

    val greetingText = MikuStrings.greeting(language, hour)
    val cardSubtitle = MikuStrings.cardLine(language, weekday)
    val starterPills = remember(language, studentProfile) {
        MikuStrings.personalizedPills(language, studentProfile.topKeys(3), studentProfile.customTopics)
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp)
    ) {
        // Signature Gradient Greeting Card (matching miku-ai.42web.io)
        item {
            val gradStart = if (isDark) WelcomeGradStartDark else WelcomeGradStartLight
            val gradEnd = if (isDark) WelcomeGradEndDark else WelcomeGradEndLight
            val titleColor = if (isDark) WelcomeOnDark else WelcomeOnLight
            val subColor = if (isDark) WelcomeSubOnDark else WelcomeSubOnLight

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(colors = listOf(gradStart, gradEnd)))
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            text = "MIKU AI",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = greetingText,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = readingFont,
                            fontWeight = FontWeight.Medium
                        ),
                        color = titleColor
                    )
                    Text(
                        text = cardSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readingFont),
                        color = subColor
                    )
                }
            }
        }

        // Warm Editorial Intro Paragraph
        item {
            Text(
                text = MikuStrings.intro(language),
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = readingFont),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // Inline Onboarding Card OR Personalized Starter Pills
        if (!studentProfile.done) {
            item {
                OnboardingInterestsCard(
                    language = language,
                    studentProfile = studentProfile,
                    onComplete = onCompleteOnboarding,
                    onSkip = onSkipOnboarding,
                    onAddCustomTopic = onAddCustomTopic
                )
            }
        } else {
            item {
                val toolsRow = remember(language) {
                    listOf(
                        Triple(
                            if (language == AppLanguage.BN) "ভিডিও (৩টি প্রিভিউ)" else "Video (3 Previews)",
                            Icons.Rounded.Movie,
                            Pair(
                                "I want a glowing solar system orbit video. First show me 3 preview images in 3 different visual types using miku-previews so I can pick the best one and generate a Python video on it.",
                                true
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "অ্যানিমেশন" else "Animation",
                            Icons.Rounded.AutoAwesome,
                            Pair(
                                "Create an interactive HTML5 canvas neon particle wave animation I can preview and export as MP4.",
                                true
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "ছবি তৈরি" else "Generate Image",
                            Icons.Rounded.Image,
                            Pair(
                                "Generate a crisp, detailed SVG illustration of a futuristic mountain observatory at twilight.",
                                true
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "MCQ কুইজ" else "MCQ Quiz",
                            Icons.Rounded.Quiz,
                            Pair(
                                "Ask me a 3-question interactive MCQ quiz on science & logic using miku-mcq format.",
                                false
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "চেকলিস্ট" else "Checklist",
                            Icons.Rounded.Checklist,
                            Pair(
                                "Make me an interactive daily study and coding checklist using miku-checklist format.",
                                false
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "টেবিল" else "Table",
                            Icons.Rounded.TableChart,
                            Pair(
                                "Compare Python, Kotlin, and TypeScript in a clear Markdown table.",
                                false
                            )
                        ),
                        Triple(
                            if (language == AppLanguage.BN) "স্কিল তৈরি" else "Create Skill",
                            Icons.Rounded.Description,
                            Pair(
                                "Create a reusable SKILL.md skill file for a daily study & coding assistant using miku-skill format so I can save and activate it.",
                                false
                            )
                        )
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (language == AppLanguage.BN) "কুইক টুলস ও মিডিয়া" else "QUICK TOOLS & MEDIA",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        toolsRow.forEachIndexed { idx, (label, icon, payload) ->
                            val (prompt, isProTool) = payload
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (isProTool && onProStarterClick != null) {
                                        onProStarterClick(prompt)
                                    } else {
                                        onStarterClick(prompt)
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                modifier = Modifier.testTag("quick_tool_chip_$idx")
                            )
                        }
                    }
                    Text(
                        text = if (language == AppLanguage.BN) "শুরু করার পরামর্শ" else "SUGGESTED FOR YOU",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    starterPills.forEachIndexed { idx, (label, prompt) ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("starter_pill_$idx")
                                .clickable { onStarterClick(prompt) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = readingFont),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingInterestsCard(
    language: AppLanguage,
    studentProfile: StudentProfile,
    onComplete: (Set<String>, String) -> Unit,
    onSkip: () -> Unit,
    onAddCustomTopic: (String) -> String
) {
    val readingFont = if (language == AppLanguage.BN) BengaliFontFamily else ReadingFontFamily
    var selectedTopics by remember(studentProfile.topics) {
        mutableStateOf(studentProfile.topics.filter { it.value >= 2f }.keys.toSet())
    }
    var selectedLevel by remember(studentProfile.level) { mutableStateOf(studentProfile.level) }
    var showOtherInput by remember { mutableStateOf(false) }
    var otherDraft by remember { mutableStateOf("") }

    val allTopicKeys = remember(studentProfile.customTopics) {
        MikuDefaults.TOPIC_KEYS + studentProfile.customTopics.keys.filter { it !in MikuDefaults.TOPIC_KEYS }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("onboarding_interests_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = MikuStrings.onbTitle(language),
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = readingFont),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = MikuStrings.onbSub(language),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = readingFont),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                allTopicKeys.forEach { key ->
                    val selected = key in selectedTopics
                    val label = MikuStrings.topicName(language, key, studentProfile.customTopics)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedTopics = if (selected) selectedTopics - key else selectedTopics + key
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("topic_chip_$key")
                    )
                }

                FilterChip(
                    selected = showOtherInput,
                    onClick = { showOtherInput = !showOtherInput },
                    label = { Text(MikuStrings.other(language), style = MaterialTheme.typography.bodySmall) },
                    modifier = Modifier.testTag("topic_chip_other")
                )
            }

            AnimatedVisibility(visible = showOtherInput) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = otherDraft,
                        onValueChange = { otherDraft = it },
                        placeholder = { Text(MikuStrings.otherPlaceholder(language)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_topic_input")
                    )
                    Button(
                        onClick = {
                            val key = onAddCustomTopic(otherDraft)
                            if (key.isNotBlank()) {
                                selectedTopics = selectedTopics + key
                                otherDraft = ""
                                showOtherInput = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("custom_topic_add_button")
                    ) {
                        Text(MikuStrings.add(language))
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = MikuStrings.levelTitle(language),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MikuDefaults.LEVEL_KEYS.forEach { lvl ->
                        val selected = selectedLevel == lvl
                        FilterChip(
                            selected = selected,
                            onClick = { selectedLevel = if (selected) "" else lvl },
                            label = {
                                Text(
                                    text = MikuStrings.levelName(language, lvl),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            modifier = Modifier.testTag("level_chip_$lvl")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onComplete(selectedTopics, selectedLevel) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_get_started_button")
                ) {
                    Text(MikuStrings.onbGo(language))
                }
                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(MikuStrings.onbSkip(language))
                }
            }
        }
    }
}
