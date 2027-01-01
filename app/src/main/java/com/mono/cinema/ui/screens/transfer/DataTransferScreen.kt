package com.mono.cinema.ui.screens.transfer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.mono.cinema.core.model.ImportReport
import com.mono.cinema.core.util.LocalMonoStrings
import com.mono.cinema.data.repository.DataTransferRepository
import com.mono.cinema.ui.theme.MonoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DataTransferViewModel @Inject constructor(
    private val transferRepository: DataTransferRepository
) : ViewModel() {

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _report = MutableStateFlow<ImportReport?>(null)
    val report: StateFlow<ImportReport?> = _report.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun importStremio(rawInput: String) {
        viewModelScope.launch {
            _isBusy.value = true; _error.value = null; _report.value = null
            transferRepository.importFromStremio(rawInput)
                .onSuccess { _report.value = it }
                .onFailure { _error.value = it.message }
            _isBusy.value = false
        }
    }

    fun importNuvio(rawJson: String) {
        viewModelScope.launch {
            _isBusy.value = true; _error.value = null; _report.value = null
            transferRepository.importFromNuvio(rawJson)
                .onSuccess { _report.value = it }
                .onFailure { _error.value = it.message }
            _isBusy.value = false
        }
    }

    fun importMonoBackup(rawJson: String) {
        viewModelScope.launch {
            _isBusy.value = true; _error.value = null; _report.value = null
            transferRepository.importMonoBackupJson(rawJson)
                .onSuccess { _report.value = it }
                .onFailure { _error.value = it.message }
            _isBusy.value = false
        }
    }

    fun exportBackup(onReady: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val jsonStr = transferRepository.exportMonoBackupJson()
            _isBusy.value = false
            onReady(jsonStr)
        }
    }
}

@Composable
fun DataTransferScreen(
    onBack: () -> Unit,
    viewModel: DataTransferViewModel = hiltViewModel()
) {
    val strings = LocalMonoStrings.current
    val context = LocalContext.current
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    var stremioInput by remember { mutableStateOf("") }
    var nuvioInput by remember { mutableStateOf("") }
    var exportedJson by remember { mutableStateOf<String?>(null) }

    val stremioFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
        if (text.isNotBlank()) viewModel.importStremio(text)
    }
    val nuvioFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
        if (text.isNotBlank()) viewModel.importNuvio(text)
    }
    val backupFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
        if (text.isNotBlank()) viewModel.importMonoBackup(text)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MonoColors.Background)
            .padding(top = 38.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White)
            }
            Text(
                text = strings.dataTransferTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Status report banner
            report?.let { r ->
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MonoColors.Success.copy(0.15f))
                            .border(1.dp, MonoColors.Success.copy(0.5f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("✓ ${r.sourceName}", color = MonoColors.Success, fontWeight = FontWeight.Bold)
                        Text(
                            "Add-ons: ${r.addonsImported} OK / ${r.addonsFailed} Failed • Favorites: ${r.favoritesImported} • Progress: ${r.progressImported} • Profiles: ${r.profilesImported}",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        r.messages.take(6).forEach { msg ->
                            Text(msg, color = MonoColors.TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
            error?.let { err ->
                item {
                    Text(
                        text = "Error: $err",
                        color = MonoColors.Error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MonoColors.Error.copy(0.15f))
                            .padding(12.dp)
                    )
                }
            }

            // 1. Import from Stremio
            item {
                TransferCard(
                    title = strings.importFromStremio,
                    subtitle = if (strings.isArabic)
                        "الصق روابط Manifest أو JSON تصدير إضافات Stremio (لا يتم طلب كلمات مرور)."
                    else
                        "Paste manifest URLs or exported Stremio addonCollection JSON (never asks for passwords)."
                ) {
                    OutlinedTextField(
                        value = stremioInput,
                        onValueChange = { stremioInput = it },
                        placeholder = { Text("https://.../manifest.json\nstremio://.../manifest.json", fontSize = 11.sp) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.importStremio(stremioInput) },
                            enabled = !isBusy && stremioInput.isNotBlank()
                        ) {
                            Text(strings.confirm)
                        }
                        OutlinedButton(onClick = { stremioFilePicker.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON")
                        }
                    }
                }
            }

            // 2. Import from Nuvio
            item {
                TransferCard(
                    title = strings.importFromNuvio,
                    subtitle = if (strings.isArabic)
                        "استورد ملف النسخ الاحتياطي JSON من Nuvio لنقل الإضافات والمفضلة وسجل المشاهدة."
                    else
                        "Import a Nuvio JSON backup file to transfer add-ons, favorites, watchlist, and watch history."
                ) {
                    OutlinedTextField(
                        value = nuvioInput,
                        onValueChange = { nuvioInput = it },
                        placeholder = { Text("{ \"addons\": [...], \"favorites\": [...] }", fontSize = 11.sp) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.importNuvio(nuvioInput) },
                            enabled = !isBusy && nuvioInput.isNotBlank()
                        ) {
                            Text(strings.confirm)
                        }
                        OutlinedButton(onClick = { nuvioFilePicker.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("JSON")
                        }
                    }
                }
            }

            // 3. Mono Backup & Restore
            item {
                TransferCard(
                    title = strings.backupAndRestore,
                    subtitle = if (strings.isArabic)
                        "صدّر جميع إضافاتك ومفضلتك وتقدمك وملفات الترجمة وإعداداتك كملف JSON أو استعدها."
                    else
                        "Export all Mono add-ons, favorites, watch progress, subtitle profiles, and settings as JSON."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                viewModel.exportBackup { jsonStr ->
                                    exportedJson = jsonStr
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Mono Backup", jsonStr))
                                    Toast.makeText(context, "Backup JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.exportBackup, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { backupFilePicker.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.importBackup)
                        }
                    }
                    exportedJson?.let { data ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MonoColors.Surface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "JSON ready (${data.length} chars)",
                                color = MonoColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Mono Backup", data))
                                Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            if (isBusy) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MonoColors.SurfaceElevated)
            .border(1.dp, MonoColors.GlassBorder, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(subtitle, color = MonoColors.TextSecondary, fontSize = 12.sp)
        content()
    }
}
