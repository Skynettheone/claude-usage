package io.github.skynettheone.gauge.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.skynettheone.gauge.MainActivity
import io.github.skynettheone.gauge.R
import io.github.skynettheone.gauge.data.ActivityLog
import io.github.skynettheone.gauge.data.LogKind
import io.github.skynettheone.gauge.domain.Event
import io.github.skynettheone.gauge.domain.LimitKind
import io.github.skynettheone.gauge.domain.LoggedEvent
import io.github.skynettheone.gauge.domain.NotifyKind
import io.github.skynettheone.gauge.domain.UsageSnapshot
import io.github.skynettheone.gauge.domain.bestAccount
import io.github.skynettheone.gauge.domain.channel
import io.github.skynettheone.gauge.ui.alias
import io.github.skynettheone.gauge.ui.notification
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/** Shows the events that should notify, each kind in its own channel. */
class Notifier(private val context: Context, private val log: ActivityLog) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannels(
            NotifyKind.entries.map { NotificationChannel(it.name, it.label, NotificationManager.IMPORTANCE_DEFAULT) },
        )
    }

    /** A sample notification, with real numbers. */
    fun test(snapshot: UsageSnapshot?) {
        val now = Clock.System.now()
        val alias = snapshot?.let { bestAccount(it.accounts, now) }?.alias ?: "personal"
        val event = Event.UsableAgain(alias, LimitKind.FiveHour, null)
        val words = event.notification(snapshot ?: UsageSnapshot(schemaVersion = 1, generatedAt = now, accounts = emptyList()), now, TimeZone.currentSystemDefault()) ?: return
        manager.notify(0, card(NotifyKind.UsableAgain, alias, "Test: ${words.title}", words.text, 0))
    }

    suspend fun post(events: List<LoggedEvent>, snapshot: UsageSnapshot, now: Instant) {
        for ((event, notify) in events) {
            val kind = event.channel ?: continue
            if (!notify) continue
            val words = event.notification(snapshot, now, TimeZone.currentSystemDefault()) ?: continue
            if (!manager.areNotificationsEnabled()) {
                log.add(LogKind.Failure, words.title, "Notification blocked by Android")
                continue
            }
            val alias = event.alias.orEmpty()
            // One per account and kind: a newer one replaces it.
            val id = "$kind/$alias".hashCode()
            manager.notify(id, card(kind, alias, words.title, words.text, id))
            log.add(LogKind.Notification, words.title)
        }
    }

    private fun card(kind: NotifyKind, alias: String, title: String, text: String, id: Int): Notification {
        val open = Intent(context, MainActivity::class.java).putExtra(ALIAS, alias)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return Notification.Builder(context, kind.name)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.spark))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true)
            .build()
    }

    companion object {
        const val ALIAS = "alias"
    }
}
