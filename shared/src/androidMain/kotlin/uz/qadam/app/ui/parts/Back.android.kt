package uz.qadam.app.ui.parts

import androidx.activity.compose.BackHandler as SystemBackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = SystemBackHandler(enabled, onBack)
