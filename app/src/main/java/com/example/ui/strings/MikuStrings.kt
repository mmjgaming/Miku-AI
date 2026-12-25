package com.example.ui.strings

import com.example.data.model.AppLanguage
import com.example.data.model.WebSearchMode

object MikuStrings {
    fun sub(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "অনলাইন · শেখা, বিশ্ব আবিষ্কার, গণিত ও আরও কিছু"
    } else {
        "Online · Learning, world, math & more"
    }

    fun ph(lang: AppLanguage) = if (lang == AppLanguage.BN) "একটি বার্তা লিখুন…" else "Write a message…"
    fun disc(lang: AppLanguage) = if (lang == AppLanguage.BN) "Miku AI ভুল করতে পারে" else "Miku AI can make mistakes"
    fun intro(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "আমি Miku AI। আপনি যা-ই জানতে বা করতে চান, জিজ্ঞেস করুন: নতুন কিছু শেখা, বিশ্ব আবিষ্কার, কোডিং, লেখালেখি, অলিম্পিয়াড গণিত আর আরও অনেক কিছু।"
    } else {
        "I’m Miku AI. Ask me anything: learn something new, discover the world, get coding or writing help, practice olympiad math and more."
    }

    fun greeting(lang: AppLanguage, hour: Int): String = if (lang == AppLanguage.BN) {
        when {
            hour < 5 -> "শুভ রাত্রি"
            hour < 12 -> "শুভ সকাল"
            hour < 15 -> "শুভ দুপুর"
            hour < 18 -> "শুভ বিকাল"
            else -> "শুভ সন্ধ্যা"
        }
    } else {
        when {
            hour < 5 -> "Good night"
            hour < 12 -> "Good morning"
            hour < 18 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun cardLine(lang: AppLanguage, weekday: String) = if (lang == AppLanguage.BN) {
        "শুভ $weekday! আজ আমি আপনাকে কীভাবে সাহায্য করতে পারি?"
    } else {
        "Happy $weekday! How can I help you today?"
    }

    fun ready(lang: AppLanguage) = if (lang == AppLanguage.BN) "প্রস্তুত" else "Ready"
    fun newChatStatus(lang: AppLanguage) = if (lang == AppLanguage.BN) "নতুন চ্যাট শুরু হয়েছে।" else "Ready for a new chat."
    fun working(lang: AppLanguage) = if (lang == AppLanguage.BN) "Miku AI কাজ করছে…" else "Miku AI is working…"
    fun openingLink(lang: AppLanguage) = if (lang == AppLanguage.BN) "লিংক খোলা হচ্ছে…" else "Opening the link…"
    fun readLink(lang: AppLanguage, title: String) = if (lang == AppLanguage.BN) {
        "“$title” পড়া হয়েছে। বিশ্লেষণ করছি…"
    } else {
        "Read “$title”. Analyzing it…"
    }
    fun noLink(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "লিংকটি খোলা যায়নি। আপনার লেখা থেকেই উত্তর দিচ্ছি…"
    } else {
        "Could not open the link. Answering from your text only…"
    }
    fun searching(lang: AppLanguage) = if (lang == AppLanguage.BN) "ওয়েবে খোঁজা হচ্ছে…" else "Searching the web…"
    fun foundSources(lang: AppLanguage, n: Int) = if (lang == AppLanguage.BN) {
        "${n}টি সোর্স পাওয়া গেছে। পড়া হচ্ছে…"
    } else {
        "Found $n sources. Reading them…"
    }
    fun noResults(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "ওয়েবে কিছু পাওয়া যায়নি। নিজের জ্ঞান থেকে উত্তর দিচ্ছি…"
    } else {
        "No web results found. Answering from my own knowledge…"
    }
    fun searchFail(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "ওয়েব সার্চ এখন পাওয়া যাচ্ছে না। সার্চ ছাড়াই উত্তর দিচ্ছি…"
    } else {
        "Web search is unavailable. Answering without it…"
    }
    fun sendingImages(lang: AppLanguage, n: Int) = if (lang == AppLanguage.BN) {
        "${n}টি ছবি AI-কে পাঠানো হচ্ছে…"
    } else {
        "Sending $n image(s) to the AI…"
    }
    fun thinking(lang: AppLanguage) = if (lang == AppLanguage.BN) "Miku AI ভাবছে…" else "Miku AI is thinking…"
    fun thinkingSources(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "Miku AI সোর্স পড়ে ভাবছে…"
    } else {
        "Miku AI is reading the sources and thinking…"
    }
    fun slow(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "এখনও কাজ চলছে। ফ্রি মডেলে একটু সময় লাগতে পারে…"
    } else {
        "Still working. Free models can take a little longer…"
    }
    fun almost(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "প্রায় হয়ে গেছে। AI সার্ভিসের উত্তরের অপেক্ষায়…"
    } else {
        "Almost there. Waiting for the AI service…"
    }
    fun writing(lang: AppLanguage) = if (lang == AppLanguage.BN) "লেখা হচ্ছে…" else "Writing the reply…"
    fun done(lang: AppLanguage, seconds: String, sources: Int) = if (lang == AppLanguage.BN) {
        "প্রস্তুত। ${seconds} সেকেন্ডে উত্তর এসেছে" + if (sources > 0) ", ${sources}টি ওয়েব সোর্স সহ" else ""
    } else {
        "Ready. Replied in ${seconds}s" + if (sources > 0) " with $sources web sources" else ""
    }
    fun stopped(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "থামানো হয়েছে। নতুন বার্তা পাঠাতে পারেন।"
    } else {
        "Stopped. You can send a new message."
    }
    fun errorStatus(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "কিছু একটা সমস্যা হয়েছে। উপরের বার্তা দেখুন।"
    } else {
        "Something went wrong. See the message above."
    }

    fun webLabel(lang: AppLanguage, mode: WebSearchMode): String {
        val prefix = if (lang == AppLanguage.BN) "ওয়েব" else "Web"
        val state = when (mode) {
            WebSearchMode.AUTO -> if (lang == AppLanguage.BN) "অটো" else "Auto"
            WebSearchMode.ON -> if (lang == AppLanguage.BN) "চালু" else "On"
            WebSearchMode.OFF -> if (lang == AppLanguage.BN) "বন্ধ" else "Off"
        }
        return "$prefix: $state"
    }

    fun copy(lang: AppLanguage) = if (lang == AppLanguage.BN) "কপি" else "Copy"
    fun copied(lang: AppLanguage) = if (lang == AppLanguage.BN) "কপি হয়েছে" else "Copied"
    fun retry(lang: AppLanguage) = if (lang == AppLanguage.BN) "আবার চেষ্টা" else "Retry"
    fun sourcesLabel(lang: AppLanguage) = if (lang == AppLanguage.BN) "সোর্স:" else "Sources:"
    fun urlPlaceholder(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "ছবি বা পেজের লিংক (https://…)"
    } else {
        "Link to an image or page (https://…)"
    }
    fun add(lang: AppLanguage) = if (lang == AppLanguage.BN) "যোগ" else "Add"
    fun other(lang: AppLanguage) = if (lang == AppLanguage.BN) "অন্যান্য ＋" else "Other ＋"
    fun otherPlaceholder(lang: AppLanguage) = if (lang == AppLanguage.BN) "আপনার নিজের বিভাগ…" else "Your own topic…"
    fun attImagePrompt(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "এই ছবিতে কী আছে বর্ণনা করো এবং এ নিয়ে আমাকে সাহায্য করো।"
    } else {
        "Describe this image and help me with it."
    }
    fun attPagePrompt(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "এই লিংকের বিষয়বস্তু পড়ে মূল পয়েন্টগুলো সংক্ষেপে বলো।"
    } else {
        "Please read this and summarize the key points."
    }

    // Onboarding
    fun onbTitle(lang: AppLanguage) = if (lang == AppLanguage.BN) "আপনার আগ্রহ কী?" else "What are you interested in?"
    fun onbSub(lang: AppLanguage) = if (lang == AppLanguage.BN) {
        "আপনার পছন্দ জানলে আমি শুধু কাজের পরামর্শ দেব। এক বা একাধিক বিষয় বাছুন।"
    } else {
        "Once I know what you like, I'll suggest things that fit. Pick one or more topics — you can still ask anything."
    }
    fun levelTitle(lang: AppLanguage) = if (lang == AppLanguage.BN) "আপনার লেভেল (ঐচ্ছিক)" else "Your level (optional)"
    fun onbGo(lang: AppLanguage) = if (lang == AppLanguage.BN) "শুরু করুন" else "Get started"
    fun onbSkip(lang: AppLanguage) = if (lang == AppLanguage.BN) "এখন না" else "Not now"

    fun topicName(lang: AppLanguage, key: String, custom: Map<String, String> = emptyMap()): String {
        custom[key]?.let { return it }
        return if (lang == AppLanguage.BN) {
            when (key) {
                "world" -> "বিশ্ব আবিষ্কার"
                "sci" -> "বিজ্ঞান"
                "code" -> "কোডিং ও প্রযুক্তি"
                "write" -> "লেখালেখি ও ভাষা"
                "alg" -> "বীজগণিত"
                "geo" -> "জ্যামিতি"
                "nt" -> "সংখ্যাতত্ত্ব"
                "comb" -> "কম্বিনেটরিক্স"
                "ineq" -> "অসমতা"
                "fe" -> "ফাংশনাল ইকুয়েশন"
                "school" -> "স্কুল গণিত"
                else -> key
            }
        } else {
            when (key) {
                "world" -> "Discovering the world"
                "sci" -> "Science"
                "code" -> "Coding and tech"
                "write" -> "Writing and language"
                "alg" -> "Algebra"
                "geo" -> "Geometry"
                "nt" -> "Number theory"
                "comb" -> "Combinatorics"
                "ineq" -> "Inequalities"
                "fe" -> "Functional equations"
                "school" -> "School math"
                else -> key
            }
        }
    }

    fun levelName(lang: AppLanguage, key: String): String = if (lang == AppLanguage.BN) {
        when (key) {
            "beginner" -> "নতুন"
            "intermediate" -> "মাঝারি"
            "advanced" -> "অ্যাডভান্সড"
            else -> key
        }
    } else {
        when (key) {
            "beginner" -> "Beginner"
            "intermediate" -> "Intermediate"
            "advanced" -> "Advanced"
            else -> key
        }
    }

    fun personalizedPills(
        lang: AppLanguage,
        topKeys: List<String>,
        custom: Map<String, String>
    ): List<Pair<String, String>> {
        val keys = if (topKeys.isEmpty()) listOf("world", "code", "alg") else topKeys
        fun learn(name: String) = if (lang == AppLanguage.BN) {
            "$name: মূল ধারণা শেখাও" to "$name এর মূল ধারণা ও কৌশলগুলো উদাহরণসহ ধাপে ধাপে শেখাও।"
        } else {
            "Teach me $name: key ideas" to "Teach me the key ideas and techniques of $name step by step, with examples."
        }
        fun practice(name: String) = if (lang == AppLanguage.BN) {
            "$name-এর একটি প্রশ্ন দাও" to "আমাকে $name বিষয়ে একটি অনুশীলনী প্রশ্ন দাও। উত্তর এখনই দেখিও না, আমি আগে চেষ্টা করব।"
        } else {
            "Give me a $name question" to "Give me a practice question about $name. Do not show the answer yet, I will try first."
        }
        fun plan(name: String) = if (lang == AppLanguage.BN) {
            "$name-এর শেখার প্ল্যান" to "$name এর জন্য একটি সাপ্তাহিক শেখার প্ল্যান বানাও এবং বই ও রিসোর্স সাজেস্ট করো।"
        } else {
            "Learning plan for $name" to "Make a weekly learning plan for $name and suggest books and resources."
        }

        val out = mutableListOf<Pair<String, String>>()
        val k0 = keys.getOrNull(0)?.let { topicName(lang, it, custom) }
        val k1 = keys.getOrNull(1)?.let { topicName(lang, it, custom) }
        val k2 = keys.getOrNull(2)?.let { topicName(lang, it, custom) }
        if (k0 != null) {
            out.add(learn(k0))
            out.add(practice(k0))
        }
        if (k1 != null) out.add(practice(k1))
        if (k2 != null) out.add(learn(k2))
        if (k0 != null) out.add(plan(k0))
        return out
    }

    fun followUpDefaults(lang: AppLanguage, topicLabel: String): List<String> = if (lang == AppLanguage.BN) {
        listOf(
            "আরও কঠিন $topicLabel প্রশ্ন",
            "একই কৌশলে আরেকটি উদাহরণ",
            "$topicLabel-এ সাধারণ ভুল"
        )
    } else {
        listOf(
            "A harder $topicLabel question",
            "Another example, same technique",
            "Common mistakes in $topicLabel"
        )
    }
}
