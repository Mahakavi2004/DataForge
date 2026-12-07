package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schema
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.GenerationRun
import com.example.data.model.GenerationSchema
import com.example.ui.DataForgeViewModel
import com.example.ui.UiState
import com.example.ui.theme.MonoCodeStyle
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun HistoryScreen(
  user: FirebaseUser,
  schemasState: UiState<List<GenerationSchema>>,
  runsState: UiState<List<GenerationRun>>,
  isWideLayout: Boolean,
  onLoadSchema: (GenerationSchema) -> Unit,
  onDeleteSchema: (String) -> Unit,
  onDeleteRun: (String) -> Unit,
  onSignOut: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 1200.dp)
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      DeveloperAccountCard(user = user, onSignOut = onSignOut)

      if (isWideLayout) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Box(modifier = Modifier.weight(1f)) {
            SavedSchemasSection(
              schemasState = schemasState,
              onLoadSchema = onLoadSchema,
              onDeleteSchema = onDeleteSchema,
            )
          }
          Box(modifier = Modifier.weight(1f)) {
            RunHistorySection(
              runsState = runsState,
              onDeleteRun = onDeleteRun,
            )
          }
        }
      } else {
        SavedSchemasSection(
          schemasState = schemasState,
          onLoadSchema = onLoadSchema,
          onDeleteSchema = onDeleteSchema,
        )
        RunHistorySection(
          runsState = runsState,
          onDeleteRun = onDeleteRun,
        )
      }
    }
  }
}

@Composable
private fun DeveloperAccountCard(
  user: FirebaseUser,
  onSignOut: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (user.photoUrl != null) {
          AsyncImage(
            model = user.photoUrl,
            contentDescription = "Google account avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape),
          )
        } else {
          Box(
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = (user.displayName?.firstOrNull() ?: 'D').uppercase(),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }

        Column {
          Text(
            text = user.displayName ?: "Developer",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = user.email ?: user.uid,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.height(48.dp).testTag("sign_out_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
          contentColor = MaterialTheme.colorScheme.error,
        ),
      ) {
        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Sign Out")
      }
    }
  }
}

@Composable
private fun SavedSchemasSection(
  schemasState: UiState<List<GenerationSchema>>,
  onLoadSchema: (GenerationSchema) -> Unit,
  onDeleteSchema: (String) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Default.Schema, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text("Saved Cloud Schemas", style = MaterialTheme.typography.titleMedium)
      }

      when (schemasState) {
        is UiState.Loading -> {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is UiState.Error -> {
          Text(
            text = schemasState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        is UiState.Success -> {
          if (schemasState.data.isEmpty()) {
            Text(
              text = "No saved schemas yet. Configure a schema in Studio and tap Save to sync it across devices.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            schemasState.data.forEach { schema ->
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = schema.name,
                      style = MaterialTheme.typography.titleSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${schema.tables.size} table(s) • Seed #${schema.seed} • ${schema.edgeCaseRatePct}% edge cases",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                      onClick = { onLoadSchema(schema) },
                      modifier = Modifier.height(40.dp).testTag("load_schema_${schema.id}"),
                      shape = RoundedCornerShape(10.dp),
                    ) {
                      Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Load", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                      onClick = { onDeleteSchema(schema.id) },
                      modifier = Modifier.size(48.dp),
                    ) {
                      Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete schema",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun RunHistorySection(
  runsState: UiState<List<GenerationRun>>,
  onDeleteRun: (String) -> Unit,
) {
  val dateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Text("Generation Audit Runs", style = MaterialTheme.typography.titleMedium)
      }

      when (runsState) {
        is UiState.Loading -> {
          Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is UiState.Error -> {
          Text(
            text = runsState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
        is UiState.Success -> {
          if (runsState.data.isEmpty()) {
            Text(
              text = "No synthesis runs recorded yet. Tap Synthesize or export a dataset to log reproducible runs.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            runsState.data.forEach { run ->
              val ts = run.createdAt ?: Timestamp.now()
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Text(
                        text = run.schemaName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                      ) {
                        Text(
                          text = run.exportFormat,
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                          color = MaterialTheme.colorScheme.onSecondaryContainer,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                      }
                    }
                    Text(
                      text = "${DataForgeViewModel.formatCompactCount(run.rowsGenerated)} rows • Seed #${run.seed} • ${run.durationMs}ms",
                      style = MonoCodeStyle,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                      text = "${dateFormatter.format(ts.toDate())} • ${run.edgeCasesInjected} edge cases",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(
                    onClick = { onDeleteRun(run.id) },
                    modifier = Modifier.size(48.dp),
                  ) {
                    Icon(
                      Icons.Default.DeleteOutline,
                      contentDescription = "Delete run",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
