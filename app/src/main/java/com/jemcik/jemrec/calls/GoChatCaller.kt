package com.jemcik.jemrec.calls

/** GoChat 1.0.106 call labels and templates, independent of notification IDs.
 *  The app can use a different language from JemRec or the phone. */
internal object GoChatCaller {
    private val incoming = Regex(
        """incoming(?: group)?(?: audio| video| voice)? call|مكالمة(?: صوتية| فيديو| جماعية)? واردة""" +
            """|इनकमिंग(?: ग्रुप| वीडियो| वॉइस)? कॉल""",
        RegexOption.IGNORE_CASE,
    )
    private val status = Regex(
        """(?:(?:ongoing|on-going|outgoing|missed|active|encrypted) )?(?:group )?(?:(?:voice|video|audio) )?call""" +
            """|in (?:a )?call(?: • tap to return)?|call (?:in progress|ended|failed|is on hold)""" +
            """|calling|connecting|reconnecting|ringing|dialing|dialling|audio|video|incoming|outgoing""" +
            """|tap to (?:return to|answer|end) (?:the )?call|(?:• )?unknown caller""" +
            """|مكالمة(?: صوتية| فيديو)?(?: جارية| صادرة| جماعية)?|جار[يٍ]? ال[اإ]تصال|يرن|(?:• )?متصل مجهول""" +
            """|داخل المكالمة(?: • اضغط للعودة)?|أنقر للعودة إلى الاتصال|انتهت المكالمة|فشلت المكالمة""" +
            """|(?:चल रही |ग्रुप )?(?:वॉइस |ऑडियो |वीडियो |आउटगोइंग )?कॉल|कॉलिंग|कनेक्टिंग|रिंगिंग|वीडियो|ऑडियो""" +
            """|कॉल में(?: • वापस लौटने के लिए टैप करें)?|कॉल पर लौटने के लिए टैप करें|(?:• )?अज्ञात कॉलर""" +
            """|(?:\d{1,2}:)?\d{1,2}:\d{2}""",
        RegexOption.IGNORE_CASE,
    )
    private val from = Regex("""(?:(?:incoming )?(?:(?:voice|video|audio) )?call from|مكالمة (?:واردة )?من)\s+(.+)""", RegexOption.IGNORE_CASE)
    private val outgoing = Regex(
        """(?:(?:(?:voice|video|audio) )?call (?:with|to)|calling|جاري الاتصال(?: ب)?|مكالمة (?:صوتية|فيديو) إلى)\s+(.+)""",
        RegexOption.IGNORE_CASE,
    )
    private val outgoingHindi = Regex("""(.+) (?:पर कॉल किया जा रहा है|को (?:वीडियो|वॉइस) कॉल)""")

    fun isCall(title: String?, text: String?): Boolean = listOfNotNull(title, text).any { raw ->
        val line = raw.trim().trimEnd('.', '…').trimEnd()
        incoming.matches(line) || status.matches(line) || from.matches(line) ||
            outgoing.matches(line) || outgoingHindi.matches(line) ||
            (line.contains("GoChat", ignoreCase = true) && line.contains("call", ignoreCase = true))
    }

    fun isIncoming(title: String?, text: String?): Boolean = listOfNotNull(title, text).any {
        incoming.matches(it.trim()) || from.matches(it.trim())
    }

    fun name(label: String, person: String?, title: String?, text: String?): String? {
        // A structured name is literal. Only notification lines wrap it in call controls.
        fun candidate(value: String?): String? = VoipCallNotes.clean(value, label)?.takeUnless {
            val plain = it.trimEnd('.', '…').trimEnd()
            plain.isEmpty() || incoming.matches(plain) || status.matches(plain)
        }
        candidate(person)?.let { return it }
        return listOfNotNull(title, text).firstNotNullOfOrNull { raw ->
            val line = raw.trim().substringBefore(" | ").trimEnd('…').removeSuffix("...").trimEnd()
            val match = from.matchEntire(line) ?: outgoing.matchEntire(line) ?: outgoingHindi.matchEntire(line)
            candidate(match?.groupValues?.get(1) ?: line)
        }
    }
}
