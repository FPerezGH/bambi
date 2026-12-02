package com.shieldstream.tv.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shieldstream.tv.domain.KeyCheck
import com.shieldstream.tv.domain.OfficialLinksRepository
import com.shieldstream.tv.domain.ProfileRepository
import com.shieldstream.tv.ui.component.TvButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OfficialLinksViewModel @Inject constructor(private val repository: OfficialLinksRepository, profiles: ProfileRepository) : ViewModel() {
    val profile = profiles.active
    val configured = MutableStateFlow(repository.configured())
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    fun refresh() { configured.value = repository.configured(); error.value = null }
    fun save(key: String?, onSaved: () -> Unit) {
        if (busy.value) return
        busy.value = true
        error.value = null
        viewModelScope.launch {
            try {
                if (key != null) {
                    when (val result = repository.checkKey(key)) {
                        is KeyCheck.Invalid -> { error.value = result.message; return@launch }
                        is KeyCheck.Valid -> Unit
                    }
                }
                repository.setKey(key)
                refresh()
                onSaved()
            } finally { busy.value = false }
        }
    }
}

@Composable
internal fun OfficialLinksCard(onOpenPhoneConfig: () -> Unit, viewModel: OfficialLinksViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    if (profile.kids) {
        FocusCard { _ ->
            Text("Streaming Availability · Disponible desde un perfil de adulto", color = SettingsMuted)
        }
        return
    }
    val configured by viewModel.configured.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.refresh() }
    FocusCard(onClick = { viewModel.refresh(); open = true }) { focused ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Streaming Availability · API Key", color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(if (configured) "Clave guardada · OK para editar" else "Sin configurar · OK para introducir la clave de Movie of the Night",
                    color = SettingsMuted, style = MaterialTheme.typography.bodyMedium)
            }
            Text("OK", color = if (focused) Color.White else Color.Transparent)
        }
    }
    if (open) {
        var key by remember { mutableStateOf("") }
        val keyFocus = remember { FocusRequester() }
        Dialog(onDismissRequest = { if (!busy) open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.width(650.dp).background(Color(0xFF202024), RoundedCornerShape(16.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Streaming Availability · API Key", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text("Clave de developers.movieofthenight.com. No es la contraseña de ninguna plataforma.", color = Color.LightGray)
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    runCatching { keyFocus.requestFocus() }
                }
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("API Key") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(keyFocus), enabled = !busy, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (busy) Text("Comprobando conexión…", color = Color.LightGray)
                error?.let { Text(it, color = Color(0xFFFF7777)) }
                TvButton("Configurar desde el móvil (QR)", { open = false; onOpenPhoneConfig() }, enabled = !busy)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton("Comprobar y guardar", { viewModel.save(key) { open = false } }, enabled = !busy && key.isNotBlank())
                    TvButton("Desactivar", { viewModel.save(null) { open = false } }, enabled = !busy && configured)
                    TvButton("Cancelar", { open = false }, enabled = !busy)
                }
            }
        }
    }
}
