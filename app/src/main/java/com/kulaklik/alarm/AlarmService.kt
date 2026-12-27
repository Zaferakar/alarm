package com.kulaklik.alarm

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.net.Uri
import android.os.*

class AlarmService : Service() {
    companion object {
        @Volatile var ringing = false
        var canSnooze = true
        private val HEADPHONES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var player: MediaPlayer? = null
    private var alarm: Alarm? = null
    private var count = 0
    private var started = 0L
    private var blockedUntil = 0L
    private var oldVolume = -1
    private var wake: PowerManager.WakeLock? = null
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attrs).build()

    private fun headphone() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in HEADPHONES }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            blockedUntil = SystemClock.elapsedRealtime() + 2000
            pause()
        }
    }

    private fun pause() { runCatching { player?.pause() } }

    // Kulaklık yoksa asla çalma; varsa sesi sürekli ayarla
    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (now - started > 10 * 60_000) { stopSelf(); return }
            val device = headphone()
            val p = player
            if (device == null) pause()
            else if (p != null && now >= blockedUntil) runCatching {
                p.setPreferredDevice(device)
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (oldVolume < 0) oldVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                val level = if (alarm?.ramp == true) (max * (now - started) / 30_000).toInt().coerceIn(1, max) else max
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
                if (!p.isPlaying) p.start()
            }
            handler.postDelayed(this, 200)
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "stop" -> stopSelf()
            "snooze" -> {
                alarm?.let {
                    Store.schedule(this, it.id, System.currentTimeMillis() + i.getIntExtra("min", 5) * 60_000L, true, count + 1)
                }
                stopSelf()
            }
            else -> ring(i?.getIntExtra("id", 0) ?: 0, i?.getIntExtra("count", 0) ?: 0)
        }
        return START_NOT_STICKY
    }

    private fun ring(id: Int, n: Int) {
        val a = Store.get(this, id) ?: Alarm(id)
        alarm = a; count = n; canSnooze = a.snooze && n < 3; ringing = true
        started = SystemClock.elapsedRealtime()

        // Bildirim kanalı sessiz: hoparlörden hiçbir ses çıkmasın
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("alarm", "Alarm", NotificationManager.IMPORTANCE_HIGH)
            .apply { setSound(null, null); enableVibration(false) })
        val open = PendingIntent.getActivity(this, 1,
            Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "alarm").setSmallIcon(R.drawable.icon)
            .setContentTitle("Alarm " + a.time())
            .setContentText(if (headphone() == null) "Kulaklık takılı değil" else "Kapatmak için dokun")
            .setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open).setFullScreenIntent(open, true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, note)

        wake?.takeIf { it.isHeld }?.release()
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kulaklik:alarm").apply { acquire(11 * 60_000L) }
        audio.requestAudioFocus(focus)

        player?.release()
        player = listOfNotNull(
            a.sound.takeIf { it.isNotEmpty() }?.let(Uri::parse),
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        ).firstNotNullOfOrNull { create(it) }

        val vib = getSystemService(Vibrator::class.java)
        vib.cancel()
        if (a.vibrate) vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 800), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())

        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun create(uri: Uri): MediaPlayer? {
        val p = MediaPlayer()
        return try {
            p.setAudioAttributes(attrs)
            p.setDataSource(this, uri)
            p.isLooping = true
            p.prepare()
            p.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener { r ->
                runCatching { r.routedDevice?.let { if (it.type !in HEADPHONES) pause() } }
            }, handler)
            p
        } catch (e: Exception) { p.release(); null }
    }

    override fun onDestroy() {
        ringing = false
        handler.removeCallbacks(tick)
        player?.release(); player = null
        if (oldVolume >= 0 && headphone() != null) audio.setStreamVolume(AudioManager.STREAM_MUSIC, oldVolume, 0)
        audio.abandonAudioFocusRequest(focus)
        getSystemService(Vibrator::class.java).cancel()
        wake?.takeIf { it.isHeld }?.release()
        unregisterReceiver(noisy)
        super.onDestroy()
    }
}
