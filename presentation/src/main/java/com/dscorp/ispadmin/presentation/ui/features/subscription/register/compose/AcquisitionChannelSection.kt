package com.dscorp.ispadmin.presentation.ui.features.subscription.register.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dscorp.ispadmin.presentation.theme.IspTheme
import com.dscorp.ispadmin.presentation.theme.IspType
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.CHANNEL_OTHER
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.CHANNEL_REFERRAL
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ChannelCatalogStatus
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.ReferrerOption
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionFormState
import com.dscorp.ispadmin.presentation.ui.features.subscription.register.models.RegisterSubscriptionIntent

/** app-reg-canal: «¿Cómo llegó el cliente?» in the client step. Hidden when the Core has no channel catalog. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AcquisitionChannelSection(
    form: RegisterSubscriptionFormState,
    enabled: Boolean,
    onIntent: (RegisterSubscriptionIntent) -> Unit,
    onOpenReferrerSearch: () -> Unit,
) {
    if (!form.asksAcquisitionChannel()) return
    val colors = IspTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RegisterFieldLabel("¿Cómo llegó el cliente? *")
            if (form.channelCatalog == ChannelCatalogStatus.LOADING) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Cargando los canales…", style = IspType.rowLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    form.channelOptions.forEach { option ->
                        val selected = option.code == form.acquisitionChannel
                        FilterChip(
                            selected = selected,
                            enabled = enabled,
                            onClick = { onIntent(RegisterSubscriptionIntent.AcquisitionChannelSelected(option.code)) },
                            label = { Text(option.label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.selectedContainer,
                                selectedLabelColor = colors.onSelectedContainer,
                                selectedLeadingIconColor = colors.onSelectedContainer,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = enabled,
                                selected = selected,
                                borderColor = MaterialTheme.colorScheme.outline,
                                selectedBorderWidth = 0.dp,
                            ),
                        )
                    }
                }
            }
            form.acquisitionChannelError?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        }
        when (form.acquisitionChannel) {
            CHANNEL_OTHER -> RegisterTextField(
                "¿Cuál? *", form.acquisitionChannelDetail,
                { onIntent(RegisterSubscriptionIntent.AcquisitionChannelDetailChanged(it)) },
                error = form.acquisitionChannelDetailError,
                helper = "Por ejemplo: feria del distrito, volante en la puerta.",
                enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            CHANNEL_REFERRAL -> ReferrerField(form.referrer, form.referrerError, enabled, onOpenReferrerSearch)
        }
    }
}

@Composable
private fun ReferrerField(referrer: ReferrerOption?, error: String?, enabled: Boolean, onOpenSearch: () -> Unit) {
    val colors = IspTheme.colors
    val borderColor = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        RegisterFieldLabel("¿Quién lo refirió? *")
        if (referrer == null) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .background(colors.card, RoundedCornerShape(12.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled, role = Role.Button, onClick = onOpenSearch)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text("Buscar cliente que lo refirió", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                    .background(colors.card, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReferrerAvatar(referrer.name)
                Spacer(Modifier.width(12.dp))
                ReferrerText(referrer, Modifier.weight(1f))
                TextButton(onClick = onOpenSearch, enabled = enabled) { Text("Cambiar") }
            }
        }
        error?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun ReferrerAvatar(name: String) {
    val colors = IspTheme.colors
    Box(Modifier.size(40.dp).background(colors.selectedContainer, CircleShape), contentAlignment = Alignment.Center) {
        Text(initials(name), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSelectedContainer)
    }
}

@Composable
private fun ReferrerText(referrer: ReferrerOption, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(referrer.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (referrer.meta.isNotBlank()) {
            Text(referrer.meta, style = IspType.rowLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

/** app-reg-referido: bottom sheet search of the customer who referred the new one. */
@Composable
internal fun ReferrerSearchSheet(
    state: ReferrerSearchUiState,
    onQueryChanged: (String) -> Unit,
    onRetry: () -> Unit,
    onSelect: (ReferrerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = IspTheme.colors
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        )
        Column(
            Modifier.fillMaxSize().padding(top = 64.dp)
                .background(colors.card, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(horizontal = 16.dp)
                .imePadding(),
        ) {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 32.dp, height = 4.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
            }
            Text("¿Quién lo refirió?", style = IspType.screenTitle)
            Text("Busca por nombre, DNI o teléfono", style = IspType.rowLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChanged,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Buscar cliente" },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("Nombre, DNI o teléfono") },
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = colors.card, unfocusedContainerColor = colors.card),
            )
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                when (val search = state.search) {
                    ReferrerSearchState.Idle -> SheetMessage("Escribe al menos 3 letras del nombre, el DNI o el teléfono.")
                    ReferrerSearchState.Loading -> Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Buscando…", style = IspType.rowLabel)
                    }
                    ReferrerSearchState.Empty -> SheetMessage("No hay clientes con «${state.query.trim()}».")
                    ReferrerSearchState.Error -> Column(Modifier.padding(vertical = 16.dp)) {
                        Text("No se pudo buscar. Revisa tu conexión.", style = IspType.rowLabel, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) { Text("Reintentar") }
                    }
                    is ReferrerSearchState.Results -> search.referrers.forEachIndexed { index, referrer ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                .clickable(role = Role.Button) { onSelect(referrer) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ReferrerAvatar(referrer.name)
                            Spacer(Modifier.width(12.dp))
                            ReferrerText(referrer, Modifier.weight(1f))
                        }
                        if (index < search.referrers.lastIndex) HorizontalDivider(color = colors.track)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "¿No es cliente? Vuelve y elige Otro, y escribe quién lo recomendó.",
                    style = IspType.rowLabel,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetMessage(text: String) {
    Text(text, style = IspType.rowLabel, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
}

private const val SCRIM_ALPHA = 0.52f
