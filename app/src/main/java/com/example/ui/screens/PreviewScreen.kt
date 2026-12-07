package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExportFormat
import com.example.engine.GeneratedCell
import com.example.engine.SyntheticDataGenerator
import com.example.ui.DataForgeViewModel
import com.example.ui.StudioDraftState
import com.example.ui.theme.EdgeCaseAmber
import com.example.ui.theme.EdgeCaseAmberBg
import com.example.ui.theme.MonoCodeStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewScreen(
  draft: StudioDraftState,
  isWideLayout: Boolean,
  onRegeneratePreview: () -> Unit,
  onSelectSnippetFormat: (ExportFormat) -> Unit,
  onExportToUri: (android.net.Uri, ExportFormat) -> Unit,
  onCopiedSnippet: () -> Unit,
) {
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val preview = draft.previewDataset

  var selectedTableIdx by remember(preview) { mutableIntStateOf(0) }
  var pendingExportFormat by remember { mutableStateOf(ExportFormat.SQL) }
  var inspectedCell by remember { mutableStateOf<Pair<String, GeneratedCell>?>(null) }

  val createDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("*/*")
  ) { uri ->
    if (uri != null) {
      onExportToUri(uri, pendingExportFormat)
    }
  }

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
      if (preview == null || preview.tables.isEmpty()) {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("No synthetic dataset yet", style = MaterialTheme.typography.titleLarge)
            Text(
              "Define or parse a schema in Studio, then tap Synthesize.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRegeneratePreview) {
              Text("Generate Now")
            }
          }
        }
        return@Column
      }

      // Summary KPI Row
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        KpiMetricCard(
          label = "Planned Rows",
          value = DataForgeViewModel.formatCompactCount(preview.totalPlannedRows),
          accent = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f, fill = false).widthIn(min = 140.dp),
        )
        KpiMetricCard(
          label = "Seed",
          value = "#${preview.seed}",
          accent = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.weight(1f, fill = false).widthIn(min = 120.dp),
        )
        KpiMetricCard(
          label = "Preview Edge Cases",
          value = preview.previewEdgeCases.toString(),
          accent = EdgeCaseAmber,
          modifier = Modifier.weight(1f, fill = false).widthIn(min = 140.dp),
        )
        KpiMetricCard(
          label = "FK Relations",
          value = "${preview.relationalLinksVerified} Verified",
          accent = MaterialTheme.colorScheme.tertiary,
          modifier = Modifier.weight(1f, fill = false).widthIn(min = 140.dp),
        )
      }

      // Export Progress Indicator
      if (draft.exportProgress.isExporting) {
        Card(
          shape = RoundedCornerShape(14.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Streaming ${draft.exportProgress.format.label} (${draft.exportProgress.writtenRows} / ${draft.exportProgress.totalRows} rows)...",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            val progress = if (draft.exportProgress.totalRows > 0L) {
              (draft.exportProgress.writtenRows.toFloat() / draft.exportProgress.totalRows.toFloat()).coerceIn(0f, 1f)
            } else 0f
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
          }
        }
      }

      // Main Preview & Export Area
      val safeIndex = selectedTableIdx.coerceIn(0, preview.tables.lastIndex)
      val activeTable = preview.tables[safeIndex]

      val tableCard: @Composable () -> Unit = {
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text("Synthetic Data Grid", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Amber cells indicate injected edge cases (tap to inspect)",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              OutlinedButton(
                onClick = onRegeneratePreview,
                modifier = Modifier.height(44.dp).testTag("regenerate_preview_button"),
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh")
              }
            }

            if (preview.tables.size > 1) {
              TabRow(selectedTabIndex = safeIndex) {
                preview.tables.forEachIndexed { idx, t ->
                  Tab(
                    selected = idx == safeIndex,
                    onClick = { selectedTableIdx = idx },
                    text = {
                      Text(
                        text = "${t.tableName} (${DataForgeViewModel.formatCompactCount(t.plannedRows)})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    },
                  )
                }
              }
            }

            // Horizontal scrollable table
            val hScroll = rememberScrollState()
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .horizontalScroll(hScroll),
            ) {
              // Header row
              Row(
                modifier = Modifier
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .padding(vertical = 10.dp, horizontal = 8.dp),
              ) {
                activeTable.columns.forEach { col ->
                  Text(
                    text = col.name,
                    style = MonoCodeStyle.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(150.dp).padding(horizontal = 8.dp),
                  )
                }
              }
              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

              activeTable.rows.forEachIndexed { rIdx, row ->
                Row(
                  modifier = Modifier
                    .background(
                      if (rIdx % 2 == 0) MaterialTheme.colorScheme.surface
                      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    )
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                ) {
                  row.forEachIndexed { cIdx, cell ->
                    val colName = activeTable.columns[cIdx].name
                    val isFk = activeTable.columns[cIdx].foreignTable.isNotEmpty()
                    val cellBg = when {
                      cell.isEdgeCase -> EdgeCaseAmberBg.copy(alpha = 0.65f)
                      isFk -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                      else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    }
                    Row(
                      modifier = Modifier
                        .width(150.dp)
                        .padding(horizontal = 4.dp)
                        .background(cellBg, RoundedCornerShape(6.dp))
                        .clickable(enabled = cell.isEdgeCase) {
                          inspectedCell = colName to cell
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      if (cell.isEdgeCase) {
                        Icon(
                          Icons.Default.BugReport,
                          contentDescription = "Edge Case",
                          tint = EdgeCaseAmber,
                          modifier = Modifier.size(13.dp),
                        )
                      }
                      Text(
                        text = cell.value ?: "NULL",
                        style = MonoCodeStyle,
                        color = if (cell.value == null) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
              }
            }
          }
        }
      }

      val exportCard: @Composable () -> Unit = {
        val snippetText = remember(preview, draft.snippetFormat) {
          SyntheticDataGenerator.buildSampleSnippet(preview, draft.snippetFormat)
        }
        Card(
          shape = RoundedCornerShape(18.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Output & Streaming Export", style = MaterialTheme.typography.titleMedium)
              IconButton(
                onClick = {
                  clipboard.setText(AnnotatedString(snippetText))
                  onCopiedSnippet()
                },
                modifier = Modifier.testTag("copy_snippet_button"),
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy sample")
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(ExportFormat.SQL, ExportFormat.JSON, ExportFormat.CSV).forEach { fmt ->
                FilterChip(
                  selected = draft.snippetFormat == fmt,
                  onClick = { onSelectSnippetFormat(fmt) },
                  label = { Text(fmt.name) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                  ),
                )
              }
            }

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = snippetText,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                  .horizontalScroll(rememberScrollState())
                  .padding(12.dp),
              )
            }

            Text(
              text = "Export up to ${DataForgeViewModel.formatCompactCount(draft.defaultRowsPerTable.coerceAtMost(250_000L))} rows/table directly to a file:",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(ExportFormat.SQL, ExportFormat.JSON, ExportFormat.CSV).forEach { fmt ->
                Button(
                  onClick = {
                    pendingExportFormat = fmt
                    val base = draft.schemaName.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "dataforge" }
                    createDocumentLauncher.launch("${base}_seed_${draft.seed}.${fmt.extension}")
                  },
                  enabled = !draft.exportProgress.isExporting,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("export_${fmt.name.lowercase()}_button"),
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (fmt == ExportFormat.SQL) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                  ),
                ) {
                  Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(fmt.name, style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }
        }
      }

      if (isWideLayout) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Box(modifier = Modifier.weight(1.2f)) { tableCard() }
          Box(modifier = Modifier.weight(0.8f)) { exportCard() }
        }
      } else {
        tableCard()
        exportCard()
      }
    }
  }

  inspectedCell?.let { (colName, cell) ->
    AlertDialog(
      onDismissRequest = { inspectedCell = null },
      title = { Text("Edge-Case Cell: $colName") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Reason: ${cell.edgeReason}",
            style = MaterialTheme.typography.labelLarge,
            color = EdgeCaseAmber,
          )
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = cell.value ?: "NULL",
              style = MonoCodeStyle,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { inspectedCell = null }) {
          Text("Close")
        }
      },
    )
  }
}

@Composable
private fun KpiMetricCard(
  label: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(text = value, style = MaterialTheme.typography.titleLarge, color = accent)
    }
  }
}
