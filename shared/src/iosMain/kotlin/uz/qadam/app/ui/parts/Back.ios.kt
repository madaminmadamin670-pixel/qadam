package uz.qadam.app.ui.parts

import androidx.compose.ui.backhandler.BackHandler as SystemBackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) = SystemBackHandler(enabled, onBack)
