package com.example

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.example.data.AppDatabase
import com.example.data.HydrationAnalytics
import com.example.data.WaterLog
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.SettiFlowTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class AlarmActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var audioManager: AudioManager? = null
    private var originalVolume: Int = 0
    private var isVolumeRestored: Boolean = false
    private var isActionHandled: Boolean = false

    private var ttsRepeatJob: Job? = null
    private var alarmAutoDismissJob: Job? = null

    private val userNameState = mutableStateOf("Setti")
    private val glassSizeMlState = mutableIntStateOf(DEFAULT_GLASS_SIZE_ML)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyIntentExtras(intent)
        loadMissingSettingsIfNeeded(intent)

        // Initialize audio components
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        originalVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0

        // Set volume to maximum
        val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, maxVolume, 0)

        // Initialize vibrator
        vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator

        // Initialize TTS
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS && !isActionHandled && !isFinishing) {
                tts?.language = Locale.FRENCH
                lifecycleScope.launch {
                    delay(500)
                    if (!isActionHandled && !isFinishing) {
                        speakReminder()
                    }
                }
            }
        }

        // Start alarm sound
        startAlarmSound()

        // Start vibration pattern
        startVibration()

        setContent {
            SettiFlowTheme {
                AlarmScreen(
                    userName = userNameState.value,
                    glassSizeMl = glassSizeMlState.intValue,
                    onConfirmDrink = { confirmDrink() },
                    onSnooze = { snoozeAlarm() },
                    onDismiss = { dismissAlarm() }
                )
            }
        }

        // Auto-dismiss after 3 repetitions (9 minutes total) if not handled
        alarmAutoDismissJob = lifecycleScope.launch {
            repeat(3) {
                delay(180_000) // 3 minutes
                if (!isFinishing && !isActionHandled) {
                    ringtone?.play()
                    startVibration()
                    speakReminder()
                }
            }
            if (!isFinishing && !isActionHandled) {
                dismissAlarm()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentExtras(intent)
        loadMissingSettingsIfNeeded(intent)
    }

    private fun applyIntentExtras(intent: Intent?) {
        intent?.getStringExtra(EXTRA_USER_NAME)?.let { extraName ->
            userNameState.value = HydrationAnalytics.normalizeUserName(extraName)
        }
        val extraGlass = intent?.getIntExtra(EXTRA_GLASS_SIZE_ML, -1) ?: -1
        if (extraGlass > 0) {
            glassSizeMlState.intValue = extraGlass.coerceIn(50, 1000)
        }
    }

    private fun loadMissingSettingsIfNeeded(intent: Intent?) {
        val hasName = intent?.hasExtra(EXTRA_USER_NAME) == true
        val hasGlassSize = (intent?.getIntExtra(EXTRA_GLASS_SIZE_ML, -1) ?: -1) > 0
        if (hasName && hasGlassSize) return

        lifecycleScope.launch {
            val settings = withContext(Dispatchers.IO) {
                AppDatabase.getDatabase(applicationContext).waterDao().getUserSettingsDirect()
            } ?: return@launch
            val clean = settings.sanitized()
            if (!hasName) {
                userNameState.value = clean.userName
            }
            if (!hasGlassSize) {
                glassSizeMlState.intValue = clean.glassSizeMl
            }
        }
    }

    private fun startAlarmSound() {
        try {
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

            ringtone = RingtoneManager.getRingtone(this, alarmUri)
            ringtone?.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ringtone?.play()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startVibration() {
        try {
            // Long vibration pattern: vibrate for 1 second, pause 0.5s, repeat
            val pattern = longArrayOf(0, 1000, 500, 1000, 500, 1000, 500)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun speakReminder() {
        val message = HydrationAnalytics.formatAlarmSpeech(userNameState.value)
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "WATER_REMINDER")

        ttsRepeatJob?.cancel()
        ttsRepeatJob = lifecycleScope.launch {
            repeat(2) { index ->
                delay(5000)
                if (!isFinishing && !isActionHandled) {
                    tts?.speak(message, TextToSpeech.QUEUE_ADD, null, "WATER_REMINDER_$index")
                }
            }
        }
    }

    private fun stopAlarmMedia() {
        ttsRepeatJob?.cancel()
        alarmAutoDismissJob?.cancel()
        ringtone?.stop()
        vibrator?.cancel()
        tts?.stop()

        if (!isVolumeRestored) {
            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, originalVolume, 0)
            isVolumeRestored = true
        }
    }

    private fun confirmDrink() {
        if (isActionHandled) return
        isActionHandled = true
        stopAlarmMedia()

        val amountMl = glassSizeMlState.intValue
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                AppDatabase.getDatabase(applicationContext)
                    .waterDao()
                    .insertLog(WaterLog(amountMl = amountMl))
            }
            ReminderScheduler.cancelNotification(this@AlarmActivity)
            finish()
        }
    }

    private fun snoozeAlarm() {
        if (isActionHandled) return
        isActionHandled = true
        stopAlarmMedia()
        ReminderScheduler.cancelNotification(this)
        ReminderScheduler.snooze(this)
        finish()
    }

    private fun dismissAlarm() {
        if (isActionHandled) return
        isActionHandled = true
        stopAlarmMedia()
        ReminderScheduler.cancelNotification(this)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAlarmMedia()
        tts?.shutdown()
    }

    companion object {
        const val EXTRA_USER_NAME = "extra_user_name"
        const val EXTRA_GLASS_SIZE_ML = "extra_glass_size_ml"
        private const val DEFAULT_GLASS_SIZE_ML = 250
    }
}

@Composable
fun AlarmScreen(
    userName: String = "Setti",
    glassSizeMl: Int = 250,
    onConfirmDrink: () -> Unit = {},
    onSnooze: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1E3A8A),
                        Color(0xFF3B82F6),
                        Color(0xFF60A5FA),
                        Color(0xFF93C5FD)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Bulles animées en arrière-plan
        repeat(6) { index ->
            val bubbleOffset by infiniteTransition.animateFloat(
                initialValue = 1000f,
                targetValue = -200f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 4000 + index * 600,
                        easing = LinearEasing
                    ),
                    repeatMode = RepeatMode.Restart
                ),
                label = "bubble$index"
            )

            Box(
                modifier = Modifier
                    .offset(
                        x = (60 + index * 60).dp,
                        y = bubbleOffset.dp
                    )
                    .size((30 + index * 10).dp)
                    .background(Color.White.copy(alpha = 0.2f), CircleShape)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 40.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Message vocal visible en gros
            Text(
                text = HydrationAnalytics.formatAlarmGreeting(userName),
                modifier = Modifier.testTag("alarm_greeting"),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontWeight = FontWeight.Black,
                    fontSize = 44.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    lineHeight = 52.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.5f),
                        offset = Offset(4f, 8f),
                        blurRadius = 16f
                    )
                )
            )

            // Animated water drop icon
            Box(
                modifier = Modifier
                    .size(190.dp * scale)
                    .shadow(
                        elevation = 32.dp,
                        shape = CircleShape,
                        spotColor = Color.Cyan.copy(alpha = 0.6f)
                    )
                    .testTag("alarm_water_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WaterDrop,
                    contentDescription = "Boire de l'eau",
                    modifier = Modifier.fillMaxSize(),
                    tint = Color.White
                )
            }

            // Senior-friendly action buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Button(
                    onClick = onConfirmDrink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .testTag("btn_alarm_drink"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF1E3A8A)
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WaterDrop,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "J'ai bu (+${glassSizeMl} ml)",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp
                            )
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("btn_alarm_snooze"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(2.dp, Color.White),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Plus tard (30 min)",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp
                            )
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("btn_alarm_dismiss"),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.9f))
                ) {
                    Text(
                        text = "Fermer",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}
