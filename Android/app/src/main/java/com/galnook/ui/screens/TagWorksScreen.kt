package com.galnook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.galnook.ui.GalViewModel
import com.galnook.ui.components.WorkGridCard

/** 某个标签下的全部作品（作品详情页点标签进来）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagWorksScreen(
    vm: GalViewModel,
    tagId: String,
    tagName: String,
    onBack: () -> Unit,
    onOpenWork: (String) -> Unit,
) {
    val state by vm.tagWorks.collectAsState()
    LaunchedEffect(tagId) { vm.loadTagWorks(tagId, tagName) }

    SettingsPage(tagName.ifBlank { "标签" }, onBack) {
        when {
            state.loading -> {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(8.dp))
                    Text("正在取这个标签的作品…", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.error != null -> {
                Text("没取到这个标签的作品：${state.error}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { vm.loadTagWorks(tagId, tagName) }) { Text("重试") }
            }

            state.works.isEmpty() -> Text("这个标签下暂时没有作品。", style = MaterialTheme.typography.bodySmall)

            else -> {
                Text(
                    "共 ${state.works.size} 部作品",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                state.works.chunked(2).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        row.forEach { work ->
                            Column(Modifier.weight(1f)) {
                                WorkGridCard(work) { onOpenWork(work.id) }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
