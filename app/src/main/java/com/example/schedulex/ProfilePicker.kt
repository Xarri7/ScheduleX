package com.example.schedulex

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ProfilePicker(options: List<String>, selected: String, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Surface(onClick = { open = true }, enabled = enabled && options.isNotEmpty(),
        shape = RoundedCornerShape(20.dp), color = colors.primary.copy(alpha = .09f)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isTeacherAudience(selected)) "Преподаватель" else "Группа",
                    style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(audienceLabel(selected).ifBlank { "Нет доступных профилей" },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            if (options.isNotEmpty()) Text("Выбрать  ›", color = colors.primary)
        }
    }
    if (open) {
        var query by rememberSaveable { mutableStateOf("") }
        val visible = remember(query, options) { options.filter { matchesAudience(it, query) } }
        AlertDialog(onDismissRequest = { open = false }, title = { Text("Выбор расписания") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Поиск по имени или группе") },
                        shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                    if (visible.isEmpty()) Text("Нет совпадений")
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(visible, key = { it }) { value ->
                            Surface(onClick = { onSelect(value); open = false }, shape = RoundedCornerShape(14.dp),
                                color = if (value == selected) colors.primary.copy(alpha = .1f) else androidx.compose.ui.graphics.Color.Transparent) {
                                Text(audienceLabel(value) + if (value == selected) "  ✓" else "",
                                    modifier = Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { open = false }) { Text("Закрыть") } })
    }
}
