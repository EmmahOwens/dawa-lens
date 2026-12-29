package com.dawainnovation.lens.core.updater

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * In-process event bus bridging [AppUpdateInstallReceiver] to the foreground [DawaAppShell]
 * so Android 14–16 confirmation dialogs are launched from an active Activity rather than
 * being dropped by Background Activity Launch (BAL) restrictions.
 */
object AppUpdateInstallBus {
    private val _events = MutableSharedFlow<AppInstallEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<AppInstallEvent> = _events.asSharedFlow()

    @Volatile
    var hasActiveForegroundCollector: Boolean = false

    fun emit(event: AppInstallEvent) {
        _events.tryEmit(event)
    }
}

class AppUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_INTENT,
                    Intent::class.java,
                ) ?: return

                if (AppUpdateInstallBus.hasActiveForegroundCollector) {
                    AppUpdateInstallBus.emit(AppInstallEvent.ConfirmRequired(confirmIntent, sessionId))
                } else {
                    runCatching {
                        context.startActivity(
                            Intent(confirmIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateInstallBus.emit(AppInstallEvent.Succeeded)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateInstallBus.emit(AppInstallEvent.Cancelled(sessionId))
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = "This update was signed with a different key than your installed version. Please back up your data (or sign in to cloud sync), uninstall the current app, and install the latest release.",
                        canFallbackToActionView = false,
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = "Not enough storage space to install this update. Free up space and try again.",
                        canFallbackToActionView = false,
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = "This update package isn't compatible with your device architecture or Android version.",
                        canFallbackToActionView = false,
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = "The downloaded update file is invalid or corrupted. Please download it again.",
                        canFallbackToActionView = false,
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                val friendly = rawMessage?.takeIf { it.isNotBlank() }
                    ?: "Android blocked the direct installation session."
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = friendly,
                        canFallbackToActionView = true,
                    )
                )
            }

            else -> {
                val friendly = rawMessage?.takeIf { it.isNotBlank() }
                    ?: "The update installation could not complete."
                AppUpdateInstallBus.emit(
                    AppInstallEvent.Failed(
                        status = status,
                        message = friendly,
                        canFallbackToActionView = true,
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.dawainnovation.lens.action.APP_UPDATE_INSTALL_RESULT"
    }
}
