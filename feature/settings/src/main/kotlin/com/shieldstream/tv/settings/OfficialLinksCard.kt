package com.shieldstream.tv.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shieldstream.tv.domain.OfficialLinksRepository
import com.shieldstream.tv.domain.ProfileRepository
import com.shieldstream.tv.ui.component.TvButton
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class OfficialLinksViewModel @Inject constructor(private val repository: OfficialLinksRepository, profiles: ProfileRepository) : ViewModel() {
    val profile = profiles.active
    fun configured() = repository.configured()
    fun save(key: String?) = repository.setKey(key)
}

@Composable
internal fun OfficialLinksCard(viewModel: OfficialLinksViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    if (profile.kids) return
    var open by remember { mutableStateOf(false) }
    var configured by remember { mutableStateOf(viewModel.configured()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvButton(text = if (configured) "Enlaces de streaming · Configurados" else "Enlaces de streaming · Configurar", onClick = { open = true })
        Text("Enlaces específicos de Netflix, Prime Video y HBO Max en España. Clave opcional de Streaming Availability.", color = Color.LightGray)
    }
    if (open) {
        var key by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.width(650.dp).background(Color(0xFF202024), RoundedCornerShape(16.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Enlaces de streaming", color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text("Consigue una clave gratuita en developers.movieofthenight.com. No necesitas instalar nada ni proporcionar contraseñas de Netflix, Prime Video o HBO Max.", color = Color.LightGray)
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("API key") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvButton("Guardar", { viewModel.save(key); configured = viewModel.configured(); open = false }, enabled = key.isNotBlank())
                    TvButton("Desactivar", { viewModel.save(null); configured = false; open = false }, enabled = configured)
                    TvButton("Cancelar", { open = false })
                }
            }
        }
    }
}
