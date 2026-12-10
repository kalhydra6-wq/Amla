package com.amala.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.amala.app.R
import com.amala.app.data.AutoEqRepository
import com.amala.app.model.AudioBrands
import com.amala.app.viewmodel.MainViewModel

/** Equalizer314-style main UI, rebuilt offline with Amla branding and no network permission. */
@Composable
fun Eq314Screen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val entries = remember(context) { AutoEqRepository.index(context) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AutoEqRepository.Entry?>(null) }
    var brand by remember { mutableStateOf<String?>(null) }

    val entry = selected
    if (entry != null) {
        val detail = remember(entry.path) { AutoEqRepository.detail(context, entry.path) }
        DetailView(entry, detail, onBack = { selected = null }, onApply = { model ->
            viewModel.applyAutoEq(model)
        })
        return
    }

    val filtered = remember(entries, query) {
        val q = query.trim()
        val list = if (q.isBlank()) {
            entries
        } else {
            entries.filter {
                it.name.contains(q, true) || it.source.contains(q, true) || it.type.contains(q, true)
            }
        }
        list.take(300)
    }

    Column(Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.padding(start = 8.dp))
                    Text(stringResource(R.string.eq314_title), style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq314_brand_title))
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.eq314_brand_info), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AudioBrands.all.forEach { name ->
                        FilterChip(
                            selected = brand == name,
                            onClick = { brand = name },
                            label = { Text(name, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                if (brand != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.eq314_brand_current, brand!!),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Button(onClick = { viewModel.applyBrandEq(brand!!) }) {
                        Text(stringResource(R.string.eq314_apply_brand, brand!!))
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.eq314_search)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Spacer(Modifier.height(8.dp))

        Text(
            stringResource(R.string.eq314_count, filtered.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.name + it.source + it.path }) { item ->
                Card(
                    Modifier
                        .fillMaxWidth()
                        .clickable { selected = item },
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${item.type} · ${item.source} · ${item.rig}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailView(
    entry: AutoEqRepository.Entry,
    detail: AutoEqRepository.Detail?,
    onBack: () -> Unit,
    onApply: (AutoEqRepository.Detail) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = stringResource(R.string.eq314_back))
            }
            Text(entry.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        if (detail == null) {
            Text(
                stringResource(R.string.eq314_no_detail),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
            return
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(16.dp)) {
                InfoRow(stringResource(R.string.eq314_preamp, String.format(java.util.Locale.US, "%.1f", detail.preampDb)))
                Spacer(Modifier.height(8.dp))
                detail.bands.forEachIndexed { index, band ->
                    Text(
                        "${index + 1}. ${String.format(java.util.Locale.US, "%.0f", band.frequencyHz)} Hz  " +
                            "${String.format(java.util.Locale.US, "%+.1f", band.gainDb)} dB  " +
                            "Q ${String.format(java.util.Locale.US, "%.2f", band.q)}",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onApply(detail) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(stringResource(R.string.eq314_apply))
        }
        Text(
            stringResource(R.string.autoeq_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun InfoRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}
