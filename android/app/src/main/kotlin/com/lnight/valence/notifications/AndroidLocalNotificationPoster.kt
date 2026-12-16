package com.lnight.valence.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lnight.valence.MainActivity
import com.lnight.valence.R
import com.lnight.valence.core.model.ContactId
import com.lnight.valence.core.model.MessageKind
import com.lnight.valence.core.model.NotificationCandidate
import com.lnight.valence.core.model.NotificationContentMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidLocalNotificationPoster
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : LocalNotificationPoster {
        private val notificationManager = NotificationManagerCompat.from(context)

        override fun createChannel() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_messages),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_messages_description)
                }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }

        override fun areNotificationsEnabled(): Boolean = notificationManager.areNotificationsEnabled()

        override fun post(
            candidates: List<NotificationCandidate>,
            contentMode: NotificationContentMode,
        ) {
            val latest = candidates.maxByOrNull(NotificationCandidate::sentAtMillis) ?: return
            val senderName = latest.senderName.ifBlank { latest.senderMailboxId }
            val unreadCount = latest.unreadCount.coerceAtLeast(candidates.size)
            val title =
                if (contentMode == NotificationContentMode.FULL_CONTENT) {
                    senderName
                } else {
                    context.getString(R.string.notification_generic_title)
                }
            val publicVersion = genericNotification(latest.contactId).build()
            val builder =
                NotificationCompat
                    .Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_dialog_email)
                    .setContentTitle(title)
                    .setContentIntent(contentIntent(latest.contactId))
                    .setAutoCancel(true)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(publicVersion)
                    .setOnlyAlertOnce(true)
                    .setNumber(unreadCount)
            if (contentMode == NotificationContentMode.FULL_CONTENT) {
                builder
                    .setContentText(
                        if (candidates.size > 1 || unreadCount > 1) {
                            context.getString(R.string.notification_unread_summary, unreadCount)
                        } else {
                            displayBody(latest)
                        },
                    )
            }
            notificationManager.notify(latest.contactId.value, NOTIFICATION_ID, builder.build())
        }

        override fun cancel(contactId: ContactId) {
            notificationManager.cancel(contactId.value, NOTIFICATION_ID)
        }

        private fun genericNotification(contactId: ContactId): NotificationCompat.Builder =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(context.getString(R.string.notification_generic_title))
                .setContentText(context.getString(R.string.notification_generic_title))
                .setContentIntent(contentIntent(contactId))
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

        private fun displayBody(candidate: NotificationCandidate): String =
            when (candidate.kind) {
                MessageKind.Text -> {
                    candidate.body?.takeIf(String::isNotBlank)
                        ?: context.getString(R.string.notification_message_unavailable)
                }

                MessageKind.Attachment -> {
                    context.getString(R.string.notification_encrypted_attachment)
                }

                MessageKind.System -> {
                    context.getString(R.string.notification_message_unavailable)
                }
            }

        private fun contentIntent(contactId: ContactId): PendingIntent {
            val contactValue = contactId.value
            val intent =
                Intent(context, MainActivity::class.java)
                    .setAction(ACTION_OPEN_CONVERSATION)
                    .setData(Uri.parse("valence://conversation/${Uri.encode(contactValue)}"))
                    .putExtra(EXTRA_CONVERSATION_CONTACT_ID, contactValue)
            return PendingIntent.getActivity(
                context,
                contactValue.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        companion object {
            const val EXTRA_CONVERSATION_CONTACT_ID = "com.lnight.valence.CONVERSATION_CONTACT_ID"
            const val ACTION_OPEN_CONVERSATION = "com.lnight.valence.OPEN_CONVERSATION"
            const val CHANNEL_ID = "messages"
            private const val NOTIFICATION_ID = 0
        }
    }
