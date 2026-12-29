package uz.qadam.app.ui.parts

import androidx.compose.runtime.Composable

/** The back button or gesture of the phone. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)
