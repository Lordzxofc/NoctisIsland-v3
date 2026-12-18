package com.lord.noctisisland.service

import android.app.Notification
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lord.noctisisland.core.IslandHub
import com.lord.noctisisland.core.IslandNotification
import com.lord.noctisisland.core.IslandPrefs
import com.lord.noctisisland.core.ReplyAction
import com.lord.noctisisland.features.IslandMediaController

class NoctisNotificationListener : NotificationListenerService() {

    private lateinit var prefs: IslandPrefs
    private lateinit var mediaController: IslandMediaController

    override fun onListenerConnected() {
        super.onListenerConnected()
        prefs = IslandPrefs(this)
        mediaController = IslandMediaController(this)
        IslandHub.setNotificationConnected(true)
        mediaController.start()
    }

    override fun onListenerDisconnected() {
        if (::mediaController.isInitialized) {
            mediaController.stop()
        }
        IslandHub.setNotificationConnected(false)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (::mediaController.isInitialized) {
            mediaController.stop()
        }
        IslandHub.setNotificationConnected(false)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!::prefs.isInitialized) prefs = IslandPrefs(this)
        if (!prefs.masterEnabled) return

        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        if (!prefs.isNotifAllowed(pkg)) return

        val notif = sbn.notification ?: return
        // Ignore ongoing background services & group summaries
        if (sbn.isOngoing) return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        // Media notifications are handled cleanly via MediaSessionManager
        if (notif.category == Notification.CATEGORY_TRANSPORT) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = if (bigText.isNotEmpty()) {
            bigText
        } else {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        }

        if (title.isEmpty() && text.isEmpty()) return

        val appName = resolveAppName(pkg)
        val smallIcon = try {
            notif.smallIcon?.loadDrawable(this)
        } catch (_: Exception) {
            null
        }

        var replyAction: ReplyAction? = null
        var extraLabel: String? = null
        var extraIntent: android.app.PendingIntent? = null

        notif.actions?.forEach { act ->
            val remoteInputs = act.remoteInputs
            if (replyAction == null && !remoteInputs.isNullOrEmpty() && act.actionIntent != null) {
                replyAction = ReplyAction(
                    label = act.title?.toString()?.trim().orEmpty().ifEmpty { "Responder" },
                    pendingIntent = act.actionIntent,
                    remoteInput = remoteInputs[0]
                )
            } else if (extraIntent == null && act.actionIntent != null && !act.title.isNullOrBlank()) {
                extraLabel = act.title.toString().trim()
                extraIntent = act.actionIntent
            }
        }

        val item = IslandNotification(
            key = sbn.key,
            packageName = pkg,
            appName = appName,
            title = title.ifEmpty { appName },
            text = text,
            icon = smallIcon,
            contentIntent = notif.contentIntent,
            replyAction = replyAction,
            extraActionLabel = extraLabel,
            extraActionIntent = extraIntent,
            postedAtMs = sbn.postTime
        )

        IslandHub.showNotification(item, prefs.notifTimeoutMs)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        IslandHub.removeNotification(sbn.key)
    }

    private fun resolveAppName(pkg: String): String {
        return try {
            val ai = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
    }
}
