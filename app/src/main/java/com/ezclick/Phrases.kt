package com.ezclick

import java.util.Locale

/** Everything the phone says out loud. */
enum class Phrase {
    READY, CALLING_VIDEO, CALLING_VOICE, INCOMING, INCOMING_VIDEO, ANSWERING, REJECTED,
    CALL_ENDED, FRONT_CAMERA, BACK_CAMERA, CAMERA_ON_OFF, NO_CONTACTS, NO_WHATSAPP,
    HELP_IDLE, HELP_RINGING, HELP_CALL, IN_CALL_WITH, UNKNOWN_CALLER, NOT_SET_UP,
}

/**
 * Spoken sentences in each language. %s is replaced by a person's name.
 * To add a language, copy the "en" block, translate it and add it to LANGUAGES.
 */
object Phrases {
    val LANGUAGES = linkedMapOf(
        "hi" to "Hindi / हिन्दी",
        "te" to "Telugu / తెలుగు",
        "kn" to "Kannada / ಕನ್ನಡ",
        "ta" to "Tamil / தமிழ்",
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
            Phrase.CALLING_VIDEO to "Video calling %s.",
            Phrase.CALLING_VOICE to "Calling %s.",
            Phrase.INCOMING to "Call from %s. Press the top button to answer.",
            Phrase.INCOMING_VIDEO to "Video call from %s. Press the top button to answer.",
            Phrase.ANSWERING to "Answering.",
            Phrase.REJECTED to "Call rejected.",
            Phrase.CALL_ENDED to "Call ended.",
            Phrase.FRONT_CAMERA to "Front camera.",
            Phrase.BACK_CAMERA to "Back camera.",
            Phrase.CAMERA_ON_OFF to "Camera on or off.",
            Phrase.NO_CONTACTS to "No people found.",
            Phrase.NO_WHATSAPP to "WhatsApp is not working.",
            Phrase.HELP_IDLE to "Press the top or bottom button to choose a person. Hold the top button for a video call. Hold the bottom button for a voice call.",
            Phrase.HELP_RINGING to "Press the top button to answer. Hold the bottom button to reject.",
            Phrase.HELP_CALL to "Press the top button to change the camera. Hold the bottom button, or press power, to end the call.",
            Phrase.IN_CALL_WITH to "Talking with %s.",
            Phrase.UNKNOWN_CALLER to "someone",
            Phrase.NOT_SET_UP to "Phone is not set up yet.",
        ),
        "hi" to mapOf(
            Phrase.READY to "फ़ोन तैयार है।",
            Phrase.CALLING_VIDEO to "%s को वीडियो कॉल कर रहे हैं।",
            Phrase.CALLING_VOICE to "%s को कॉल कर रहे हैं।",
            Phrase.INCOMING to "%s का कॉल आ रहा है। उठाने के लिए ऊपर वाला बटन दबाइए।",
            Phrase.INCOMING_VIDEO to "%s का वीडियो कॉल आ रहा है। उठाने के लिए ऊपर वाला बटन दबाइए।",
            Phrase.ANSWERING to "कॉल उठा रहे हैं।",
            Phrase.REJECTED to "कॉल काट दिया।",
            Phrase.CALL_ENDED to "कॉल खत्म हो गया।",
            Phrase.FRONT_CAMERA to "सामने वाला कैमरा।",
            Phrase.BACK_CAMERA to "पीछे वाला कैमरा।",
            Phrase.CAMERA_ON_OFF to "कैमरा चालू या बंद।",
            Phrase.NO_CONTACTS to "कोई नंबर नहीं मिला।",
            Phrase.NO_WHATSAPP to "व्हाट्सऐप नहीं चल रहा।",
            Phrase.HELP_IDLE to "आदमी चुनने के लिए ऊपर या नीचे वाला बटन दबाइए। वीडियो कॉल के लिए ऊपर वाला बटन दबाकर रखिए। सिर्फ़ आवाज़ वाले कॉल के लिए नीचे वाला बटन दबाकर रखिए।",
            Phrase.HELP_RINGING to "उठाने के लिए ऊपर वाला बटन दबाइए। काटने के लिए नीचे वाला बटन दबाकर रखिए।",
            Phrase.HELP_CALL to "कैमरा बदलने के लिए ऊपर वाला बटन दबाइए। कॉल काटने के लिए नीचे वाला बटन दबाकर रखिए, या पावर बटन दबाइए।",
            Phrase.IN_CALL_WITH to "%s से बात हो रही है।",
            Phrase.UNKNOWN_CALLER to "किसी",
            Phrase.NOT_SET_UP to "फ़ोन अभी सेट नहीं हुआ है।",
        ),
        "te" to mapOf(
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
        ),
        "kn" to mapOf(
            Phrase.READY to "ಫೋನ್ ಸಿದ್ಧವಾಗಿದೆ.",
            Phrase.CALLING_VIDEO to "%s ಅವರಿಗೆ ವೀಡಿಯೊ ಕಾಲ್ ಮಾಡುತ್ತಿದ್ದೇವೆ.",
            Phrase.CALLING_VOICE to "%s ಅವರಿಗೆ ಕಾಲ್ ಮಾಡುತ್ತಿದ್ದೇವೆ.",
            Phrase.INCOMING to "%s ಅವರಿಂದ ಕಾಲ್ ಬರುತ್ತಿದೆ. ಎತ್ತಲು ಮೇಲಿನ ಬಟನ್ ಒತ್ತಿ.",
            Phrase.INCOMING_VIDEO to "%s ಅವರಿಂದ ವೀಡಿಯೊ ಕಾಲ್ ಬರುತ್ತಿದೆ. ಎತ್ತಲು ಮೇಲಿನ ಬಟನ್ ಒತ್ತಿ.",
            Phrase.ANSWERING to "ಕಾಲ್ ಎತ್ತುತ್ತಿದ್ದೇವೆ.",
            Phrase.REJECTED to "ಕಾಲ್ ಕಟ್ ಮಾಡಿದೆವು.",
            Phrase.CALL_ENDED to "ಕಾಲ್ ಮುಗಿಯಿತು.",
            Phrase.FRONT_CAMERA to "ಮುಂದಿನ ಕ್ಯಾಮೆರಾ.",
            Phrase.BACK_CAMERA to "ಹಿಂದಿನ ಕ್ಯಾಮೆರಾ.",
            Phrase.CAMERA_ON_OFF to "ಕ್ಯಾಮೆರಾ ಆನ್ ಅಥವಾ ಆಫ್.",
            Phrase.NO_CONTACTS to "ಯಾರೂ ಸಿಗಲಿಲ್ಲ.",
            Phrase.NO_WHATSAPP to "ವಾಟ್ಸಾಪ್ ಕೆಲಸ ಮಾಡುತ್ತಿಲ್ಲ.",
            Phrase.HELP_IDLE to "ವ್ಯಕ್ತಿಯನ್ನು ಆರಿಸಲು ಮೇಲಿನ ಅಥವಾ ಕೆಳಗಿನ ಬಟನ್ ಒತ್ತಿ. ವೀಡಿಯೊ ಕಾಲ್‌ಗೆ ಮೇಲಿನ ಬಟನ್ ಒತ್ತಿ ಹಿಡಿಯಿರಿ. ಸಾಮಾನ್ಯ ಕಾಲ್‌ಗೆ ಕೆಳಗಿನ ಬಟನ್ ಒತ್ತಿ ಹಿಡಿಯಿರಿ.",
            Phrase.HELP_RINGING to "ಎತ್ತಲು ಮೇಲಿನ ಬಟನ್ ಒತ್ತಿ. ಕಟ್ ಮಾಡಲು ಕೆಳಗಿನ ಬಟನ್ ಒತ್ತಿ ಹಿಡಿಯಿರಿ.",
            Phrase.HELP_CALL to "ಕ್ಯಾಮೆರಾ ಬದಲಿಸಲು ಮೇಲಿನ ಬಟನ್ ಒತ್ತಿ. ಕಾಲ್ ಕಟ್ ಮಾಡಲು ಕೆಳಗಿನ ಬಟನ್ ಒತ್ತಿ ಹಿಡಿಯಿರಿ, ಅಥವಾ ಪವರ್ ಬಟನ್ ಒತ್ತಿ.",
            Phrase.IN_CALL_WITH to "%s ಅವರ ಜೊತೆ ಮಾತನಾಡುತ್ತಿದ್ದೀರಿ.",
            Phrase.UNKNOWN_CALLER to "ಯಾರೋ",
            Phrase.NOT_SET_UP to "ಫೋನ್ ಇನ್ನೂ ಸಿದ್ಧಪಡಿಸಿಲ್ಲ.",
        ),
        "ta" to mapOf(
            Phrase.READY to "போன் தயார்.",
            Phrase.CALLING_VIDEO to "%s க்கு வீடியோ கால் செய்கிறோம்.",
            Phrase.CALLING_VOICE to "%s க்கு கால் செய்கிறோம்.",
            Phrase.INCOMING to "%s இடமிருந்து கால் வருகிறது. எடுக்க மேல் பட்டனை அழுத்துங்கள்.",
            Phrase.INCOMING_VIDEO to "%s இடமிருந்து வீடியோ கால் வருகிறது. எடுக்க மேல் பட்டனை அழுத்துங்கள்.",
            Phrase.ANSWERING to "கால் எடுக்கிறோம்.",
            Phrase.REJECTED to "கால் துண்டிக்கப்பட்டது.",
            Phrase.CALL_ENDED to "கால் முடிந்தது.",
            Phrase.FRONT_CAMERA to "முன் கேமரா.",
            Phrase.BACK_CAMERA to "பின் கேமரா.",
            Phrase.CAMERA_ON_OFF to "கேமரா ஆன் அல்லது ஆஃப்.",
            Phrase.NO_CONTACTS to "யாரும் இல்லை.",
            Phrase.NO_WHATSAPP to "வாட்ஸ்அப் வேலை செய்யவில்லை.",
            Phrase.HELP_IDLE to "ஆளைத் தேர்ந்தெடுக்க மேல் அல்லது கீழ் பட்டனை அழுத்துங்கள். வீடியோ காலுக்கு மேல் பட்டனை அழுத்திப் பிடியுங்கள். சாதாரண காலுக்கு கீழ் பட்டனை அழுத்திப் பிடியுங்கள்.",
            Phrase.HELP_RINGING to "எடுக்க மேல் பட்டனை அழுத்துங்கள். துண்டிக்க கீழ் பட்டனை அழுத்திப் பிடியுங்கள்.",
            Phrase.HELP_CALL to "கேமராவை மாற்ற மேல் பட்டனை அழுத்துங்கள். காலை துண்டிக்க கீழ் பட்டனை அழுத்திப் பிடியுங்கள், அல்லது பவர் பட்டனை அழுத்துங்கள்.",
            Phrase.IN_CALL_WITH to "%s உடன் பேசுகிறீர்கள்.",
            Phrase.UNKNOWN_CALLER to "யாரோ",
            Phrase.NOT_SET_UP to "போன் இன்னும் அமைக்கப்படவில்லை.",
        ),
    )
}
