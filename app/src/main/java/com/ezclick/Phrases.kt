package com.ezclick

import java.util.Locale

/** Everything the phone says out loud. */
enum class Phrase {
    READY, CALLING_VIDEO, CALLING_VOICE, INCOMING, INCOMING_VIDEO, ANSWERING, REJECTED,
    CALL_ENDED, FRONT_CAMERA, BACK_CAMERA, CAMERA_ON_OFF, NO_CONTACTS, NO_WHATSAPP,
    HELP_IDLE, HELP_RINGING, HELP_CALL, IN_CALL_WITH, UNKNOWN_CALLER, NOT_SET_UP,
}

/** Spoken sentences, in Telugu. %s is replaced by a person's name. */
object Phrases {
    val LOCALE: Locale = Locale.forLanguageTag("te-IN")

    fun get(phrase: Phrase, vararg args: Any): String {
        val template = TABLE.getValue(phrase)
        return if (args.isEmpty()) template else String.format(Locale.ROOT, template, *args)
    }

    private val TABLE: Map<Phrase, String> = mapOf(
        Phrase.READY to "ఫోన్ సిద్ధంగా ఉంది.",
        Phrase.CALLING_VIDEO to "%s కి వీడియో కాల్ చేస్తున్నాం.",
        Phrase.CALLING_VOICE to "%s కి కాల్ చేస్తున్నాం.",
        Phrase.INCOMING to "%s నుండి కాల్ వస్తోంది. ఎత్తడానికి పైన బటన్ నొక్కండి.",
        Phrase.INCOMING_VIDEO to "%s నుండి వీడియో కాల్ వస్తోంది. ఎత్తడానికి పైన బటన్ నొక్కండి.",
        Phrase.ANSWERING to "కాల్ ఎత్తుతున్నాం.",
        Phrase.REJECTED to "కాల్ కట్ చేశాం.",
        Phrase.CALL_ENDED to "కాల్ అయిపోయింది.",
        Phrase.FRONT_CAMERA to "ముందు కెమెరా.",
        Phrase.BACK_CAMERA to "వెనుక కెమెరా.",
        Phrase.CAMERA_ON_OFF to "కెమెరా ఆన్ లేదా ఆఫ్.",
        Phrase.NO_CONTACTS to "ఎవరూ దొరకలేదు.",
        Phrase.NO_WHATSAPP to "వాట్సాప్ పని చేయడం లేదు.",
        Phrase.HELP_IDLE to "మనిషిని ఎంచుకోవడానికి పైన లేదా కింద బటన్ నొక్కండి. వీడియో కాల్ కోసం పైన బటన్ నొక్కి పట్టుకోండి. మామూలు కాల్ కోసం కింద బటన్ నొక్కి పట్టుకోండి.",
        Phrase.HELP_RINGING to "ఎత్తడానికి పైన బటన్ నొక్కండి. కట్ చేయడానికి కింద బటన్ నొక్కి పట్టుకోండి.",
        Phrase.HELP_CALL to "కెమెరా మార్చడానికి పైన బటన్ నొక్కండి. కాల్ కట్ చేయడానికి కింద బటన్ నొక్కి పట్టుకోండి, లేదా పవర్ బటన్ నొక్కండి.",
        Phrase.IN_CALL_WITH to "%s తో మాట్లాడుతున్నారు.",
        Phrase.UNKNOWN_CALLER to "ఎవరో",
        Phrase.NOT_SET_UP to "ఫోన్ ఇంకా సెట్ చేయలేదు.",
    )
}
