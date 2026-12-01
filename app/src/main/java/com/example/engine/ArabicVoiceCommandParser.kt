package com.example.engine

sealed class VoiceCommand {
    data object VolumeUp : VoiceCommand()
    data object VolumeDown : VoiceCommand()
    data object Mute : VoiceCommand()
    data object Next : VoiceCommand()
    data object Previous : VoiceCommand()
    data object Pause : VoiceCommand()
    data object Play : VoiceCommand()
    data class WebSearch(val query: String) : VoiceCommand()
    data class OpenApp(val appQuery: String) : VoiceCommand()
    data object AskTime : VoiceCommand()
    data object AskBattery : VoiceCommand()
    data class Unknown(val rawText: String) : VoiceCommand()
}

/**
 * Parses spoken Arabic commands with diacritic/letter normalization so regional accents
 * and SpeechRecognizer variations match reliably.
 */
object ArabicVoiceCommandParser {

    fun normalizeArabic(input: String): String {
        val noDiacritics = input.replace(Regex("[\u064B-\u065F\u0670\u0640]"), "")
        return noDiacritics
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('؟', ' ')
            .replace('?', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    fun parse(rawTranscript: String): VoiceCommand {
        val normalized = normalizeArabic(rawTranscript)
        if (normalized.isBlank()) return VoiceCommand.Unknown(rawTranscript)

        // 1. Search command: "ابحث عن ..." / "بحث عن ..." / "دور على ..."
        val searchPrefixes = listOf("ابحث عن ", "ابحث علي ", "بحث عن ", "دور علي ", "فتش عن ", "ابحث ")
        for (prefix in searchPrefixes) {
            if (normalized.startsWith(prefix)) {
                val query = rawTranscript.trim().substringAfter("عن ", "").ifBlank {
                    normalized.removePrefix(prefix).trim()
                }
                if (query.isNotBlank()) return VoiceCommand.WebSearch(query)
            }
        }

        // 2. Open app command: "افتح ..." / "شغل تطبيق ..."
        val openPrefixes = listOf("افتح تطبيق ", "افتح برنامج ", "افتح ", "شغل تطبيق ", "شغل برنامج ")
        for (prefix in openPrefixes) {
            if (normalized.startsWith(prefix)) {
                val appQuery = normalized.removePrefix(prefix).trim()
                if (appQuery.isNotBlank()) return VoiceCommand.OpenApp(appQuery)
            }
        }

        // 3. Time query
        if (normalized.contains("كم الساعه") ||
            normalized.contains("الساعه كم") ||
            normalized.contains("الساعه كام") ||
            normalized.contains("كام الساعه") ||
            normalized == "الساعه" ||
            normalized == "الوقت" ||
            normalized.contains("كم الوقت")
        ) {
            return VoiceCommand.AskTime
        }

        // 4. Battery query
        if (normalized.contains("البطاريه") ||
            normalized.contains("بطاريه") ||
            normalized.contains("كم الشحن") ||
            normalized.contains("نسبه الشحن") ||
            normalized.contains("شحن الهاتف")
        ) {
            return VoiceCommand.AskBattery
        }

        // 5. Volume controls
        if (normalized.contains("رفع الصوت") ||
            normalized.contains("ارفع الصوت") ||
            normalized.contains("علي الصوت") ||
            normalized.contains("زود الصوت") ||
            normalized.contains("اعلي الصوت") ||
            normalized.contains("زيادة الصوت") ||
            normalized.contains("زياده الصوت")
        ) {
            return VoiceCommand.VolumeUp
        }

        if (normalized.contains("خفض الصوت") ||
            normalized.contains("اخفض الصوت") ||
            normalized.contains("وطي الصوت") ||
            normalized.contains("قلل الصوت") ||
            normalized.contains("نزل الصوت") ||
            normalized.contains("انقص الصوت")
        ) {
            return VoiceCommand.VolumeDown
        }

        if (normalized.contains("كتم") ||
            normalized.contains("اكتم") ||
            normalized.contains("صامت") ||
            normalized.contains("اسكت")
        ) {
            return VoiceCommand.Mute
        }

        // 6. Media navigation
        if (normalized.contains("التالي") ||
            normalized.contains("اللي بعده") ||
            normalized.contains("بعده") ||
            normalized.contains("الفيديو الجاي") ||
            normalized.contains("الجاي")
        ) {
            return VoiceCommand.Next
        }

        if (normalized.contains("السابق") ||
            normalized.contains("اللي قبله") ||
            normalized.contains("قبله") ||
            normalized.contains("ارجع") ||
            normalized.contains("رجع")
        ) {
            return VoiceCommand.Previous
        }

        // 7. Pause / Play
        if (normalized.contains("ايقاف") ||
            normalized.contains("وقف") ||
            normalized.contains("توقف") ||
            normalized.contains("ستوب") ||
            normalized.contains("استراحه")
        ) {
            return VoiceCommand.Pause
        }

        if (normalized.contains("تشغيل") ||
            normalized.contains("شغل") ||
            normalized.contains("كمل") ||
            normalized.contains("استمر") ||
            normalized.contains("بلاي")
        ) {
            return VoiceCommand.Play
        }

        return VoiceCommand.Unknown(rawTranscript)
    }
}
