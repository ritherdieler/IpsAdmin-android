package com.dscorp.ispadmin.presentation.ui.features.inventory

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.dscorp.ispadmin.presentation.designsystem.components.EmptyState

const val MODULE_OFF_TITLE = "El almacén está apagado"
const val MODULE_OFF_MESSAGE = "Un administrador lo desactivó por ahora. Cuando vuelva a estar disponible, podrás seguir con tus pedidos y recojos."

/** Shared by every warehouse screen when the Core answers 503 MODULE_DISABLED; the app stays open. */
@Composable
fun ModuleOffNotice(modifier: Modifier = Modifier) {
    EmptyState(icon = Icons.Rounded.Inventory2, title = MODULE_OFF_TITLE, message = MODULE_OFF_MESSAGE, modifier = modifier)
}
