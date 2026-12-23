package dev.sourav.qrlinko.security

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.sourav.qrlinko.R
import kotlinx.coroutines.launch

import java.text.DateFormat
import java.util.Date

@Composable
fun ScanTools(store: SecurityStore, enabled: Boolean, scan: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    var section by remember { mutableIntStateOf(0) }
    OutlinedTextField(input,{ if (it.length <= 8192) input = it },Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        label = { Text(stringResource(R.string.sec_hint)) })
    Button({ scan(input.trim()) },enabled = enabled && input.isNotBlank()) {
        Text(stringResource(R.string.sec_check))
    }
    listOf(R.string.sec_history,R.string.sec_settings).forEach { id ->
        OutlinedButton({ section = if (section == id) 0 else id },Modifier.fillMaxWidth()) {
            Text(stringResource(id))
        }
        if (section == id) LocalControls(store,id == R.string.sec_history)
    }
}

@Composable
private fun LocalControls(store: SecurityStore, history: Boolean) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<Settings?>(null) }
    LaunchedEffect(store) { state = store.load() }
    val current = state
    if (current == null) {
        LinearProgressIndicator()
        return
    }
    if (history) {
        History(current.history) { scope.launch { state = store.delete(it) } }
    } else {
        Text(stringResource(R.string.sec_policy))
        listOf(true,false).forEach { block ->
            val domains = if (block) current.rules.blocked else current.rules.trusted
            DomainList(block,domains) { host,add ->
                scope.launch { state = store.change(host,block,add) }
            }
        }
    }
}

@Composable
private fun DomainList(block: Boolean, domains: Set<String>, change: (String,Boolean) -> Unit) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OutlinedTextField(input,{ input = it.take(254); error = false },Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        label = { Text(stringResource(if (block) R.string.sec_blocked_list else R.string.sec_trusted)) },
        singleLine = true,isError = error)
    if (error) Text(stringResource(R.string.sec_invalid_host))
    Button({
        val value = input
        scope.launch {
            val host = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { normalizeDomain(value) }
            if (host == null) error = true else {
                change(host,true)
                input = ""
            }
        }
    },enabled = input.isNotBlank()) { Text(stringResource(R.string.sec_add)) }
    domains.sorted().forEach {
        Row(Modifier.fillMaxWidth()) {
            Text(it,Modifier.weight(1f))
            TextButton({ change(it,false) }) { Text(stringResource(R.string.sec_remove)) }
        }
    }
}

@Composable
private fun History(entries: List<Entry>, delete: (Entry?) -> Unit) {
    var filter by remember { mutableStateOf<Risk?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    val date = remember { DateFormat.getDateTimeInstance() }
    Text(stringResource(R.string.sec_filter))
    Box {
        OutlinedButton({ expanded = true }) { Text(stringResource(filter?.label() ?: R.string.sec_all)) }
        DropdownMenu(expanded,{ expanded = false }) {
            (Risk.entries + listOf<Risk?>(null)).forEach { risk ->
                DropdownMenuItem({ Text(stringResource(risk?.label() ?: R.string.sec_all)) },
                    { filter = risk; expanded = false })
            }
        }
    }
    val visible = entries.filter { filter == null || it.risk == filter }
    if (visible.isEmpty()) Text(stringResource(R.string.sec_empty))
    visible.forEach { entry ->
        HorizontalDivider()
        Text(date.format(Date(entry.time)),style = MaterialTheme.typography.labelMedium)
        Text(stringResource(entry.kind.label()) + " · " + stringResource(entry.risk.label()))
        if (entry.destination.isNotEmpty()) Text(entry.destination)
        TextButton({ delete(entry) }) { Text(stringResource(R.string.sec_delete)) }
    }
    if (entries.isNotEmpty()) TextButton({ clear = true }) { Text(stringResource(R.string.sec_clear)) }
    if (clear) AlertDialog(onDismissRequest = { clear = false },
        title = { Text(stringResource(R.string.sec_clear)) },
        confirmButton = { Button({ delete(null); clear = false }) { Text(stringResource(R.string.sec_delete)) } },
        dismissButton = { TextButton({ clear = false }) { Text(stringResource(R.string.sec_cancel)) } })
}

/** Keep raw inputs in process memory only, including across rotation. */
class ScanSession : androidx.lifecycle.ViewModel() {
    var content by mutableStateOf("")
    var recording by mutableStateOf(false)

    fun receive(text: String) {
        content = text
        recording = true
    }
}
