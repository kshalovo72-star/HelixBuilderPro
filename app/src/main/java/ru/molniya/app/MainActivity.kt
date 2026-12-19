package ru.molniya.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Native Compose entry point. Legacy features remain available until ported and verified. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MigrationHome(onOpenLegacy = { startActivity(Intent(this, LegacyActivity::class.java)) }, onBackup = { startActivity(Intent(this, LegacyActivity::class.java).putExtra("create_backup", true)) })
                }
            }
        }
    }
}

@Composable
private fun MigrationHome(onOpenLegacy: () -> Unit, onBackup: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("⚡ Молния", fontSize = 34.sp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Новая версия на Jetpack Compose", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Переносим функции поэтапно. Старые данные и возможности остаются доступны в исходной версии, пока новые экраны не пройдут проверку.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(24.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Этап 1 · Новый нативный каркас", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Compose запущен. Следующий этап — перенос хранилища и экранов с проверкой сохранности данных.")
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onOpenLegacy, modifier = Modifier.fillMaxWidth()) {
            Text("Открыть все функции старой Молнии")
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) {
            Text("Создать резервную копию данных")
        }
    }
}
