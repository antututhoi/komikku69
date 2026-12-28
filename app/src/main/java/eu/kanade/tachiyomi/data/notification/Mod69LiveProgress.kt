package eu.kanade.tachiyomi.data.notification

import android.os.Build
import androidx.core.app.NotificationCompat
import tachiyomi.domain.download.service.DownloadPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

// KMK -->
/** 69 mod FRK-11: Android 16 shows a progress notification as a small live chip in the status bar. */
object Mod69LiveProgress {

    val isOn get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA &&
        Injekt.get<DownloadPreferences>().mod69LiveProgress().get()

    fun show(builder: NotificationCompat.Builder, done: Int, total: Int) {
        if (!isOn || total <= 0) {
            hide(builder)
            return
        }
        builder
            .setStyle(
                NotificationCompat.ProgressStyle()
                    .addProgressSegment(NotificationCompat.ProgressStyle.Segment(total))
                    .setProgress(done.coerceIn(0, total)),
            )
            .setShortCriticalText("${done * 100 / total}%")
            .setRequestPromotedOngoing(true)
    }

    fun hide(builder: NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return
        builder.setStyle(null).setShortCriticalText(null).setRequestPromotedOngoing(false)
    }
}
// KMK <--
