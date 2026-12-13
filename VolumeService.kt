package com.abood.zakariya

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * خدمة الجلسة. تعمل والشاشة مقفلة أو والتطبيق بالخلفية.
 * جلسة وسائط بمستوى صوت بعيد تستقبل ضغطات أزرار الصوت (الاثنان = +١)،
 * ومعها صوت صامت حتى يعتبر النظام أن هناك وسائط شغالة ويوجّه الأزرار إليها.
 */
class VolumeService : Service() {

    companion object {
        @Volatile
        var running = false

        /** صفحة القبلة أو القرآن مفتوحة والشاشة شغالة: لا نعدّ. */
        @Volatile
        var blockCount = false
        const val ACTION_STOP = "com.abood.zakariya.STOP"
        private const val CHANNEL = "session"
        private const val NOTIF_ID = 1
    }

    private var session: MediaSession? = null
    private var track: AudioTrack? = null
    private val main = Handler(Looper.getMainLooper())
    private var lastPress = 0L
    private val storeListener: () -> Unit = { updateNotification() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        createChannel()
        ServiceCompat.startForeground(
            this,
            NOTIF_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        startSession()
        startSilence()
        running = true
        Store.addListener(storeListener)
        Store.notifyChanged()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    /** سحب التطبيق من التطبيقات المفتوحة يوقف الجلسة فورًا. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        Store.removeListener(storeListener)
        try {
            session?.isActive = false
            session?.release()
        } catch (e: Exception) {
            // نكمل الإيقاف
        }
        session = null
        try {
            track?.stop()
            track?.release()
        } catch (e: Exception) {
            // نكمل الإيقاف
        }
        track = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        Store.notifyChanged()
        super.onDestroy()
    }

    private fun startSession() {
        try {
            val s = MediaSession(this, "ZakariyaSession")
            val provider = object : VolumeProvider(VolumeProvider.VOLUME_CONTROL_RELATIVE, 100, 50) {
                override fun onAdjustVolume(direction: Int) {
                    if (direction == 0) return
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastPress < 100L) return
                    lastPress = now
                    if (blockCount) return
                    main.post { Store.bump() }
                }
            }
            s.setPlaybackToRemote(provider)
            s.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(0L)
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                    .build()
            )
            s.isActive = true
            session = s
        } catch (e: Exception) {
            session = null
        }
    }

    private fun startSilence() {
        try {
            val sampleRate = 8000
            val silence = ShortArray(sampleRate)
            val t = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(silence.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            t.write(silence, 0, silence.size)
            t.setLoopPoints(0, silence.size, -1)
            t.play()
            track = t
        } catch (e: Exception) {
            track = null
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "الجلسة", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, VolumeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFD9B24C.toInt())
            .setContentTitle("الجلسة نشطة")
            .setContentText("المسبحة: " + arabicNum(Store.count()))
            .setContentIntent(open)
            .addAction(0, "إنهاء", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification())
    }
}
