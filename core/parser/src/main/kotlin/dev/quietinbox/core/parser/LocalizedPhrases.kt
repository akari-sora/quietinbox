package dev.quietinbox.core.parser

import java.text.Normalizer

/**
 * What a messaging app, or Android itself, writes *instead of* a message, in the languages
 * QuietInbox speaks.
 *
 * [hiddenByAndroid] is quoted from Android's own string resources (`redacted_notification_message`,
 * `core/res/res/values-<lang>/strings.xml` of AOSP `main`, read on 2026-12-24): the system puts it
 * in place of a text it takes for a one-time code. Everything else is a guess at common wording,
 * `SYNTHETIC_ONLY` like the rest of the parsers' rules.
 *
 * Only two things are recognised here: a text that hides the message, which is kept and marked, and
 * a bare count, which is not a message. Sentences a person could have written themselves ("sent a
 * photo", "missed call") are deliberately left out for the new languages: a wrong guess there would
 * take a real message away.
 *
 * All phrases are written the way [TextHeuristics.fold] leaves them.
 */
object LocalizedPhrases {
    val hiddenByAndroid: Set<String> = setOf(
        "sensitive notification content hidden",
        "konten notifikasi sensitif disembunyikan",
        "đã ẩn nội dung thông báo nhạy cảm",
        "เนื้อหาการแจ้งเตือนที่ละเอียดอ่อนซ่อนอยู่",
        "contenido sensible de la notificación oculto",
        "se ocultó contenido sensible de la notificación",
        "conteúdo de notificação sensível oculto",
        "conteúdo das notificações sensíveis ocultado",
        "vertrauliche benachrichtigungsinhalte ausgeblendet",
        "le contenu sensible de la notification a été masqué",
        "le contenu confidentiel de la notification est masqué",
        "конфиденциальная информация в уведомлении скрыта",
        "संवेदनशील जानकारी वाली सूचना का कॉन्टेंट छिपा है",
        "تم إخفاء المحتوى الحساس في الإشعار",
        "系統已隱藏含有私密資訊的通知內容",
        "已隱藏敏感通知內容",
        "已隐藏敏感通知内容",
        "プライベートな通知内容は表示されません",
        "민감한 알림 콘텐츠 숨김",
    )

    val newMessage: Set<String> = setOf(
        // English
        "new message", "you have a new message", "you have new messages", "new messages",
        "message", "sent you a message", "you may have new messages",
        // Traditional / Simplified Chinese
        "新訊息", "您有一則新訊息", "你有一則新訊息", "有新訊息", "您有新訊息", "新消息", "您有一条新消息", "你有一条新消息",
        "傳送了一則訊息", "傳送了訊息", "發送了一則訊息", "發送了訊息", "您可能有新消息", "你可能有新消息",
        // Japanese / Korean
        "新着メッセージがあります", "メッセージがあります", "新しいメッセージ", "新しいメッセージがあります",
        "新着メッセージがある可能性があります",
        "새 메시지", "새로운 메시지가 있습니다", "새 메시지가 있습니다", "새 메시지가 있을 수 있습니다", "새로운 메시지가 있을 수 있습니다",
        // Indonesian
        "pesan baru", "anda memiliki pesan baru", "anda punya pesan baru", "kamu punya pesan baru",
        "anda mungkin memiliki pesan baru", "anda mungkin punya pesan baru", "anda mendapat pesan baru",
        // Vietnamese
        "tin nhắn mới", "bạn có tin nhắn mới", "bạn có một tin nhắn mới", "bạn có thể có tin nhắn mới",
        // Thai
        "ข้อความใหม่", "มีข้อความใหม่", "คุณมีข้อความใหม่", "คุณอาจมีข้อความใหม่",
        // Spanish
        "mensaje nuevo", "nuevo mensaje", "mensajes nuevos", "nuevos mensajes",
        "tienes un mensaje nuevo", "tienes un nuevo mensaje", "tienes mensajes nuevos", "tienes nuevos mensajes",
        "es posible que tengas mensajes nuevos", "puede que tengas mensajes nuevos",
        // Portuguese
        "nova mensagem", "novas mensagens", "você tem uma nova mensagem", "você tem novas mensagens",
        "você pode ter novas mensagens", "talvez você tenha novas mensagens",
        // German
        "neue nachricht", "neue nachrichten", "du hast eine neue nachricht", "du hast neue nachrichten",
        "sie haben eine neue nachricht", "sie haben neue nachrichten",
        "du hast möglicherweise neue nachrichten", "möglicherweise hast du neue nachrichten",
        // French
        "nouveau message", "nouveaux messages", "vous avez un nouveau message", "vous avez de nouveaux messages",
        "vous avez peut-être de nouveaux messages", "vous avez peut-être reçu de nouveaux messages",
        // Russian
        "новое сообщение", "новые сообщения", "у вас новое сообщение", "у вас новые сообщения",
        "возможно, у вас есть новые сообщения", "возможно, у вас новые сообщения",
        // Hindi
        "नया मैसेज", "नए मैसेज", "नया संदेश", "नए संदेश", "आपके पास एक नया मैसेज है", "आपके पास नए मैसेज हैं",
        "आपके लिए नया मैसेज है", "हो सकता है आपके पास नए मैसेज हों", "हो सकता है कि आपके पास नए मैसेज हों",
        // Arabic
        "رسالة جديدة", "رسالتان جديدتان", "رسائل جديدة", "لديك رسالة جديدة", "لديك رسائل جديدة",
        "قد تكون لديك رسائل جديدة", "ربما لديك رسائل جديدة",
    )

    /** The app is looking for messages: a status, never a message. */
    val checkingForMessages: Set<String> = setOf(
        "checking for new messages",
        "正在檢查新訊息", "正在检查新消息",
        "新着メッセージを確認中", "新着メッセージを確認しています", "새 메시지 확인 중",
        "memeriksa pesan baru", "sedang memeriksa pesan baru",
        "đang kiểm tra tin nhắn mới",
        "กำลังตรวจสอบข้อความใหม่",
        "buscando mensajes nuevos", "comprobando si hay mensajes nuevos",
        "procurando novas mensagens", "verificando se há novas mensagens",
        "suche nach neuen nachrichten", "es wird nach neuen nachrichten gesucht",
        "recherche de nouveaux messages",
        "проверка новых сообщений", "поиск новых сообщений",
        "नए मैसेज देखे जा रहे हैं", "नए मैसेज की जाँच की जा रही है",
        "جارٍ التحقق من وجود رسائل جديدة", "جارٍ البحث عن رسائل جديدة",
    )

    /** Endings after a name: "Ana sent you a message". The message itself is not in the text. */
    val sentYouAMessage: Set<String> = setOf(
        "sent you a message",
        "傳送了一則訊息給你", "向你傳送了一則訊息", "给你发了一条消息", "向你发送了一条消息",
        "さんからメッセージが届きました", "さんがメッセージを送信しました",
        "님이 메시지를 보냈습니다", "님이 메시지를 보냈어요",
        "mengirimi anda pesan", "mengirim pesan kepada anda", "mengirimkan pesan kepada anda",
        "đã gửi cho bạn một tin nhắn", "đã gửi tin nhắn cho bạn",
        "ส่งข้อความถึงคุณ",
        "te envió un mensaje", "te ha enviado un mensaje",
        "enviou uma mensagem para você", "te enviou uma mensagem",
        "hat dir eine nachricht gesendet", "hat dir eine nachricht geschickt",
        "vous a envoyé un message", "t'a envoyé un message",
        "отправил вам сообщение", "отправила вам сообщение", "отправил(а) вам сообщение",
        "ने आपको मैसेज भेजा", "ने आपको मैसेज भेजा है", "ने आपको एक मैसेज भेजा", "ने आपको एक मैसेज भेजा है",
        "أرسل لك رسالة", "أرسلت لك رسالة", "أرسل إليك رسالة", "أرسلت إليك رسالة",
    )

    /** A bare count of messages. [chatsFirst]: "2 chats: 7 messages" instead of "7 messages from 2 chats". */
    internal class CountPattern(pattern: String, val chatsFirst: Boolean = false) {
        // Digits of every script: Arabic and Hindi notifications may count with their own. Composed
        // like the text it is compared with, or Hindi's dotted letters would never match.
        val regex = Regex("^" + Normalizer.normalize(pattern, Normalizer.Form.NFC).replace("#", """(\p{Nd}+)""") + "$", RegexOption.IGNORE_CASE)
    }

    /**
     * For the new languages a count alone ("3 pesan") is not enough: somebody may have written just
     * that. It has to say that the messages are new or unread, or how many chats they are from.
     * French is the exception: "3 messages" is spelled as in English, whose rule takes it.
     */
    internal val counts: List<CountPattern> = listOf(
        // English
        CountPattern("""#\s+new\s+messages?(?:\s+from\s+#\s+chats?)?"""),
        CountPattern("""#\s+(?:unread\s+)?messages?(?:\s+from\s+#\s+(?:chats?|conversations?))?"""),
        // Chinese
        CountPattern("""#\s*(?:則|条|個)?\s*(?:新|未讀|未读)?(?:訊息|消息)(?:來自|来自)?\s*#?\s*(?:個|个)?(?:聊天室|對話|对话)?"""),
        CountPattern("""(?:來自|来自)\s*#\s*(?:個|个)?(?:聊天室|對話|对话)(?:的)?\s*#\s*(?:則|条)?(?:新)?(?:訊息|消息)""", chatsFirst = true),
        // Japanese
        CountPattern("""#\s*件の(?:新着|新しい|未読)メッセージ(?:があります)?"""),
        CountPattern("""(?:新着|未読)メッセージ(?:が)?\s*#\s*件(?:あります)?"""),
        CountPattern("""#\s*(?:件|個)のチャットから(?:の)?\s*#\s*件の(?:新着|新しい|未読)?メッセージ""", chatsFirst = true),
        // Korean
        CountPattern("""(?:새|새로운|읽지 않은)\s*메시지\s*#\s*개"""),
        CountPattern("""#\s*개의\s*(?:새|새로운|읽지 않은)\s*메시지"""),
        CountPattern("""#\s*개(?:의)?\s*(?:채팅방|채팅|대화)(?:에서|의)?(?:\s*온)?\s*(?:새\s*)?메시지\s*#\s*개""", chatsFirst = true),
        // Indonesian
        CountPattern("""#\s+pesan\s+(?:baru|belum dibaca)(?:\s+dari\s+#\s+(?:chat|obrolan|percakapan))?"""),
        CountPattern("""#\s+pesan\s+dari\s+#\s+(?:chat|obrolan|percakapan)"""),
        // Vietnamese
        CountPattern("""#\s+tin nhắn\s+(?:mới|chưa đọc)(?:\s+từ\s+#\s+(?:cuộc trò chuyện|đoạn chat|cuộc hội thoại))?"""),
        CountPattern("""#\s+tin nhắn\s+từ\s+#\s+(?:cuộc trò chuyện|đoạn chat|cuộc hội thoại)"""),
        // Thai
        CountPattern("""(?:ข้อความใหม่\s*)?#\s*ข้อความ(?:ใหม่|ที่ยังไม่ได้อ่าน)(?:\s*จาก\s*#\s*(?:แชท|แชต|การสนทนา))?"""),
        CountPattern("""ข้อความ(?:ใหม่|ที่ยังไม่ได้อ่าน)\s*#\s*(?:ข้อความ|รายการ)(?:\s*จาก\s*#\s*(?:แชท|แชต|การสนทนา))?"""),
        CountPattern("""#\s*ข้อความ\s*จาก\s*#\s*(?:แชท|แชต|การสนทนา)"""),
        // Spanish
        CountPattern("""#\s+(?:mensajes?\s+(?:nuevos?|sin leer|no leídos?)|nuevos?\s+mensajes?)(?:\s+(?:de|en)\s+#\s+(?:chats?|conversación|conversaciones))?"""),
        CountPattern("""#\s+mensajes?\s+(?:de|en)\s+#\s+(?:chats?|conversación|conversaciones)"""),
        // Portuguese
        CountPattern("""#\s+(?:(?:mensagem|mensagens)\s+(?:novas?|não lidas?)|novas?\s+(?:mensagem|mensagens))(?:\s+(?:de|em)\s+#\s+(?:conversas?|chats?))?"""),
        CountPattern("""#\s+(?:mensagem|mensagens)\s+(?:de|em)\s+#\s+(?:conversas?|chats?)"""),
        // German
        CountPattern("""#\s+(?:neue|ungelesene)\s+Nachricht(?:en)?(?:\s+(?:aus|von|in)\s+#\s+(?:Chats?|Unterhaltung(?:en)?))?"""),
        CountPattern("""#\s+Nachricht(?:en)?\s+(?:aus|von|in)\s+#\s+(?:Chats?|Unterhaltung(?:en)?)"""),
        // French
        CountPattern("""#\s+(?:nouveaux?\s+messages?|messages?\s+non lus?)(?:\s+(?:de|dans)\s+#\s+(?:discussions?|conversations?|chats?))?"""),
        CountPattern("""#\s+messages?\s+(?:de|dans)\s+#\s+(?:discussions?|conversations?|chats?)"""),
        // Russian
        CountPattern("""#\s+(?:нов(?:ое|ых|ые)|непрочитанн(?:ое|ых|ые))\s+сообщени[еяй](?:\s+(?:из|в)\s+#\s+чат(?:а|е|ов|ах))?"""),
        CountPattern("""#\s+сообщени[еяй]\s+(?:из|в)\s+#\s+чат(?:а|е|ов|ах)"""),
        // Hindi
        CountPattern("""#\s+(?:नया|नए|अपठित|बिना पढ़े)\s+(?:मैसेज|संदेश)"""),
        CountPattern("""#\s+चैट\s+(?:से|में|के)\s+#\s+(?:(?:नया|नए|अपठित)\s+)?(?:मैसेज|संदेश)""", chatsFirst = true),
        // Arabic
        CountPattern("""#\s+(?:رسالة|رسائل)\s+(?:جديدة|غير مقروءة)(?:\s+من\s+#\s+(?:دردشة|دردشات|محادثة|محادثات))?"""),
        CountPattern("""#\s+(?:رسالة|رسائل)\s+من\s+#\s+(?:دردشة|دردشات|محادثة|محادثات)"""),
    )
}
