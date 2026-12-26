package com.ezclick

import java.util.Locale

/** Everything the phone says out loud. */
enum class Phrase {
    READY, CONFIRM_CALL, CALLING_VIDEO, CALLING_VOICE, INCOMING, INCOMING_VIDEO, ANSWERING,
    CALL_ENDED, FRONT_CAMERA, BACK_CAMERA, NO_CONTACTS, NO_WHATSAPP,
    HELP_IDLE, HELP_RINGING, HELP_CALL, IN_CALL_WITH, UNKNOWN_CALLER, NOT_SET_UP,
    TIME, TIME_EXACT_HOUR, MORNING, AFTERNOON, EVENING, NIGHT, TOUCH_LOCKED, TOUCH_UNLOCKED,
}

/**
 * Spoken sentences in each language. %s is replaced by a person's name.
 * To add a language, copy the "en" block, translate it and add it to LANGUAGES.
 */
object Phrases {
    val LANGUAGES = linkedMapOf(
        "te" to "Telugu / తెలుగు",
        "en" to "English",
    )

    fun locale(code: String): Locale = Locale.forLanguageTag("$code-IN")

    fun get(language: String, phrase: Phrase, vararg args: Any): String {
        val table = TABLE[language] ?: TABLE.getValue("en")
        val template = table[phrase] ?: TABLE.getValue("en").getValue(phrase)
        return if (args.isEmpty()) template else String.format(Locale.ROOT, template, *args)
    }

    private val TABLE: Map<String, Map<Phrase, String>> = mapOf(
        "en" to mapOf(
            Phrase.READY to "Phone is ready.",
            Phrase.CONFIRM_CALL to "Should I call %s? Press the bottom button again to call.",
            Phrase.CALLING_VIDEO to "Video calling %s.",
            Phrase.CALLING_VOICE to "Calling %s.",
            Phrase.INCOMING to "Voice call from %s.",
            Phrase.INCOMING_VIDEO to "Video call from %s.",
            Phrase.ANSWERING to "Answering.",
            Phrase.CALL_ENDED to "Call ended.",
            Phrase.FRONT_CAMERA to "Front camera.",
            Phrase.BACK_CAMERA to "Back camera.",
            Phrase.NO_CONTACTS to "No people found.",
            Phrase.NO_WHATSAPP to "WhatsApp is not working.",
            Phrase.HELP_IDLE to "Press the top button to choose a person. Press the bottom button two times to call. Press power to hear the time.",
            Phrase.HELP_RINGING to "Press the top or bottom button to answer.",
            Phrase.HELP_CALL to "Press the top button to change the camera. Hold the bottom button, or press power, to end the call.",
            Phrase.IN_CALL_WITH to "Talking with %s.",
            Phrase.UNKNOWN_CALLER to "someone",
            Phrase.NOT_SET_UP to "Phone is not set up yet.",
            // %1\$s = part of day, %2\$d = hour (1-12), %3\$d = minutes
            Phrase.TIME to "The time is %2\$d %3\$02d, %1\$s.",
            Phrase.TIME_EXACT_HOUR to "The time is %2\$d o'clock, %1\$s.",
            Phrase.MORNING to "in the morning",
            Phrase.AFTERNOON to "in the afternoon",
            Phrase.EVENING to "in the evening",
            Phrase.NIGHT to "at night",
            Phrase.TOUCH_LOCKED to "Touch screen locked.",
            Phrase.TOUCH_UNLOCKED to "Touch screen unlocked.",
        ),
        "te" to mapOf(
            Phrase.READY to "ఫోన్ సిద్ధంగా ఉంది.",
            Phrase.CONFIRM_CALL to "%s కి కాల్ చేయాలా? చేయాలంటే కింద బటన్ మళ్ళీ నొక్కండి.",
            Phrase.CALLING_VIDEO to "%s కి వీడియో కాల్ చేస్తున్నాం.",
            Phrase.CALLING_VOICE to "%s కి కాల్ చేస్తున్నాం.",
            Phrase.INCOMING to "%s నుండి వాయిస్ కాల్ వస్తోంది.",
            Phrase.INCOMING_VIDEO to "%s నుండి వీడియో కాల్ వస్తోంది.",
            Phrase.ANSWERING to "కాల్ ఎత్తుతున్నాం.",
            Phrase.CALL_ENDED to "కాల్ అయిపోయింది.",
            Phrase.FRONT_CAMERA to "ముందు కెమెరా.",
            Phrase.BACK_CAMERA to "వెనుక కెమెరా.",
            Phrase.NO_CONTACTS to "ఎవరూ దొరకలేదు.",
            Phrase.NO_WHATSAPP to "వాట్సాప్ పని చేయడం లేదు.",
            Phrase.HELP_IDLE to "మనిషిని ఎంచుకోవడానికి పైన బటన్ నొక్కండి. కాల్ చేయడానికి కింద బటన్ రెండు సార్లు నొక్కండి. సమయం వినడానికి పవర్ బటన్ నొక్కండి.",
            Phrase.HELP_RINGING to "ఎత్తడానికి పైన లేదా కింద బటన్ నొక్కండి.",
            Phrase.HELP_CALL to "కెమెరా మార్చడానికి పైన బటన్ నొక్కండి. కాల్ కట్ చేయడానికి కింద బటన్ నొక్కి పట్టుకోండి, లేదా పవర్ బటన్ నొక్కండి.",
            Phrase.IN_CALL_WITH to "%s తో మాట్లాడుతున్నారు.",
            Phrase.UNKNOWN_CALLER to "ఎవరో",
            Phrase.NOT_SET_UP to "ఫోన్ ఇంకా సెట్ చేయలేదు.",
            Phrase.TIME to "ఇప్పుడు సమయం %1\$s %2\$d గంటల %3\$d నిమిషాలు.",
            Phrase.TIME_EXACT_HOUR to "ఇప్పుడు సమయం %1\$s %2\$d గంటలు.",
            Phrase.MORNING to "ఉదయం",
            Phrase.AFTERNOON to "మధ్యాహ్నం",
            Phrase.EVENING to "సాయంత్రం",
            Phrase.NIGHT to "రాత్రి",
            Phrase.TOUCH_LOCKED to "టచ్ స్క్రీన్ లాక్ చేశాం.",
            Phrase.TOUCH_UNLOCKED to "టచ్ స్క్రీన్ తెరిచాం.",
        ),
    )
}
