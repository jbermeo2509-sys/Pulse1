package com.example.pulse.presentation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.pulse.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MetronomeService : Service() {

    private val binder = LocalBinder()
    private var wakeLock: PowerManager.WakeLock? = null
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var metronomeJob: Job? = null

    // State
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _bpm = MutableStateFlow(60)
    val bpm: StateFlow<Int> = _bpm.asStateFlow()

    private val _currentFigure = MutableStateFlow(MusicalFigure.QUARTER)
    val currentFigure: StateFlow<MusicalFigure> = _currentFigure.asStateFlow()
    
    // For visualizer
    private val _currentBeatState = MutableStateFlow(BeatState.NONE)
    val currentBeatState: StateFlow<BeatState> = _currentBeatState.asStateFlow()

    private lateinit var vibrator: Vibrator

    enum class BeatState {
        NONE, STRONG, WEAK
    }

    override fun onCreate() {
        super.onCreate()
        
        // Initialize Vibrator
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        // Initialize WakeLock
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Pulse:MetronomeWakeLock")
        wakeLock?.setReferenceCounted(false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMetronome()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    inner class LocalBinder : Binder() {
        fun getService(): MetronomeService = this@MetronomeService
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            stopMetronome()
        } else {
            startMetronome()
        }
    }
    
    fun setBpm(newBpm: Int) {
        val clamped = newBpm.coerceIn(10, 300)
        _bpm.value = clamped
        updateNotification()
    }
    
    fun increaseBpm() {
        setBpm(_bpm.value + 1)
    }
    
    fun decreaseBpm() {
        setBpm(_bpm.value - 1)
    }

    fun cycleFigure() {
        _currentFigure.value = _currentFigure.value.next()
    }
    
    fun setFigure(figure: MusicalFigure) {
        _currentFigure.value = figure
    }

    private fun startMetronome() {
        if (_isPlaying.value) return

        startForegroundService()
        wakeLock?.acquire(4 * 60 * 60 * 1000L) // 4 hours
        _isPlaying.value = true

        metronomeJob = serviceScope.launch {
            var tickCounter = 0L
            
            // Haptic Effects
            val strongEffect = VibrationEffect.createOneShot(
                MetronomeConfig.VIB_STRONG_DURATION, 
                MetronomeConfig.VIB_STRONG_AMPLITUDE
            )
            val weakEffect = VibrationEffect.createOneShot(
                MetronomeConfig.VIB_WEAK_DURATION, 
                MetronomeConfig.VIB_WEAK_AMPLITUDE
            )

            while (isActive && _isPlaying.value) {
                val currentBpm = _bpm.value
                val figure = _currentFigure.value
                
                // Calculate Interval
                val mathInterval: Double = MetronomeConfig.BASE_MINUTE_MS / (currentBpm * figure.multiplier)
                val finalDelay: Long = mathInterval.toLong()

                // Logic for Strong/Weak beat
                val isStrongBeat = (tickCounter % figure.multiplier == 0L)
                
                // Vibrate
                if (isStrongBeat) {
                    vibrator.vibrate(strongEffect)
                    _currentBeatState.value = BeatState.STRONG
                } else {
                    vibrator.vibrate(weakEffect)
                    _currentBeatState.value = BeatState.WEAK
                }
                
                // Reset visual state after a short delay so UI can animate
                launch {
                    delay(50) // Short time to show the "hit"
                    _currentBeatState.value = BeatState.NONE
                }

                tickCounter++
                delay(finalDelay)
            }
        }
    }

    private fun stopMetronome() {
        _isPlaying.value = false
        metronomeJob?.cancel()
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        _currentBeatState.value = BeatState.NONE
    }

    private fun startForegroundService() {
        val notification = createNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(1, notification)
        }
    }
    
    private fun updateNotification() {
        if (_isPlaying.value) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.notify(1, createNotification())
        }
    }

    private fun createNotification(): android.app.Notification {
        val channelId = "MetronomeChannel"
        val channel = NotificationChannel(
            channelId,
            "Metronome Active",
            NotificationManager.IMPORTANCE_LOW
        )
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(channel)

        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_IMMUTABLE
        )
        
        val stopIntent = Intent(this, MetronomeService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Pulse Metronome")
            .setContentText("BPM: ${_bpm.value}")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_launcher_foreground, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true) // Prevent sound/vibration on update
            .build()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        stopMetronome()
    }

    companion object {
        const val ACTION_STOP = "com.example.pulse.ACTION_STOP"
    }
}
