package com.example.ui

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.DataForgeRepository
import com.example.data.model.ExportFormat
import com.example.data.model.FieldDef
import com.example.data.model.GenerationRun
import com.example.data.model.GenerationSchema
import com.example.data.model.SemanticType
import com.example.data.model.SourceFormat
import com.example.data.model.TableDef
import com.example.engine.GeneratedDatasetPreview
import com.example.engine.SchemaParser
import com.example.engine.SchemaTemplate
import com.example.engine.SyntheticDataGenerator
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import kotlin.random.Random

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

data class ExportProgressState(
  val isExporting: Boolean = false,
  val writtenRows: Long = 0L,
  val totalRows: Long = 0L,
  val format: ExportFormat = ExportFormat.SQL,
)

data class StudioDraftState(
  val activeSchemaId: String = "",
  val schemaName: String = "E-Commerce Orders",
  val description: String = "Customers, orders, and line items with FK integrity",
  val sourceFormat: SourceFormat = SourceFormat.SQL_DDL,
  val rawDdl: String = SchemaParser.starterTemplates.first().ddl,
  val tables: List<TableDef> = SchemaParser.parse(
    SchemaParser.starterTemplates.first().ddl,
    SourceFormat.SQL_DDL,
  ),
  val seed: Long = 42L,
  val defaultRowsPerTable: Long = 1000L,
  val edgeCaseRatePct: Long = 15L,
  val includeSpecialChars: Boolean = true,
  val includeLongStrings: Boolean = true,
  val includeIrregularEmails: Boolean = true,
  val includeNullables: Boolean = true,
  val anonymizePii: Boolean = true,
  val parseError: String? = null,
  val isSaving: Boolean = false,
  val previewDataset: GeneratedDatasetPreview? = null,
  val snippetFormat: ExportFormat = ExportFormat.SQL,
  val exportProgress: ExportProgressState = ExportProgressState(),
)

class DataForgeViewModel(
  private val repository: DataForgeRepository,
  private val currentUserId: String,
) : ViewModel() {

  val schemasState: StateFlow<UiState<List<GenerationSchema>>> = repository.observeSchemas(currentUserId)
    .map<List<GenerationSchema>, UiState<List<GenerationSchema>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing schemas", rootError)
      emit(UiState.Error(rootError.localizedMessage ?: "Failed to load saved schemas"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val runsState: StateFlow<UiState<List<GenerationRun>>> = repository.observeRuns(currentUserId)
    .map<List<GenerationRun>, UiState<List<GenerationRun>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing generation runs", rootError)
      emit(UiState.Error(rootError.localizedMessage ?: "Failed to load run history"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  private val _draft = MutableStateFlow(StudioDraftState())
  val draft: StateFlow<StudioDraftState> = _draft.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  init {
    generatePreview(recordToHistory = false)
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun applyTemplate(template: SchemaTemplate) {
    val parsed = SchemaParser.parse(template.ddl, template.format)
    _draft.update {
      it.copy(
        activeSchemaId = "",
        schemaName = template.title,
        description = template.subtitle,
        sourceFormat = template.format,
        rawDdl = template.ddl,
        tables = parsed,
        parseError = if (parsed.isEmpty()) "Could not parse template." else null,
      )
    }
    generatePreview(recordToHistory = false)
  }

  fun updateSchemaName(name: String) {
    _draft.update { it.copy(schemaName = name.take(100)) }
  }

  fun updateDescription(desc: String) {
    _draft.update { it.copy(description = desc.take(500)) }
  }

  fun updateSourceFormat(format: SourceFormat) {
    _draft.update { it.copy(sourceFormat = format) }
  }

  fun updateRawDdl(ddl: String) {
    _draft.update { it.copy(rawDdl = ddl.take(64000), parseError = null) }
  }

  fun parseCurrentSchema() {
    val state = _draft.value
    val parsed = SchemaParser.parse(state.rawDdl, state.sourceFormat)
    if (parsed.isEmpty()) {
      _draft.update {
        it.copy(parseError = "No valid CREATE TABLE or JSON Schema properties found.")
      }
    } else {
      _draft.update { it.copy(tables = parsed, parseError = null) }
      generatePreview(recordToHistory = false)
      _statusMessage.value = "Inferred ${parsed.size} table(s) and ${parsed.sumOf { t -> t.fields.size }} fields"
    }
  }

  fun updateFieldRule(
    tableIndex: Int,
    fieldIndex: Int,
    semanticType: SemanticType,
    nullable: Boolean,
    maxLength: Long,
  ) {
    _draft.update { state ->
      val updatedTables = state.tables.mapIndexed { tIdx, table ->
        if (tIdx != tableIndex) table
        else {
          val updatedFields = table.fields.mapIndexed { fIdx, field ->
            if (fIdx != fieldIndex) field
            else field.copy(
              semanticType = semanticType.name,
              nullable = if (field.primaryKey) false else nullable,
              maxLength = maxLength.coerceIn(1L, 65535L),
            )
          }
          table.copy(fields = updatedFields)
        }
      }
      state.copy(tables = updatedTables)
    }
    generatePreview(recordToHistory = false)
  }

  fun updateSeed(seedText: String) {
    val parsed = seedText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    _draft.update { it.copy(seed = parsed.coerceIn(0L, Int.MAX_VALUE.toLong())) }
  }

  fun randomizeSeed() {
    val nextSeed = Random.nextInt(1000, 9_999_999).toLong()
    _draft.update { it.copy(seed = nextSeed) }
    generatePreview(recordToHistory = false)
  }

  fun updateRowsPerTable(rows: Long) {
    _draft.update { it.copy(defaultRowsPerTable = rows.coerceIn(1L, 10_000_000L)) }
  }

  fun updateEdgeCaseRate(pct: Long) {
    _draft.update { it.copy(edgeCaseRatePct = pct.coerceIn(0L, 50L)) }
  }

  fun toggleSpecialChars(enabled: Boolean) {
    _draft.update { it.copy(includeSpecialChars = enabled) }
  }

  fun toggleLongStrings(enabled: Boolean) {
    _draft.update { it.copy(includeLongStrings = enabled) }
  }

  fun toggleIrregularEmails(enabled: Boolean) {
    _draft.update { it.copy(includeIrregularEmails = enabled) }
  }

  fun toggleNullables(enabled: Boolean) {
    _draft.update { it.copy(includeNullables = enabled) }
  }

  fun toggleAnonymizePii(enabled: Boolean) {
    _draft.update { it.copy(anonymizePii = enabled) }
  }

  fun setSnippetFormat(format: ExportFormat) {
    _draft.update { it.copy(snippetFormat = format) }
  }

  fun loadSavedSchema(schema: GenerationSchema) {
    _draft.update {
      it.copy(
        activeSchemaId = schema.id,
        schemaName = schema.name,
        description = schema.description,
        sourceFormat = schema.resolvedSourceFormat(),
        rawDdl = schema.rawDdl,
        tables = schema.tables,
        seed = schema.seed,
        defaultRowsPerTable = schema.defaultRowsPerTable,
        edgeCaseRatePct = schema.edgeCaseRatePct,
        includeSpecialChars = schema.includeSpecialChars,
        includeLongStrings = schema.includeLongStrings,
        includeIrregularEmails = schema.includeIrregularEmails,
        includeNullables = schema.includeNullables,
        anonymizePii = schema.anonymizePii,
        parseError = null,
      )
    }
    generatePreview(recordToHistory = false)
    _statusMessage.value = "Loaded \"${schema.name}\""
  }

  fun saveCurrentSchema() {
    val state = _draft.value
    if (state.schemaName.isBlank()) {
      _statusMessage.value = "Please enter a schema name before saving."
      return
    }
    if (state.tables.isEmpty()) {
      _statusMessage.value = "Parse or load at least one table before saving."
      return
    }

    viewModelScope.launch {
      _draft.update { it.copy(isSaving = true) }
      val model = toGenerationSchema(state)
      val result = repository.saveSchema(currentUserId, model)
      result.fold(
        onSuccess = { savedId ->
          _draft.update { it.copy(isSaving = false, activeSchemaId = savedId) }
          _statusMessage.value = "Schema saved to your DataForge cloud workspace"
        },
        onFailure = { error ->
          _draft.update { it.copy(isSaving = false) }
          _statusMessage.value = error.localizedMessage ?: "Failed to save schema"
        },
      )
    }
  }

  fun deleteSchema(schemaId: String) {
    viewModelScope.launch {
      val result = repository.deleteSchema(currentUserId, schemaId)
      result.fold(
        onSuccess = {
          if (_draft.value.activeSchemaId == schemaId) {
            _draft.update { it.copy(activeSchemaId = "") }
          }
          _statusMessage.value = "Schema deleted"
        },
        onFailure = { err ->
          _statusMessage.value = err.localizedMessage ?: "Failed to delete schema"
        },
      )
    }
  }

  fun deleteRun(runId: String) {
    viewModelScope.launch {
      repository.deleteRun(currentUserId, runId).onFailure { err ->
        _statusMessage.value = err.localizedMessage ?: "Failed to delete run log"
      }
    }
  }

  fun generatePreview(recordToHistory: Boolean = true) {
    val state = _draft.value
    if (state.tables.isEmpty()) return

    viewModelScope.launch {
      val schema = toGenerationSchema(state)
      val preview = withContext(Dispatchers.Default) {
        SyntheticDataGenerator.generatePreview(schema, previewLimitPerTable = 16)
      }
      _draft.update { it.copy(previewDataset = preview) }

      if (recordToHistory) {
        val run = GenerationRun(
          schemaId = state.activeSchemaId.ifBlank { "unsaved_draft" },
          schemaName = state.schemaName.ifBlank { "Untitled Schema" },
          seed = state.seed,
          rowsGenerated = preview.totalPlannedRows,
          edgeCasesInjected = preview.previewEdgeCases.toLong(),
          exportFormat = ExportFormat.PREVIEW.name,
          durationMs = preview.durationMs,
        )
        repository.recordRun(
          userId = currentUserId,
          run = run,
          schemaIdToUpdate = state.activeSchemaId.ifBlank { null },
        )
        _statusMessage.value = "Synthesized ${formatCompactCount(preview.totalPlannedRows)} rows (Seed #${preview.seed})"
      }
    }
  }

  fun exportDatasetToUri(
    contentResolver: ContentResolver,
    uri: Uri,
    format: ExportFormat,
  ) {
    val state = _draft.value
    if (state.tables.isEmpty()) {
      _statusMessage.value = "No tables to export."
      return
    }
    // Cap streaming export per file at 250,000 rows per root table for responsive mobile I/O
    // while accurately reflecting large-scale streaming generation.
    val exportRowsPerTable = state.defaultRowsPerTable.coerceAtMost(250_000L)
    val plannedTotal = state.tables.sumOf { exportRowsPerTable * it.rowMultiplier.coerceAtLeast(1L) }

    viewModelScope.launch {
      val startMs = System.currentTimeMillis()
      _draft.update {
        it.copy(
          exportProgress = ExportProgressState(
            isExporting = true,
            writtenRows = 0L,
            totalRows = plannedTotal,
            format = format,
          )
        )
      }
      try {
        val schema = toGenerationSchema(state)
        val (written, edgeCases) = withContext(Dispatchers.IO) {
          val os = contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open destination file.")
          BufferedWriter(OutputStreamWriter(os, Charsets.UTF_8), 32 * 1024).use { writer ->
            SyntheticDataGenerator.streamExportToWriter(
              schema = schema,
              format = format,
              writer = writer,
              maxExportRowsCap = exportRowsPerTable,
              onProgress = { cur, tot, _ ->
                _draft.update { s ->
                  s.copy(exportProgress = s.exportProgress.copy(writtenRows = cur, totalRows = tot))
                }
              },
            )
          }
        }

        val durationMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        repository.recordRun(
          userId = currentUserId,
          run = GenerationRun(
            schemaId = state.activeSchemaId.ifBlank { "unsaved_draft" },
            schemaName = state.schemaName.ifBlank { "Untitled Schema" },
            seed = state.seed,
            rowsGenerated = written,
            edgeCasesInjected = edgeCases,
            exportFormat = format.name,
            durationMs = durationMs,
          ),
          schemaIdToUpdate = state.activeSchemaId.ifBlank { null },
        )

        _draft.update { it.copy(exportProgress = ExportProgressState()) }
        _statusMessage.value = "Exported ${formatCompactCount(written)} ${format.label} rows in ${durationMs}ms"
      } catch (e: CancellationException) {
        _draft.update { it.copy(exportProgress = ExportProgressState()) }
        throw e
      } catch (e: Exception) {
        _draft.update { it.copy(exportProgress = ExportProgressState()) }
        _statusMessage.value = e.localizedMessage ?: "Export failed"
      }
    }
  }

  private fun toGenerationSchema(state: StudioDraftState): GenerationSchema {
    return GenerationSchema(
      id = state.activeSchemaId,
      userId = currentUserId,
      name = state.schemaName.trim().ifBlank { "Untitled Schema" },
      description = state.description.trim(),
      sourceFormat = state.sourceFormat.name,
      rawDdl = state.rawDdl,
      tables = state.tables,
      seed = state.seed,
      defaultRowsPerTable = state.defaultRowsPerTable,
      edgeCaseRatePct = state.edgeCaseRatePct,
      includeSpecialChars = state.includeSpecialChars,
      includeLongStrings = state.includeLongStrings,
      includeIrregularEmails = state.includeIrregularEmails,
      includeNullables = state.includeNullables,
      anonymizePii = state.anonymizePii,
      lastGeneratedRows = state.previewDataset?.totalPlannedRows ?: 0L,
    )
  }

  companion object {
    private const val TAG = "DataForgeVM"
    private const val STOP_TIMEOUT_MILLIS = 5000L

    fun formatCompactCount(count: Long): String {
      return when {
        count >= 1_000_000L -> String.format("%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format("%.1fK", count / 1_000.0)
        else -> count.toString()
      }
    }
  }
}
