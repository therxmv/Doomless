package com.therxmv.doomless.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.therxmv.doomless.R
import com.therxmv.doomless.match.Strictness
import com.therxmv.doomless.match.Topic
import com.therxmv.doomless.service.Feed
import com.therxmv.doomless.service.ReelsGuardService
import com.therxmv.doomless.settings.CoverStyle
import com.therxmv.doomless.settings.Settings
import com.therxmv.doomless.settings.SettingsStore
import com.therxmv.doomless.settings.Stats
import java.util.UUID

@Composable
fun MainScreen(store: SettingsStore) {
  val context = LocalContext.current
  val settings by store.settings.collectAsStateWithLifecycle()
  val stats by store.stats.collectAsStateWithLifecycle()
  var serviceOn by remember { mutableStateOf(isServiceOn(context)) }
  LifecycleResumeEffect(Unit) { serviceOn = isServiceOn(context); onPauseOrDispose {} }
  var editing by remember { mutableStateOf<Topic?>(null) }

  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
      StatusCard(context, serviceOn, settings, stats) { on -> store.update { it.copy(active = on) } }

      Heading(R.string.strictness)
      Column(Modifier.selectableGroup()) {
        Level(Strictness.RELAXED, R.string.relaxed, R.string.relaxed_detail, settings, store)
        Level(Strictness.STRICT, R.string.strict, R.string.strict_detail, settings, store)
        Level(Strictness.SUPER_STRICT, R.string.super_strict, R.string.super_strict_detail, settings, store)
      }

      Heading(R.string.cover)
      Column(Modifier.selectableGroup()) {
        Choice(settings.cover == CoverStyle.BLUR, R.string.cover_blur, R.string.cover_blur_detail) { store.update { it.copy(cover = CoverStyle.BLUR) } }
        Choice(settings.cover == CoverStyle.BLACK, R.string.cover_black, R.string.cover_black_detail) { store.update { it.copy(cover = CoverStyle.BLACK) } }
      }

      SmartRow(settings, store)

      Heading(R.string.topics)
      settings.topics.forEach { topic ->
        TopicRow(
          topic,
          detail = if (topic.builtIn) stringResource(R.string.marvel_detail) else topic.obvious.joinToString(", "),
          onEdit = if (topic.builtIn) null else ({ editing = topic }),
          onToggle = { on ->
            store.update { s ->
              if (topic.builtIn) s.copy(marvelEnabled = on)
              else s.copy(userTopics = s.userTopics.map { if (it.id == topic.id) it.copy(enabled = on) else it })
            }
          },
        )
      }
      OutlinedButton(onClick = { editing = Topic(id = "", name = "") }) { Text(stringResource(R.string.add_topic)) }

      Text(
        stringResource(R.string.limits),
        Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  editing?.let { topic ->
    TopicDialog(
      topic,
      onDismiss = { editing = null },
      onDelete = { store.update { s -> s.copy(userTopics = s.userTopics.filterNot { it.id == topic.id }) }; editing = null },
      onSave = { saved ->
        store.update { s ->
          s.copy(
            userTopics = if (topic.id.isEmpty()) s.userTopics + saved.copy(id = UUID.randomUUID().toString())
            else s.userTopics.map { if (it.id == topic.id) saved else it }
          )
        }
        editing = null
      },
    )
  }
}

@Composable
private fun Heading(text: Int) = Text(stringResource(text), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun StatusCard(context: Context, serviceOn: Boolean, settings: Settings, stats: Stats, onActive: (Boolean) -> Unit) {
  val colors = MaterialTheme.colorScheme
  Card(
    colors = CardDefaults.cardColors(
      containerColor = if (serviceOn && settings.active) colors.primaryContainer else colors.surfaceVariant,
      contentColor = if (serviceOn && settings.active) colors.onPrimaryContainer else colors.onSurfaceVariant,
    ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          stringResource(if (!serviceOn) R.string.status_off else if (settings.active) R.string.status_on else R.string.status_paused),
          Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
        )
        if (serviceOn) Switch(settings.active, onActive)
      }
      if (!serviceOn) {
        Text(stringResource(R.string.status_off_detail))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = { context.startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text(stringResource(R.string.open_accessibility))
          }
          TextButton(onClick = {
            context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
          }) { Text(stringResource(R.string.open_app_info)) }
        }
      } else if (stats.lastCheckedAt == 0L) {
        Text(stringResource(R.string.never_checked))
      } else {
        Text(stringResource(R.string.stats, stats.checked, stats.hidden))
        Text(
          stringResource(R.string.last_checked, DateUtils.getRelativeTimeSpanString(stats.lastCheckedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)),
          style = MaterialTheme.typography.bodySmall,
        )
      }
      if (!remember { isInstalled(context) }) Text(stringResource(R.string.no_instagram), color = colors.error)
    }
  }
}

@Composable
private fun Level(level: Strictness, name: Int, detail: Int, settings: Settings, store: SettingsStore) =
  Choice(settings.strictness == level, name, detail) { store.update { it.copy(strictness = level) } }

@Composable
private fun Choice(selected: Boolean, name: Int, detail: Int, onSelect: () -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .selectable(selected, role = Role.RadioButton, onClick = onSelect)
      .padding(vertical = 10.dp),
  ) {
    RadioButton(selected, onClick = null)
    Spacer(Modifier.width(14.dp))
    Column {
      Text(stringResource(name), style = MaterialTheme.typography.bodyLarge)
      Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun SmartRow(settings: Settings, store: SettingsStore) {
  val usable = settings.marvelEnabled && settings.strictness != Strictness.RELAXED
  Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(stringResource(R.string.smart), style = MaterialTheme.typography.titleMedium)
      Text(
        stringResource(if (usable) R.string.smart_detail else R.string.smart_unusable),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(12.dp))
    Switch(settings.smart, { on -> store.update { it.copy(smart = on) } }, enabled = usable || settings.smart)
  }
}

@Composable
private fun TopicRow(topic: Topic, detail: String, onEdit: (() -> Unit)?, onToggle: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(
      Modifier.weight(1f).then(if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier).padding(vertical = 8.dp)
    ) {
      Text(topic.name, style = MaterialTheme.typography.bodyLarge)
      Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
    }
    Spacer(Modifier.width(12.dp))
    Switch(topic.enabled, onToggle)
  }
}

@Composable
private fun TopicDialog(topic: Topic, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Topic) -> Unit) {
  var name by rememberSaveable { mutableStateOf(topic.name) }
  // The name is always searched for too, so it isn't repeated in the keywords field.
  var keywords by rememberSaveable { mutableStateOf(topic.obvious.filter { it != topic.name }.joinToString(", ")) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(if (topic.id.isEmpty()) R.string.add_topic else R.string.edit_topic)) },
    text = {
      Column {
        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.topic_name)) }, singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
          keywords, { keywords = it },
          label = { Text(stringResource(R.string.topic_keywords)) },
          supportingText = { Text(stringResource(R.string.topic_keywords_hint)) },
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = name.any { it.isLetterOrDigit() },
        onClick = {
          val words = (listOf(name) + keywords.split(',', ';', '\n')).map { it.trim() }.filter { w -> w.any { it.isLetterOrDigit() } }.distinct()
          onSave(topic.copy(name = name.trim(), obvious = words))
        },
      ) { Text(stringResource(R.string.save)) }
    },
    dismissButton = {
      Row {
        if (topic.id.isNotEmpty()) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
      }
    },
  )
}

private fun isInstalled(context: Context) = Feed.all.any { f -> runCatching { context.packageManager.getPackageInfo(f.app, 0) }.isSuccess }

private fun isServiceOn(context: Context): Boolean {
  val mine = ComponentName(context, ReelsGuardService::class.java)
  val enabled = AndroidSettings.Secure.getString(context.contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
  return enabled.orEmpty().split(':').any { ComponentName.unflattenFromString(it) == mine }
}
