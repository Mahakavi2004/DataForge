package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.FieldDef
import com.example.data.model.SemanticType
import com.example.data.model.SourceFormat
import com.example.data.model.TableDef
import com.example.engine.SchemaParser
import com.example.engine.SchemaTemplate
import com.example.ui.DataForgeViewModel
import com.example.ui.StudioDraftState
import com.example.ui.theme.MonoCodeStyle
import kotlin.math.roundToLong

@Composable
fun StudioScreen(
  draft: StudioDraftState,
  isWideLayout: Boolean,
  onApplyTemplate: (SchemaTemplate) -> Unit,
  onSchemaNameChange: (String) -> Unit,
  onSourceFormatChange: (SourceFormat) -> Unit,
  onRawDdlChange: (String) -> Unit,
  onParseSchema: () -> Unit,
  onUpdateFieldRule: (Int, Int, SemanticType, Boolean, Long) -> Unit,
  onSeedChange: (String) -> Unit,
  onRandomizeSeed: () -> Unit,
  onRowsPerTableChange: (Long) -> Unit,
  onEdgeCaseRateChange: (Long) -> Unit,
  onToggleSpecialChars: (Boolean) -> Unit,
  onToggleLongStrings: (Boolean) -> Unit,
  onToggleIrregularEmails: (Boolean) -> Unit,
  onToggleNullables: (Boolean) -> Unit,
  onToggleAnonymizePii: (Boolean) -> Unit,
  onSaveSchema: () -> Unit,
  onGenerateAndOpenPreview: () -> Unit,
) {
  var editingField by remember { mutableStateOf<Triple<Int, Int, FieldDef>?>(null) }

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
      // Header bar with quick actions
      StudioHeaderActions(
        draft = draft,
        onSaveSchema = onSaveSchema,
        onGenerateAndOpenPreview = onGenerateAndOpenPreview,
      )

      if (isWideLayout) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            SchemaDefinitionCard(
              draft = draft,
              onApplyTemplate = onApplyTemplate,
              onSchemaNameChange = onSchemaNameChange,
              onSourceFormatChange = onSourceFormatChange,
              onRawDdlChange = onRawDdlChange,
              onParseSchema = onParseSchema,
            )
          }
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            SeedRulesCard(
              draft = draft,
              onSeedChange = onSeedChange,
              onRandomizeSeed = onRandomizeSeed,
              onRowsPerTableChange = onRowsPerTableChange,
              onEdgeCaseRateChange = onEdgeCaseRateChange,
              onToggleSpecialChars = onToggleSpecialChars,
              onToggleLongStrings = onToggleLongStrings,
              onToggleIrregularEmails = onToggleIrregularEmails,
              onToggleNullables = onToggleNullables,
              onToggleAnonymizePii = onToggleAnonymizePii,
            )
            InferredTablesCard(
              tables = draft.tables,
              onFieldClick = { tIdx, fIdx, field ->
                editingField = Triple(tIdx, fIdx, field)
              },
            )
          }
        }
      } else {
        SchemaDefinitionCard(
          draft = draft,
          onApplyTemplate = onApplyTemplate,
          onSchemaNameChange = onSchemaNameChange,
          onSourceFormatChange = onSourceFormatChange,
          onRawDdlChange = onRawDdlChange,
          onParseSchema = onParseSchema,
        )
        SeedRulesCard(
          draft = draft,
          onSeedChange = onSeedChange,
          onRandomizeSeed = onRandomizeSeed,
          onRowsPerTableChange = onRowsPerTableChange,
          onEdgeCaseRateChange = onEdgeCaseRateChange,
          onToggleSpecialChars = onToggleSpecialChars,
          onToggleLongStrings = onToggleLongStrings,
          onToggleIrregularEmails = onToggleIrregularEmails,
          onToggleNullables = onToggleNullables,
          onToggleAnonymizePii = onToggleAnonymizePii,
        )
        InferredTablesCard(
          tables = draft.tables,
          onFieldClick = { tIdx, fIdx, field ->
            editingField = Triple(tIdx, fIdx, field)
          },
        )
      }
    }
  }

  editingField?.let { (tableIdx, fieldIdx, field) ->
    FieldRuleEditorDialog(
      field = field,
      onDismiss = { editingField = null },
      onConfirm = { newType, newNullable, newMaxLen ->
        onUpdateFieldRule(tableIdx, fieldIdx, newType, newNullable, newMaxLen)
        editingField = null
      },
    )
  }
}

@Composable
private fun StudioHeaderActions(
  draft: StudioDraftState,
  onSaveSchema: () -> Unit,
  onGenerateAndOpenPreview: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface,
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Schema & Seed Studio",
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = "${draft.tables.size} table(s) • ${draft.tables.sumOf { it.fields.size }} inferred fields • Seed #${draft.seed}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onSaveSchema,
          enabled = !draft.isSaving,
          modifier = Modifier.height(48.dp).testTag("save_schema_button"),
          shape = RoundedCornerShape(12.dp),
        ) {
          if (draft.isSaving) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Icon(Icons.Default.CloudUpload, contentDescription = "Save Schema", modifier = Modifier.size(18.dp))
          }
          Spacer(modifier = Modifier.width(6.dp))
          Text("Save", style = MaterialTheme.typography.labelLarge)
        }

        Button(
          onClick = onGenerateAndOpenPreview,
          enabled = draft.tables.isNotEmpty(),
          modifier = Modifier.height(48.dp).testTag("synthesize_button"),
          shape = RoundedCornerShape(12.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
          ),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Synthesize", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
private fun SchemaDefinitionCard(
  draft: StudioDraftState,
  onApplyTemplate: (SchemaTemplate) -> Unit,
  onSchemaNameChange: (String) -> Unit,
  onSourceFormatChange: (SourceFormat) -> Unit,
  onRawDdlChange: (String) -> Unit,
  onParseSchema: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Default.Code,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
          text = "1. Database Schema Input",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      // Starter templates bar
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SchemaParser.starterTemplates.forEach { tpl ->
          FilterChip(
            selected = draft.schemaName == tpl.title,
            onClick = { onApplyTemplate(tpl) },
            label = { Text(tpl.title, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.testTag("template_${tpl.id}"),
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
          )
        }
      }

      OutlinedTextField(
        value = draft.schemaName,
        onValueChange = onSchemaNameChange,
        label = { Text("Schema Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("schema_name_input"),
        shape = RoundedCornerShape(12.dp),
      )

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(SourceFormat.SQL_DDL, SourceFormat.JSON_SCHEMA).forEach { fmt ->
          FilterChip(
            selected = draft.sourceFormat == fmt,
            onClick = { onSourceFormatChange(fmt) },
            label = { Text(fmt.label) },
          )
        }
      }

      OutlinedTextField(
        value = draft.rawDdl,
        onValueChange = onRawDdlChange,
        label = { Text("SQL DDL (CREATE TABLE ...) or JSON Schema") },
        textStyle = MonoCodeStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 180.dp, max = 280.dp)
          .testTag("schema_ddl_input"),
        shape = RoundedCornerShape(12.dp),
      )

      if (draft.parseError != null) {
        Text(
          text = draft.parseError,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Button(
        onClick = onParseSchema,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("parse_schema_button"),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.secondary,
          contentColor = MaterialTheme.colorScheme.onSecondary,
        ),
      ) {
        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Parse Schema & Infer Field Types", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeedRulesCard(
  draft: StudioDraftState,
  onSeedChange: (String) -> Unit,
  onRandomizeSeed: () -> Unit,
  onRowsPerTableChange: (Long) -> Unit,
  onEdgeCaseRateChange: (Long) -> Unit,
  onToggleSpecialChars: (Boolean) -> Unit,
  onToggleLongStrings: (Boolean) -> Unit,
  onToggleIrregularEmails: (Boolean) -> Unit,
  onToggleNullables: (Boolean) -> Unit,
  onToggleAnonymizePii: (Boolean) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Default.Tune,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "2. Seed & Edge-Case Rules",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      // Deterministic Seed + Randomize
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = draft.seed.toString(),
          onValueChange = onSeedChange,
          label = { Text("Deterministic Seed") },
          singleLine = true,
          textStyle = MonoCodeStyle,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.weight(1f).testTag("seed_input"),
          shape = RoundedCornerShape(12.dp),
        )
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(52.dp),
        ) {
          IconButton(
            onClick = onRandomizeSeed,
            modifier = Modifier.testTag("randomize_seed_button"),
          ) {
            Icon(
              Icons.Default.Casino,
              contentDescription = "Randomize seed",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
          }
        }
      }

      // Row Scale Selector
      Text(
        text = "Target Rows per Root Table: ${DataForgeViewModel.formatCompactCount(draft.defaultRowsPerTable)}",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(100L to "100", 1000L to "1K", 10_000L to "10K", 100_000L to "100K", 1_000_000L to "1M").forEach { (value, label) ->
          FilterChip(
            selected = draft.defaultRowsPerTable == value,
            onClick = { onRowsPerTableChange(value) },
            label = { Text(label) },
            modifier = Modifier.testTag("rows_chip_$label"),
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          )
        }
      }

      // Edge-case injection rate slider
      Column {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Edge-Case Stress Rate",
            style = MaterialTheme.typography.labelLarge,
          )
          Text(
            text = "${draft.edgeCaseRatePct}%",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = draft.edgeCaseRatePct.toFloat(),
          onValueChange = { onEdgeCaseRateChange(it.roundToLong()) },
          valueRange = 0f..50f,
          steps = 9,
          colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
          ),
        )
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

      RuleToggleRow("Special Chars & Unicode", "Accents, CJK, quotes, emojis", draft.includeSpecialChars, onToggleSpecialChars)
      RuleToggleRow("Long String Overflows", "Test max VARCHAR length bounds", draft.includeLongStrings, onToggleLongStrings)
      RuleToggleRow("Irregular RFC Emails", "Plus tags, subdomains, quoted IDs", draft.includeIrregularEmails, onToggleIrregularEmails)
      RuleToggleRow("Nullable Boundary Stress", "Inject NULLs on optional columns", draft.includeNullables, onToggleNullables)
      RuleToggleRow("Strict PII Anonymization", "Use .example/.test & 555-01xx pools", draft.anonymizePii, onToggleAnonymizePii)
    }
  }
}

@Composable
private fun RuleToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
      Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun InferredTablesCard(
  tables: List<TableDef>,
  onFieldClick: (Int, Int, FieldDef) -> Unit,
) {
  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Default.TableChart,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
          text = "3. Inferred Relational Schema",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      if (tables.isEmpty()) {
        Text(
          text = "Paste SQL DDL or JSON Schema and tap Parse to inspect inferred field types and foreign keys.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Text(
          text = "Tap any column to customize its synthetic generator rule.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        tables.forEachIndexed { tIdx, table ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = table.name,
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "${table.fields.size} cols • ${table.rowMultiplier}x scale",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              table.fields.forEachIndexed { fIdx, field ->
                val semantic = field.resolvedSemanticType()
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onFieldClick(tIdx, fIdx, field) }
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      Text(
                        text = field.name,
                        style = MonoCodeStyle.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                      if (field.foreignTable.isNotEmpty()) {
                        Icon(
                          Icons.Default.Link,
                          contentDescription = "Foreign Key",
                          tint = MaterialTheme.colorScheme.secondary,
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text = "→ ${field.foreignTable}.${field.foreignColumn}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.secondary,
                        )
                      }
                    }
                    Text(
                      text = "${field.rawType}${if (field.nullable) " • NULLABLE" else " • NOT NULL"}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }

                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (field.foreignTable.isNotEmpty()) {
                      MaterialTheme.colorScheme.secondaryContainer
                    } else {
                      MaterialTheme.colorScheme.primaryContainer
                    },
                  ) {
                    Text(
                      text = semantic.badge,
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = if (field.foreignTable.isNotEmpty()) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                      } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      },
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldRuleEditorDialog(
  field: FieldDef,
  onDismiss: () -> Unit,
  onConfirm: (SemanticType, Boolean, Long) -> Unit,
) {
  var selectedType by remember(field) { mutableStateOf(field.resolvedSemanticType()) }
  var nullable by remember(field) { mutableStateOf(field.nullable) }
  var maxLen by remember(field) { mutableLongStateOf(field.maxLength) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = "Customize \"${field.name}\"",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Select Synthetic Generator Type",
          style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          SemanticType.entries.forEach { type ->
            FilterChip(
              selected = selectedType == type,
              onClick = { selectedType = type },
              label = { Text(type.label, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }
        if (!field.primaryKey) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Allow NULL edge cases", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = nullable, onCheckedChange = { nullable = it })
          }
        }
        OutlinedTextField(
          value = maxLen.toString(),
          onValueChange = { txt ->
            val v = txt.filter { it.isDigit() }.toLongOrNull() ?: 120L
            maxLen = v.coerceIn(1L, 65535L)
          },
          label = { Text("Max Length") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(selectedType, nullable, maxLen) }) {
        Text("Apply Rule")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}
