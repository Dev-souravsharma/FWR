package dev.sourav.qrlinko.security

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.sourav.qrlinko.R
import kotlinx.coroutines.launch

import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
internal fun OnlinePreview(result: Assessment, store: SecurityStore, open: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var inspection by remember { mutableStateOf<Inspection?>(null) }
    val url = requireNotNull(result.target)
    if (url.startsWith("https://") && result.domain?.base != null &&
        !url.substringAfter("://").substringBefore('/').contains(':')) {
        OutlinedButton({ asking = true },enabled = !busy) { Text(stringResource(R.string.sec_inspect)) }
    } else Text(stringResource(R.string.sec_restricted))
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.sec_online)) },
        text = { Text(stringResource(R.string.sec_privacy)) },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.sec_cancel)) } },
        confirmButton = {
            Button({
                asking = false
                busy = true
                scope.launch {
                    try {
                        val engine = SecurityEngine(store.load().rules)
                        inspection = withContext(Dispatchers.IO) {
                            Inspector(engine).inspect(url) { isActive }
                        }
                    } finally { busy = false }
                }
            }) { Text(stringResource(R.string.sec_confirm)) }
        }
    )
    val check = inspection
    if (busy) LinearProgressIndicator()
    else {
        if (check != null) Chain(check)
        if (check == null || check.outcome == Outcome.COMPLETE) open()
    }
}

@Composable
private fun Chain(check: Inspection) {
    Text(stringResource(R.string.sec_online),style = MaterialTheme.typography.titleMedium)
    check.hops.forEachIndexed { index,hop ->
        val report = hop.report
        HorizontalDivider()
        if (index > 0 && report.domain?.base != check.hops[index-1].report.domain?.base)
            Text(stringResource(R.string.sec_site_change))
        Text(report.target ?: report.domain?.host.orEmpty())
        Text(stringResource(report.risk.label()))
        report.findings.forEach { Text(stringResource(it.label())) }
        hop.headers?.let {
            Text(stringResource(R.string.sec_expiry,it.status,DateFormat.getDateInstance().format(Date(it.expires))))
            if (it.attachment) Text(stringResource(R.string.sec_metadata))
        }
    }
    Text(stringResource(check.outcome.label()),style = MaterialTheme.typography.titleMedium)
}
