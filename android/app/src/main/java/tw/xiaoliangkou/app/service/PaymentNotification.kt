package tw.xiaoliangkou.app.service

import android.app.Notification
import androidx.core.app.NotificationCompat
import tw.xiaoliangkou.app.core.PaymentAmounts
import tw.xiaoliangkou.app.core.PaymentMethods
import tw.xiaoliangkou.app.core.PaymentRules

/** Android 的標題、展開文字、多行摘要和訊息卡。通知原文只在本機解析時短暫存在。 */
internal object PaymentNotification {
    data class Part(val title: String?, val text: String, val messageTime: Long? = null)

    fun read(n: Notification): List<Part> {
        val extras = n.extras ?: return emptyList()
        fun field(name: String) = extras.getCharSequence(name)?.toString()?.trim()?.take(4096)?.takeIf { it.isNotEmpty() }
        val conversation = field(Notification.EXTRA_CONVERSATION_TITLE)
        val title = conversation ?: field(Notification.EXTRA_TITLE_BIG) ?: field(Notification.EXTRA_TITLE)
        val messages = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages
        }.getOrNull().orEmpty()
        if (messages.isNotEmpty()) {
            return messages.takeLast(25).mapNotNull { message ->
                val body = message.text?.toString()?.trim()?.take(4096)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                // 群組名稱不可被其中一位成員的暱稱取代。單人對話則依各封訊息判斷寄件人。
                val sender = message.person?.name?.toString()?.takeIf { it.isNotBlank() }
                Part(conversation ?: sender ?: title, body, message.timestamp.takeIf { it > 0L })
            }.distinct()
        }
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty()
            .takeLast(24).mapNotNull { it?.toString()?.trim()?.take(4096)?.takeIf(String::isNotBlank) }
        if (lines.isNotEmpty()) {
            // InboxStyle 可能是數筆付款，也可能只是同一張收據拆成「金額 / 店家 / 餘額」。
            val charges = lines.count {
                val text = PaymentMethods.normalize(it)
                PaymentRules.aboutMoney(text) && PaymentAmounts.read(text) != null
            }
            return if (charges > 1) lines.distinct().map { Part(title, it) }
            else listOf(Part(title, lines.joinToString("\n").take(4096)))
        }
        val body = field(Notification.EXTRA_BIG_TEXT) ?: field(Notification.EXTRA_TEXT)
            ?: field(Notification.EXTRA_SUMMARY_TEXT) ?: field(Notification.EXTRA_SUB_TEXT)
        return if (body == null && title == null) emptyList() else listOf(Part(title, body.orEmpty()))
    }
}
