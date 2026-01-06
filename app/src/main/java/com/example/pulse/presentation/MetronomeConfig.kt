package com.example.pulse.presentation

import androidx.compose.ui.graphics.Color

object MetronomeConfig {
    const val BASE_MINUTE_MS = 60000.0

    // Vibration Configuration
    const val VIB_STRONG_DURATION = 70L
    const val VIB_STRONG_AMPLITUDE = 255

    const val VIB_WEAK_DURATION = 15L
    const val VIB_WEAK_AMPLITUDE = 150

    // Visual Configuration
    const val ANIMATION_DURATION = 100
    const val SCALE_STRONG = 1.3f
    const val SCALE_WEAK = 1.0f
    const val ALPHA_STRONG = 1.0f
    const val ALPHA_WEAK = 0.4f
    
    // Colors
    val ColorPrimary = Color(0xFF3F51B5) // Deep Blue for Play Button
    val ColorBackground = Color.Black
    val ColorSurface = Color(0xFF2D2D2D) // Dark Gray for secondary buttons
    val ColorTextPrimary = Color.White
    val ColorTextSecondary = Color.Gray
    val ColorAccent = Color(0xFF4CAF50) // Greenish for Ring
    val ColorPurple = Color(0xFF9C27B0) // Purple for Ring
}

enum class MusicalFigure(val symbol: String, val multiplier: Int, val displayName: String) {
    QUARTER("♩", 1, "Negra"),
    EIGHTH("♫", 2, "Corchea"),
    TRIPLET("3", 3, "Tresillo"),
    SIXTEENTH("𝅘𝅥𝅯", 4, "Semicorchea");
    
    fun next(): MusicalFigure {
        val values = values()
        return values[(this.ordinal + 1) % values.size]
    }
}
