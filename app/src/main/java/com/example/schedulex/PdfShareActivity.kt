package com.example.schedulex

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModel
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Accept one granted document URI. Never forward intents, nested extras or file paths. */
fun sharedPdfUri(intent: Intent): Uri {
    require(intent.type?.substringBefore(';')?.trim()?.lowercase() == "application/pdf") {
        "Поделитесь PDF-файлом расписания."
    }
    val uri = when (intent.action) {
        Intent.ACTION_SEND -> {
            require((intent.clipData?.itemCount ?: 0) <= 1) { "Отправьте один PDF за раз." }
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: intent.clipData?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.uri
        }
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND_MULTIPLE -> {
            val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            require(uris?.size == 1) { "Отправьте один PDF за раз." }
            uris.first()
        }
        else -> throw IllegalArgumentException("Выберите PDF через «Поделиться».")
    }
    require(uri != null && uri.scheme == "content" && !uri.authority.isNullOrBlank()) {
        "Приложение не передало доступный PDF. Отправьте документ повторно."
    }
    return uri
}

class PdfShareDeliveryState : ViewModel() {
    var received = false
}

class PdfShareActivity : ComponentActivity() {
    private val vm by lazy { ViewModelProvider(this)[ScheduleViewModel::class.java] }
    private val delivery by lazy { ViewModelProvider(this)[PdfShareDeliveryState::class.java] }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Survives rotation, including after cancellation/saving. Process recreation retries the URI.
        if (!delivery.received) {
            delivery.received = true
            receive(intent)
        }
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            val dark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())
            val message by vm.message.collectAsStateWithLifecycle()
            val view = LocalView.current
            SideEffect {
                androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MaterialTheme(colorScheme = productColorScheme(settings, prefs), shapes = Shapes(large = RoundedCornerShape(28.dp))) {
                Scaffold { padding ->
                    LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(), contentPadding = PaddingValues(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        item { Text("SCHEDULE / X", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                        item { Text("Расписание из PDF", style = MaterialTheme.typography.headlineMedium) }
                        item { Text("Документ из другого приложения. Расписание сохранится только после вашего подтверждения.") }
                        message?.let { text -> item { Text(text, color = MaterialTheme.colorScheme.primary) } }
                        item { PdfImportPanel(vm) }
                        item { Button(onClick = {
                            startActivity(Intent(this@PdfShareActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
                            finish()
                        }, modifier = Modifier.fillMaxWidth()) { Text("Открыть расписание") } }
                        item { OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) { Text("Вернуться") } }
                    }
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (vm.pdfBusy.value || vm.pdfSaving.value || vm.pdfDraft.value != null) {
            vm.message.value = "Сначала сохраните или отмените текущий импорт, затем отправьте новый PDF."
        } else {
            setIntent(intent)
            receive(intent)
        }
    }
    private fun receive(source: Intent) {
        try {
            vm.importPdf(sharedPdfUri(source))
        } catch (_: Exception) {
            vm.message.value = "Не удалось принять документ. Отправьте один PDF через «Поделиться» или выберите файл ниже."
        }
    }
}
