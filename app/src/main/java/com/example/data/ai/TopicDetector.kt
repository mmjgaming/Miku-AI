package com.example.data.ai

import com.example.data.model.MikuDefaults
import com.example.data.model.StudentProfile

object TopicDetector {
    private val KEYWORD_PATTERNS: Map<String, Regex> = mapOf(
        "world" to Regex("\\bworld\\b|countr(y|ies)|histor(y|ical)|geograph|culture|travel|capital of|continent|ocean|climate|civili[sz]ation|politic|economy|discover|বিশ্ব|দেশ|ইতিহাস|ভূগোল|সংস্কৃতি|ভ্রমণ|পৃথিবী|জলবায়ু|সভ্যতা", RegexOption.IGNORE_CASE),
        "sci" to Regex("physics|chemistr|biolog|science|astronom|\\batoms?\\b|energy|evolution|experiment|পদার্থবিজ্ঞান|রসায়ন|জীববিজ্ঞান|বিজ্ঞান|মহাকাশ", RegexOption.IGNORE_CASE),
        "code" to Regex("\\bcode\\b|coding|python|javascript|kotlin|android|\\bhtml\\b|\\bcss\\b|program(ming)?\\b|\\bbugs?\\b|software|\\bapi\\b|website|কোড|প্রোগ্রাম|সফটওয়্যার|ওয়েবসাইট", RegexOption.IGNORE_CASE),
        "write" to Regex("essay|writing|grammar|poem|story|translate|\\bemail\\b|letter|রচনা|ব্যাকরণ|অনুবাদ|গল্প|কবিতা|চিঠি|লেখালেখি", RegexOption.IGNORE_CASE),
        "alg" to Regex("algebra|polynomial|quadratic|vieta|factori[sz]|sequence|logarithm|বীজগণিত|বহুপদী|দ্বিঘাত|সমীকরণ|ধারা", RegexOption.IGNORE_CASE),
        "geo" to Regex("geometry|triangle|circle|angle|incircle|circumcircle|tangent|cyclic|জ্যামিতি|ত্রিভুজ|বৃত্ত|কোণ", RegexOption.IGNORE_CASE),
        "nt" to Regex("number theory|prime|divisib|modulo|\\bmod\\b|gcd|lcm|congruen|diophant|সংখ্যাতত্ত্ব|মৌলিক|ভাজ্য|গসাগু|লসাগু", RegexOption.IGNORE_CASE),
        "comb" to Regex("combinatori|counting|permutation|combination|pigeonhole|probability|invariant|কম্বিনেটরিক্স|বিন্যাস|সমাবেশ|সম্ভাবনা", RegexOption.IGNORE_CASE),
        "ineq" to Regex("inequalit|am-gm|amgm|cauchy|jensen|schur|>=|<=|≥|≤|অসমতা", RegexOption.IGNORE_CASE),
        "fe" to Regex("functional equation|f\\(x|ফাংশনাল", RegexOption.IGNORE_CASE),
        "school" to Regex("calculus|derivative|integral|trigonometr|matrix|school math|fraction|ক্যালকুলাস|অন্তরীকরণ|যোগজীকরণ|ত্রিকোণমিতি|ভগ্নাংশ|স্কুল গণিত", RegexOption.IGNORE_CASE)
    )

    private val EQUATION_REGEX = Regex("\\d\\s*[-+*/^=<>]\\s*\\d|[a-z]\\s*\\^\\s*\\d", RegexOption.IGNORE_CASE)
    private val NEEDS_WEB_REGEX = Regex(
        "\\b(latest|today|tonight|yesterday|tomorrow|current(ly)?|right now|news|recent(ly)?|price|cost of|weather|forecast|score|who won|release date|released|update[sd]?|202\\d|this (week|month|year)|search|look up|google|stock|exchange rate|who is|who are|how much|trending|near me|open now)\\b|আজ|সর্বশেষ|খবর|দাম|আবহাওয়া|ফলাফল",
        RegexOption.IGNORE_CASE
    )
    private val FORCE_WEB_REGEX = Regex("latest|news|202\\d|search|look up|google|খবর|সর্বশেষ", RegexOption.IGNORE_CASE)

    private val URL_REGEX = Regex("https?://[^\\s<>\"')\\]]+")
    private val TOPIC_TAG_REGEX = Regex("\\s*\\[\\[\\s*topic\\s*:([^\\]\\n]*)\\]\\]", RegexOption.IGNORE_CASE)
    private val NEXT_TAG_REGEX = Regex("\\s*\\[\\[\\s*next\\s*:([^\\]\\n]*)\\]\\]", RegexOption.IGNORE_CASE)
    private val PARTIAL_TAG_REGEX = Regex("\\s*\\[\\[[^\\]]*$")
    private val CJK_REGEX = Regex("[\\u3040-\\u30ff\\u3400-\\u9fff\\uf900-\\ufaff\\uac00-\\ud7af]")

    fun extractUrls(text: String): List<String> =
        URL_REGEX.findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }
            .distinct()
            .take(3)
            .toList()

    fun detectTopic(text: String, allowedKeys: Set<String>? = null): String? {
        var bestKey: String? = null
        var bestCount = 0
        for ((key, regex) in KEYWORD_PATTERNS) {
            if (allowedKeys != null && key !in allowedKeys) continue
            val count = regex.findAll(text).count()
            if (count > bestCount) {
                bestCount = count
                bestKey = key
            }
        }
        return bestKey
    }

    fun shouldAutoSearch(text: String): Boolean {
        if (!NEEDS_WEB_REGEX.containsMatchIn(text)) return false
        if (FORCE_WEB_REGEX.containsMatchIn(text)) return true
        val isMath = detectTopic(text, MikuDefaults.MATH_KEYS) != null || EQUATION_REGEX.containsMatchIn(text)
        return !isMath
    }

    fun sanitizeStreaming(raw: String): String =
        raw.replace(TOPIC_TAG_REGEX, "")
            .replace(NEXT_TAG_REGEX, "")
            .replace(PARTIAL_TAG_REGEX, "")
            .replace(CJK_REGEX, "")
            .replace("\\\\(", "\\(")
            .replace("\\\\)", "\\)")
            .replace("\\\\[", "\\[")
            .replace("\\\\]", "\\]")

    data class ParsedMeta(
        val cleanText: String,
        val topicLabel: String,
        val nextSuggestions: List<String>
    )

    fun parseReplyMeta(raw: String): ParsedMeta {
        val topicLabel = TOPIC_TAG_REGEX.findAll(raw).lastOrNull()?.groupValues?.getOrNull(1)
            .orEmpty()
            .replace(Regex("[^\\p{L}\\p{N} &\\-+.]"), "")
            .trim()
            .take(30)

        val nextRaw = NEXT_TAG_REGEX.findAll(raw).lastOrNull()?.groupValues?.getOrNull(1).orEmpty()
        val suggestions = nextRaw.split("|")
            .map { it.replace(Regex("[\\[\\]<>]"), "").trim().take(80) }
            .filter { it.length > 2 }
            .take(3)

        return ParsedMeta(
            cleanText = sanitizeStreaming(raw).trim(),
            topicLabel = topicLabel,
            nextSuggestions = suggestions
        )
    }

    fun resolveOrAddTopic(profile: StudentProfile, rawLabel: String): Pair<StudentProfile, String> {
        val trimmed = rawLabel.trim()
        if (trimmed.isEmpty()) return profile to ""
        val lower = trimmed.lowercase()
        for (key in MikuDefaults.TOPIC_KEYS) {
            if (key == lower) return profile to key
        }
        profile.customTopics.entries.firstOrNull { it.value.equals(trimmed, ignoreCase = true) }?.let {
            return profile to it.key
        }
        val customKey = "c:" + lower.replace(Regex("\\s+"), "_")
        val updatedCustom = profile.customTopics.toMutableMap().apply { put(customKey, trimmed) }
        val updatedTopics = profile.topics.toMutableMap()
        if (updatedCustom.size > 12) {
            val victim = updatedCustom.keys
                .filter { it != customKey }
                .minByOrNull { updatedTopics[it] ?: 0f }
            if (victim != null) {
                updatedCustom.remove(victim)
                updatedTopics.remove(victim)
            }
        }
        return profile.copy(customTopics = updatedCustom, topics = updatedTopics) to customKey
    }

    fun learnFromText(profile: StudentProfile, text: String, weight: Float = 2f): StudentProfile {
        val detected = detectTopic(text) ?: return profile
        val decayed = profile.topics.mapValues { it.value * 0.97f }.toMutableMap()
        decayed[detected] = (decayed[detected] ?: 0f) + weight
        return profile.copy(topics = decayed)
    }
}
