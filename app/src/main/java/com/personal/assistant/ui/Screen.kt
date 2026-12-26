package com.personal.assistant.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector

enum class Screen(val label: String, val short: String, val icon: ImageVector, val inBottomBar: Boolean) {
    Home("Home", "Home", Icons.Default.Home, true),
    Tasks("Tasks", "Tasks", Icons.Default.TaskAlt, true),
    Habits("Habits", "Habits", Icons.Default.Repeat, false),
    Notes("Notes", "Notes", Icons.AutoMirrored.Filled.Note, true),
    Reminders("Reminders", "Alerts", Icons.Default.Alarm, true),
    Prayer("Prayer & Jamat", "Prayer", Icons.Default.Mosque, true),
    Tasbih("Tasbih counter", "Tasbih", Icons.Default.TouchApp, false),
    Settings("Settings", "Settings", Icons.Default.Settings, false)
}
