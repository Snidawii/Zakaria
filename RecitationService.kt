package com.abood.zakariya

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.concurrent.Executors

/** خدمة تلاوة القرآن آية آية، تعمل بالخلفية وبالشاشة المقفلة مع إشعار تحكم. */
class RecitationService : Service() {

    companion object {
        private const val CHANNEL = "recite"
        private const val NOTIF_ID = 7
    }

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private var mp: MediaPlayer? = null
    private var gen = 0
    private var s = 1
    private var a = 1
    private var userPaused = false
    private var resumeOnFocus = false
    private var focusReq: AudioFocusRequest? = null
    private var foregroundOn = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Recitation.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "التلاوة", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()
        when (intent?.action) {
            Recitation.ACTION_PLAY -> {
                if (!Quran.load(this)) {
                    stopAll()
                    return START_NOT_STICKY
                }
                s = (intent?.getIntExtra("s", 1) ?: 1).coerceIn(1, 114)
                a = (intent?.getIntExtra("a", 1) ?: 1).coerceIn(1, Quran.count(s))
                userPaused = false
                play()
            }
            Recitation.ACTION_TOGGLE -> toggle()
            Recitation.ACTION_NEXT -> step(1)
            Recitation.ACTION_PREV -> step(-1)
            Recitation.ACTION_STOP -> stopAll()
            else -> if (!Recitation.active) stopAll()
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        gen++
        releasePlayer()
        abandonFocus()
        io.shutdownNow()
        Recitation.active = false
        Recitation.playing = false
        Recitation.loading = false
        Recitation.notifyChanged()
        super.onDestroy()
    }

    // ---------- التشغيل ----------

    private fun publish(loading: Boolean, playing: Boolean, error: String? = null) {
        Recitation.active = true
        Recitation.surah = s
        Recitation.ayah = a
        Recitation.loading = loading
        Recitation.playing = playing
        Recitation.error = error
        updateNotification()
        Recitation.notifyChanged()
    }

    private fun play() {
        gen++
        val g = gen
        releasePlayer()
        publish(true, false)
        val reciter = Recitation.reciter()
        val cs = s
        val ca = a
        val ctx = applicationContext
        io.execute {
            val f = AudioCache.get(ctx, reciter, cs, ca)
            main.post {
                if (g != gen) return@post
                if (f == null) {
                    publish(false, false, "تعذّر تحميل التلاوة، تأكد من الإنترنت")
                    return@post
                }
                startPlayer(f, g)
            }
        }
    }

    private fun startPlayer(f: java.io.File, g: Int) {
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            p.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            p.setDataSource(f.absolutePath)
            p.setOnCompletionListener { if (g == gen) onDone() }
            p.setOnErrorListener { _, _, _ ->
                if (g == gen) {
                    f.delete()
                    publish(false, false, "تعذّر تشغيل التلاوة")
                }
                true
            }
            p.prepare()
            mp = p
            if (!userPaused && requestFocus()) {
                p.start()
                publish(false, true)
            } else {
                publish(false, false)
            }
            prefetchNext()
        } catch (e: Exception) {
            try {
                p.release()
            } catch (e2: Exception) {
                // نكمل
            }
            if (mp === p) mp = null
            f.delete()
            publish(false, false, "تعذّر تشغيل التلاوة")
        }
    }

    private fun prefetchNext() {
        if (!Recitation.autoNext) return
        val ns: Int
        val na: Int
        if (a < Quran.count(s)) {
            ns = s
            na = a + 1
        } else {
            return
        }
        val reciter = Recitation.reciter()
        val ctx = applicationContext
        io.execute { AudioCache.get(ctx, reciter, ns, na) }
    }

    private fun onDone() {
        if (Recitation.autoNext && a < Quran.count(s)) {
            a++
            play()
        } else {
            stopAll()
        }
    }

    private fun toggle() {
        val p = mp
        if (p == null) {
            // ربما فشل التحميل: نعيد المحاولة
            userPaused = false
            play()
            return
        }
        try {
            if (p.isPlaying) {
                p.pause()
                userPaused = true
                resumeOnFocus = false
                publish(false, false)
            } else {
                userPaused = false
                if (requestFocus()) {
                    p.start()
                    publish(false, true)
                }
            }
        } catch (e: Exception) {
            play()
        }
    }

    private fun step(dir: Int) {
        var ns = s
        var na = a + dir
        if (na > Quran.count(ns)) {
            if (ns < 114) {
                ns++
                na = 1
            } else {
                return
            }
        } else if (na < 1) {
            if (ns > 1) {
                ns--
                na = Quran.count(ns)
            } else {
                return
            }
        }
        s = ns
        a = na
        play()
    }

    private fun stopAll() {
        gen++
        releasePlayer()
        abandonFocus()
        Recitation.active = false
        Recitation.playing = false
        Recitation.loading = false
        Recitation.error = null
        Recitation.notifyChanged()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foregroundOn = false
        stopSelf()
    }

    private fun releasePlayer() {
        try {
            mp?.setOnCompletionListener(null)
            mp?.setOnErrorListener(null)
            mp?.release()
        } catch (e: Exception) {
            // نكمل
        }
        mp = null
    }

    // ---------- تركيز الصوت ----------

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val p = mp ?: return@OnAudioFocusChangeListener
        try {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    if (p.isPlaying) p.pause()
                    userPaused = true
                    resumeOnFocus = false
                    publish(false, false)
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    if (p.isPlaying) {
                        p.pause()
                        resumeOnFocus = true
                        publish(false, false)
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (resumeOnFocus && !userPaused) {
                        resumeOnFocus = false
                        p.start()
                        publish(false, true)
                    }
                }
                else -> {}
            }
        } catch (e: Exception) {
            // نتجاهل
        }
    }

    private fun requestFocus(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val req = focusReq ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        focusReq = req
        return am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val req = focusReq ?: return
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.abandonAudioFocusRequest(req)
        focusReq = null
    }

    // ---------- الإشعار ----------

    private fun ensureForeground() {
        if (foregroundOn) return
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        foregroundOn = true
    }

    private fun action(code: Int, action: String): PendingIntent =
        PendingIntent.getForegroundService(
            this, code,
            Intent(this, RecitationService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 20,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val status = when {
            Recitation.error != null -> Recitation.error!!
            Recitation.loading -> "جارٍ التحميل…"
            else -> "سورة " + Quran.surahName(s) + " · الآية " + arabicNum(a)
        }
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFD9B24C.toInt())
            .setContentTitle("التلاوة · " + Recitation.reciter().name)
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "السابق", action(21, Recitation.ACTION_PREV))
            .addAction(0, if (Recitation.playing) "إيقاف مؤقت" else "تشغيل", action(22, Recitation.ACTION_TOGGLE))
            .addAction(0, "التالي", action(23, Recitation.ACTION_NEXT))
            .addAction(0, "إنهاء", action(24, Recitation.ACTION_STOP))
        return b.build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification())
    }
}
