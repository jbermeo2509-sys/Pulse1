package com.example.pulse.presentation

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.material.Text
import com.example.pulse.presentation.theme.PulseTheme

class MainActivity : ComponentActivity() {
    
    private var metronomeService: MetronomeService? = null
    private var isBound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(className: ComponentName, service: IBinder) {
            val binder = service as MetronomeService.LocalBinder
            metronomeService = binder.getService()
            isBound = true
            setContent {
                WearApp(metronomeService)
            }
        }

        override fun onServiceDisconnected(arg0: ComponentName) {
            isBound = false
            metronomeService = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setTheme(android.R.style.Theme_DeviceDefault)
        setContent {
            WearApp(null)
        }
    }

    override fun onStart() {
        super.onStart()
        Intent(this, MetronomeService::class.java).also { intent ->
            bindService(intent, connection, Context.BIND_AUTO_CREATE)
        }
    }

    override fun onStop() {
        super.onStop()
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
    }
}

@Composable
fun WearApp(service: MetronomeService?) {
    PulseTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MetronomeConfig.ColorBackground),
            contentAlignment = Alignment.Center
        ) {
            if (service != null) {
                MetronomeScreen(service)
            } else {
                Text("Loading...", color = Color.White)
            }
        }
    }
}

@Composable
fun MetronomeScreen(service: MetronomeService) {
    val bpm by service.bpm.collectAsState()
    val isPlaying by service.isPlaying.collectAsState()
    val currentFigure by service.currentFigure.collectAsState()
    val beatState by service.currentBeatState.collectAsState()
    
    var showFigureDialog by remember { mutableStateOf(false) }

    // Animations
    val scaleAnim by animateFloatAsState(
        targetValue = when (beatState) {
            MetronomeService.BeatState.STRONG -> MetronomeConfig.SCALE_STRONG
            MetronomeService.BeatState.WEAK -> MetronomeConfig.SCALE_WEAK
            MetronomeService.BeatState.NONE -> 1.0f
        },
        animationSpec = tween(MetronomeConfig.ANIMATION_DURATION),
        label = "scale"
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Gradient Ring
        Box(
            modifier = Modifier
                .size(190.dp)
                .graphicsLayer {
                    scaleX = if (beatState == MetronomeService.BeatState.STRONG) 1.02f * scaleAnim else scaleAnim
                    scaleY = if (beatState == MetronomeService.BeatState.STRONG) 1.02f * scaleAnim else scaleAnim
                    alpha = if (isPlaying) 1.0f else 0.5f
                }
                .border(
                    width = 2.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MetronomeConfig.ColorAccent, 
                            Color(0xFF8A2BE2)
                        )
                    ),
                    shape = CircleShape
                )
        )
        
        // Inner Glow
        if (isPlaying) {
             Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(CircleShape)
                    .background(
                        brush = Brush.radialGradient(
                             colors = listOf(
                                Color(0xFF2d0055).copy(alpha = 0.6f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)
        ) {
            Spacer(modifier = Modifier.height(2.dp))
            
            // Header
            Text(
                text = "Metrónomo",
                color = MetronomeConfig.ColorTextSecondary,
                fontSize = 10.sp
            )

            // BPM
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = bpm.toString(),
                    color = MetronomeConfig.ColorTextPrimary,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.scale(if (beatState == MetronomeService.BeatState.STRONG) 1.1f else 1.0f)
                )
                Text(
                    text = "BPM",
                    color = MetronomeConfig.ColorTextSecondary,
                    fontSize = 9.sp
                )
            }
            
            // Controls: - Play +
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Minus
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MetronomeConfig.ColorSurface)
                        .clickable { service.decreaseBpm() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("-", fontSize = 18.sp, color = MetronomeConfig.ColorTextPrimary)
                }

                // Play (Center Blue)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MetronomeConfig.ColorPrimary)
                        .clickable { service.togglePlayPause() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                           Box(modifier = Modifier.size(width = 4.dp, height = 12.dp).background(Color.Black)) 
                           Box(modifier = Modifier.size(width = 4.dp, height = 12.dp).background(Color.Black)) 
                        }
                    } else {
                        Text("▶", fontSize = 18.sp, color = Color.Black)
                    }
                }

                // Plus
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MetronomeConfig.ColorSurface)
                        .clickable { service.increaseBpm() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", fontSize = 18.sp, color = MetronomeConfig.ColorTextPrimary)
                }
            }

            // Figure Pill (Opens Dialog)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2D2D2D))
                    .clickable { showFigureDialog = true }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                     Text(
                        text = "Figura:",
                        color = MetronomeConfig.ColorTextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = currentFigure.symbol,
                        color = MetronomeConfig.ColorTextPrimary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
    
    if (showFigureDialog) {
        Dialog(onDismissRequest = { showFigureDialog = false }) {
             Box(
                modifier = Modifier
                    .size(170.dp) // Match watch screen size somewhat
                    .clip(CircleShape)
                    .background(Color(0xFF1F1F1F))
                    .border(1.dp, Color.Gray, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    item {
                         Text(
                            text = "Selecciona Figura",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    items(MusicalFigure.values()) { figure ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    service.setFigure(figure)
                                    showFigureDialog = false
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                             Text(
                                text = figure.symbol,
                                fontSize = 16.sp,
                                color = if (figure == currentFigure) MetronomeConfig.ColorPrimary else Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = figure.displayName,
                                fontSize = 12.sp,
                                color = if (figure == currentFigure) MetronomeConfig.ColorPrimary else Color.LightGray
                            )
                        }
                    }
                }
            }
        }
    }
}
