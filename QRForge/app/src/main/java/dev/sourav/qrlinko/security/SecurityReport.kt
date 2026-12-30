package dev.sourav.qrlinko.security

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.sourav.qrlinko.R
import kotlinx.coroutines.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext

@Composable
fun SecurityReport(raw: String, store: SecurityStore, record: Boolean, recorded: () -> Unit) {
    var report by remember(raw) { mutableStateOf<Assessment?>(null) }
    var failed by remember(raw) { mutableStateOf(false) }
    LaunchedEffect(raw) {
        try {
            report = store.assess(raw,record)
            recorded()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    val result = report
    if (failed) Text(stringResource(R.string.sec_failed))
    else if (result == null) LinearProgressIndicator()
    else key(raw) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(result.kind.label()),style = MaterialTheme.typography.labelLarge)
                Text(stringResource(result.risk.label()),style = MaterialTheme.typography.headlineSmall,
                    color = if (result.risk == Risk.HIGH) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                result.domain?.let { domain ->
                    Text(stringResource(R.string.sec_host,domain.host),style = MaterialTheme.typography.titleMedium)
                    domain.base?.let { Text(stringResource(R.string.sec_domain,it)) }
                    Text(stringResource(R.string.sec_protocol,domain.protocol))
                    if (domain.subdomains.isNotEmpty()) Text(stringResource(R.string.sec_sub,domain.subdomains))
                    if (domain.familiar) Text(stringResource(R.string.sec_familiar))
                }
                if (result.payment.isNotEmpty()) PaymentPreview(result.payment)
                result.network?.let { Text(stringResource(R.string.sec_network_info,it.first,it.second)) }
                if (result.kind == Kind.OTHER) Text(stringResource(R.string.sec_unknown_text))
                result.findings.forEach {
                    HorizontalDivider()
                    Text(stringResource(if (it.heuristic) R.string.sec_signal else R.string.sec_facts),
                        style = MaterialTheme.typography.labelMedium)
                    Text(stringResource(it.label()))
                }
                Text(stringResource(R.string.sec_notice),style = MaterialTheme.typography.bodySmall)
                result.action?.let { action ->
                    if (action == Action.BROWSER) OnlinePreview(result,store) { ConfirmAction(action,result,raw,store) }
                    else ConfirmAction(action,result,raw,store)
                }
            }
        }
    }
}

@Composable
private fun PaymentPreview(fields: Map<String,String>) {
    Text(stringResource(R.string.sec_upi))
    val labels = mapOf("pa" to R.string.sec_pa,"pn" to R.string.sec_pn,"am" to R.string.sec_am,
        "cu" to R.string.sec_cu,"tr" to R.string.sec_tr,"tn" to R.string.sec_tn)
    if ("am" !in fields) Text(stringResource(R.string.sec_no_amount))
    fields.forEach { (key,value) ->
        Text(labels[key]?.let { stringResource(it) } ?: key,style = MaterialTheme.typography.labelLarge)
        Text(value)
    }
}

@Composable
private fun ConfirmAction(action: Action, result: Assessment, raw: String, store: SecurityStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirming by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    Button({ confirming = true },enabled = !checking) { Text(stringResource(action.label())) }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text(stringResource(R.string.sec_verify)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(result.risk.label()))
                result.domain?.let { Text(it.host) }
                result.payment["pa"]?.let { Text(it) }
                if (action == Action.PAYMENT) {
                    Text(result.payment["am"]?.let { it + " INR" } ?: stringResource(R.string.sec_no_amount))
                }
                Text(stringResource(when (action) {
                    Action.BROWSER -> R.string.sec_browser_notice
                    Action.PAYMENT -> R.string.sec_upi
                    Action.WIFI_SETTINGS -> R.string.sec_network
                }))
            }
        },
        confirmButton = {
            Button({
                confirming = false
                checking = true
                scope.launch {
                    try {
                        if (store.assess(raw,false) == result) context.launchApproved(action,result.target)
                        else Toast.makeText(context,R.string.sec_changed,Toast.LENGTH_LONG).show()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context,R.string.sec_unavailable,Toast.LENGTH_LONG).show()
                    } finally { checking = false }
                }
            }) { Text(stringResource(R.string.sec_confirm)) }
        },
        dismissButton = { TextButton({ confirming = false }) { Text(stringResource(R.string.sec_cancel)) } }
    )
}

/** Construct a fresh intent. Never forward incoming extras, flags, components or ClipData. */
private fun Context.launchApproved(action: Action, target: String?) {
    val intent = when (action) {
        Action.WIFI_SETTINGS -> Intent(AndroidSettings.ACTION_WIFI_SETTINGS)
        Action.BROWSER -> Intent(Intent.ACTION_VIEW,Uri.parse(requireNotNull(target))).addCategory(Intent.CATEGORY_BROWSABLE)
        Action.PAYMENT -> Intent(Intent.ACTION_VIEW,Uri.parse(requireNotNull(target)))
    }
    startActivity(intent)
}
