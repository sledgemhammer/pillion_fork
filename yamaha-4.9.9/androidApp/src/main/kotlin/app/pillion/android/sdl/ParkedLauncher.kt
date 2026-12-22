package app.pillion.android.sdl

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ParkedLauncher() {
    val selected by ParkedControl.launcher.collectAsState()
    val pkg = selected ?: return
    val context = LocalContext.current
    var open by remember(pkg) { mutableStateOf(true) }
    var query by remember(pkg) { mutableStateOf("") }
    val feedback by ParkedControl.feedback.collectAsState()
    val apps by produceState<List<Pair<String,String>>?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0)
                .map { it.activityInfo.packageName }.toSet()
            pm.queryIntentActivities(intent,0).mapNotNull {
                val id = it.activityInfo.packageName
                if (id == pkg || id == context.packageName || id in homes) null
                else it.loadLabel(pm).toString() to id
            }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
        }
    }
    if (!open) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), contentAlignment=androidx.compose.ui.Alignment.TopEnd) {
            Button(onClick={open=true}) { Text("Apps openen") }
        }
        return
    }
    AlertDialog(
        onDismissRequest={open=false},
        title={Text("Andere app openen")},
        text={
            Column {
                Text("Kies direct een app. Home kan de spiegeling zwart maken. Gebruik Terug om hier terug te komen.")
                Text(feedback, style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(query,{query=it},singleLine=true,label={Text("Zoeken")},modifier=Modifier.fillMaxWidth())
                val list = apps?.filter { it.first.contains(query.trim(),true) }
                if (list == null) Text("Apps laden…")
                else if (list.isEmpty()) Text("Geen apps gevonden")
                else LazyColumn(Modifier.heightIn(max=340.dp)) {
                    items(list,key={it.second}) { (name,id) ->
                        TextButton(onClick={
                            if (ParkedControl.launcher.value == pkg) runCatching {
                                val launch = requireNotNull(context.packageManager.getLaunchIntentForPackage(id))
                                require(launch.component?.packageName == id && id != pkg)
                                context.startActivity(launch)
                            }.onFailure { Toast.makeText(context,"App niet beschikbaar",Toast.LENGTH_SHORT).show() }
                        },modifier=Modifier.fillMaxWidth()) { Text(name,modifier=Modifier.fillMaxWidth()) }
                    }
                }
            }
        },
        confirmButton={TextButton(onClick={open=false}){Text("Terug naar Pillion")}}
    )
}
