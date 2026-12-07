package com.example.engine

import com.example.data.model.ExportFormat
import com.example.data.model.FieldDef
import com.example.data.model.GenerationSchema
import com.example.data.model.SemanticType
import com.example.data.model.TableDef
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedWriter
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class GeneratedCell(
  val value: String?,
  val isEdgeCase: Boolean = false,
  val edgeReason: String = "",
)

data class GeneratedTablePreview(
  val tableName: String,
  val plannedRows: Long,
  val columns: List<FieldDef>,
  val rows: List<List<GeneratedCell>>,
  val edgeCaseCount: Int,
  val foreignKeyLinks: Int,
)

data class GeneratedDatasetPreview(
  val schemaName: String,
  val seed: Long,
  val totalPlannedRows: Long,
  val previewEdgeCases: Int,
  val relationalLinksVerified: Int,
  val durationMs: Long,
  val tables: List<GeneratedTablePreview>,
)

object SyntheticDataGenerator {

  private val firstNames = listOf(
    "Aarav", "Elena", "Marcus", "Priya", "Liam", "Sofia", "Kenji", "Nadia",
    "Mateo", "Hannah", "Tariq", "Chloe", "Devon", "Mei", "Lucas", "Amara",
  )

  private val lastNames = listOf(
    "Patel", "Kowalski", "Rivera", "Okafor", "Lindqvist", "Tanaka", "Alvarez",
    "Mercer", "Haddad", "Nguyen", "Svensson", "Moreau", "Kim", "Fischer",
  )

  private val companies = listOf(
    "Northstar Logistics", "Verdant Cloud", "Apex Telemetry", "Bluewater FinTech",
    "Cobalt Foundry", "Harborline Bio", "Meridian Systems", "Lattice Analytics",
  )

  private val cities = listOf(
    "Seattle", "Austin", "Toronto", "Zurich", "Singapore", "Dublin", "Tokyo", "Berlin",
  )

  private val countries = listOf("US", "CA", "GB", "DE", "JP", "SG", "CH", "IE")

  private val jobTitles = listOf(
    "Staff Engineer", "Data Architect", "QA Automation Lead", "Product Manager",
    "Site Reliability Engineer", "Security Analyst", "Platform Lead",
  )

  private val statuses = listOf("ACTIVE", "PENDING", "COMPLETED", "VERIFIED", "ARCHIVED")

  private val specialCharStrings = listOf(
    "José María Ñuñez",
    "O'Connor & Sons (QA)",
    "田中 太郎 • テスト",
    "Müller-Straße №42",
    "Æther-Lab 🚀 [v2.4]",
    "QA'; -- safe-quote",
  )

  private val irregularEmails = listOf(
    "qa+edge.2026@sub.mail.example.co.uk",
    "o.connor+staging@dept-01.example.org",
    "user_99-alpha+tag@sandbox.test",
    "\"ops.team\"@relay.example.net",
  )

  private val safeDomains = listOf("example.com", "example.org", "sandbox.test", "qa.example.net")

  fun generatePreview(
    schema: GenerationSchema,
    previewLimitPerTable: Int = 18,
  ): GeneratedDatasetPreview {
    val startNs = System.nanoTime()
    val orderedTables = SchemaParser.sortTablesTopologically(schema.tables)
    val tableRowCounts = orderedTables.associate { t ->
      t.name to (schema.defaultRowsPerTable * t.rowMultiplier.coerceAtLeast(1L)).coerceAtLeast(1L)
    }
    val tableMap = orderedTables.associateBy { it.name }

    var totalPlanned = 0L
    var totalEdgeCases = 0
    var totalFkLinks = 0
    val previews = mutableListOf<GeneratedTablePreview>()

    for (table in orderedTables) {
      val planned = tableRowCounts[table.name] ?: schema.defaultRowsPerTable
      totalPlanned += planned
      val sampleCount = min(planned, previewLimitPerTable.toLong()).toInt()
      val fkCount = table.fields.count { it.foreignTable.isNotEmpty() }
      totalFkLinks += fkCount

      val rows = ArrayList<List<GeneratedCell>>(sampleCount)
      var tableEdgeCases = 0

      for (rowIdx in 0 until sampleCount) {
        val rowRng = Random(mixSeed(schema.seed, table.name, rowIdx.toLong()))
        val cells = table.fields.map { field ->
          val cell = generateCell(
            schema = schema,
            table = table,
            field = field,
            rowIndex = rowIdx.toLong(),
            rng = rowRng,
            tableRowCounts = tableRowCounts,
            tableMap = tableMap,
          )
          if (cell.isEdgeCase) tableEdgeCases++
          cell
        }
        rows.add(cells)
      }

      totalEdgeCases += tableEdgeCases
      previews.add(
        GeneratedTablePreview(
          tableName = table.name,
          plannedRows = planned,
          columns = table.fields,
          rows = rows,
          edgeCaseCount = tableEdgeCases,
          foreignKeyLinks = fkCount,
        )
      )
    }

    val elapsedMs = max(1L, (System.nanoTime() - startNs) / 1_000_000L)
    return GeneratedDatasetPreview(
      schemaName = schema.name,
      seed = schema.seed,
      totalPlannedRows = totalPlanned,
      previewEdgeCases = totalEdgeCases,
      relationalLinksVerified = totalFkLinks,
      durationMs = elapsedMs,
      tables = previews,
    )
  }

  suspend fun streamExportToWriter(
    schema: GenerationSchema,
    format: ExportFormat,
    writer: BufferedWriter,
    maxExportRowsCap: Long = schema.defaultRowsPerTable,
    onProgress: (writtenRows: Long, totalRows: Long, edgeCases: Long) -> Unit,
  ): Pair<Long, Long> {
    val orderedTables = SchemaParser.sortTablesTopologically(schema.tables)
    val tableRowCounts = orderedTables.associate { t ->
      t.name to (maxExportRowsCap * t.rowMultiplier.coerceAtLeast(1L)).coerceAtLeast(1L)
    }
    val tableMap = orderedTables.associateBy { it.name }
    val totalRows = tableRowCounts.values.sum()
    var writtenRows = 0L
    var edgeCases = 0L

    if (format == ExportFormat.JSON) {
      writer.write("{\n  \"seed\": ${schema.seed},\n  \"schema\": \"${escapeJson(schema.name)}\",\n  \"tables\": {\n")
    } else if (format == ExportFormat.SQL) {
      writer.write("-- DataForge Synthetic Export | Seed: ${schema.seed} | Schema: ${schema.name}\n")
      writer.write("-- Anonymized PII: ${schema.anonymizePii} | Edge-Case Rate: ${schema.edgeCaseRatePct}%\n\n")
    }

    orderedTables.forEachIndexed { tableIdx, table ->
      val rowCount = tableRowCounts[table.name] ?: 1L
      val colList = table.fields.joinToString(", ") { it.name }

      when (format) {
        ExportFormat.SQL -> {
          writer.write("-- Table: ${table.name} ($rowCount rows)\n")
        }
        ExportFormat.JSON -> {
          writer.write("    \"${escapeJson(table.name)}\": [\n")
        }
        ExportFormat.CSV -> {
          writer.write("# TABLE ${table.name}\n")
          writer.write(table.fields.joinToString(",") { it.name } + "\n")
        }
        ExportFormat.PREVIEW -> Unit
      }

      for (i in 0L until rowCount) {
        if (i % 500L == 0L) {
          currentCoroutineContext().ensureActive()
          onProgress(writtenRows, totalRows, edgeCases)
        }
        val rowRng = Random(mixSeed(schema.seed, table.name, i))
        val cells = table.fields.map { field ->
          val cell = generateCell(
            schema = schema,
            table = table,
            field = field,
            rowIndex = i,
            rng = rowRng,
            tableRowCounts = tableRowCounts,
            tableMap = tableMap,
          )
          if (cell.isEdgeCase) edgeCases++
          cell
        }

        when (format) {
          ExportFormat.SQL -> {
            val valuesSql = cells.mapIndexed { idx, cell ->
              formatSqlValue(cell.value, table.fields[idx])
            }.joinToString(", ")
            writer.write("INSERT INTO ${table.name} ($colList) VALUES ($valuesSql);\n")
          }
          ExportFormat.JSON -> {
            val fieldsJson = cells.mapIndexed { idx, cell ->
              val f = table.fields[idx]
              "\"${escapeJson(f.name)}\": ${formatJsonValue(cell.value, f)}"
            }.joinToString(", ")
            val suffix = if (i < rowCount - 1L) "," else ""
            writer.write("      {$fieldsJson}$suffix\n")
          }
          ExportFormat.CSV -> {
            val line = cells.joinToString(",") { cell ->
              val v = cell.value ?: ""
              if (v.contains(',') || v.contains('"') || v.contains('\n')) {
                "\"${v.replace("\"", "\"\"")}\""
              } else {
                v
              }
            }
            writer.write("$line\n")
          }
          ExportFormat.PREVIEW -> Unit
        }
        writtenRows++
      }

      when (format) {
        ExportFormat.SQL -> writer.write("\n")
        ExportFormat.JSON -> {
          val comma = if (tableIdx < orderedTables.lastIndex) "," else ""
          writer.write("    }$comma\n")
        }
        ExportFormat.CSV -> writer.write("\n")
        ExportFormat.PREVIEW -> Unit
      }
    }

    if (format == ExportFormat.JSON) {
      writer.write("  }\n}\n")
    }
    writer.flush()
    onProgress(writtenRows, totalRows, edgeCases)
    return writtenRows to edgeCases
  }

  fun buildSampleSnippet(preview: GeneratedDatasetPreview, format: ExportFormat): String {
    val sb = StringBuilder()
    when (format) {
      ExportFormat.SQL -> {
        sb.append("-- DataForge Seed=${preview.seed} | Preview\n")
        preview.tables.forEach { t ->
          val cols = t.columns.joinToString(", ") { it.name }
          t.rows.take(4).forEach { row ->
            val vals = row.mapIndexed { idx, c -> formatSqlValue(c.value, t.columns[idx]) }.joinToString(", ")
            sb.append("INSERT INTO ${t.tableName} ($cols) VALUES ($vals);\n")
          }
          sb.append("\n")
        }
      }
      ExportFormat.JSON -> {
        sb.append("{\n")
        preview.tables.forEachIndexed { tIdx, t ->
          sb.append("  \"${t.tableName}\": [\n")
          val sampleRows = t.rows.take(3)
          sampleRows.forEachIndexed { rIdx, row ->
            val obj = row.mapIndexed { idx, c ->
              "\"${t.columns[idx].name}\": ${formatJsonValue(c.value, t.columns[idx])}"
            }.joinToString(", ")
            sb.append("    {$obj}${if (rIdx < sampleRows.lastIndex) "," else ""}\n")
          }
          sb.append("  ]${if (tIdx < preview.tables.lastIndex) "," else ""}\n")
        }
        sb.append("}")
      }
      else -> {
        preview.tables.forEach { t ->
          sb.append("# ${t.tableName} (${t.plannedRows} planned)\n")
          sb.append(t.columns.joinToString(",") { it.name }).append("\n")
          t.rows.take(4).forEach { row ->
            sb.append(row.joinToString(",") { it.value ?: "NULL" }).append("\n")
          }
          sb.append("\n")
        }
      }
    }
    return sb.toString().trim()
  }

  private fun generateCell(
    schema: GenerationSchema,
    table: TableDef,
    field: FieldDef,
    rowIndex: Long,
    rng: Random,
    tableRowCounts: Map<String, Long>,
    tableMap: Map<String, TableDef>,
  ): GeneratedCell {
    val semantic = field.resolvedSemanticType()

    // 1. Primary Keys & Foreign Keys always preserve relational integrity
    if (semantic == SemanticType.PRIMARY_KEY_INT || (field.primaryKey && !field.rawType.contains("UUID"))) {
      return GeneratedCell(value = (rowIndex + 1L).toString())
    }
    if (semantic == SemanticType.UUID || (field.primaryKey && field.rawType.contains("UUID"))) {
      return GeneratedCell(value = deterministicUuid(schema.seed, table.name, rowIndex))
    }
    if (semantic == SemanticType.FOREIGN_KEY && field.foreignTable.isNotEmpty()) {
      val parentCount = tableRowCounts[field.foreignTable] ?: schema.defaultRowsPerTable
      val parentIndex = if (parentCount <= 1L) 0L else rng.nextLong(parentCount)
      val parentTable = tableMap[field.foreignTable]
      val parentField = parentTable?.fields?.firstOrNull { it.name == field.foreignColumn }
        ?: parentTable?.fields?.firstOrNull { it.primaryKey }
      val usesUuid = parentField?.resolvedSemanticType() == SemanticType.UUID ||
        (parentField?.rawType?.contains("UUID") == true)
      val fkVal = if (usesUuid) {
        deterministicUuid(schema.seed, field.foreignTable, parentIndex)
      } else {
        (parentIndex + 1L).toString()
      }
      return GeneratedCell(value = fkVal)
    }

    // 2. Controlled Edge-Case Injection
    val triggerEdge = rng.nextInt(100) < schema.edgeCaseRatePct.toInt()
    if (triggerEdge && schema.includeNullables && field.nullable && rng.nextInt(4) == 0) {
      return GeneratedCell(value = null, isEdgeCase = true, edgeReason = "Nullable boundary")
    }

    val maxLen = field.maxLength.toInt().coerceIn(4, 256)

    return when (semantic) {
      SemanticType.EMAIL -> {
        if (triggerEdge && schema.includeIrregularEmails) {
          val irregular = irregularEmails[rng.nextInt(irregularEmails.size)]
          GeneratedCell(irregular.take(maxLen), isEdgeCase = true, edgeReason = "Irregular RFC email")
        } else {
          val f = firstNames[rng.nextInt(firstNames.size)].lowercase()
          val l = lastNames[rng.nextInt(lastNames.size)].lowercase()
          val domain = if (schema.anonymizePii) safeDomains[rng.nextInt(safeDomains.size)] else "example.com"
          GeneratedCell("$f.$l${rowIndex + 1}@$domain".take(maxLen))
        }
      }
      SemanticType.FULL_NAME -> {
        if (triggerEdge && schema.includeSpecialChars) {
          GeneratedCell(specialCharStrings[rng.nextInt(3)].take(maxLen), isEdgeCase = true, edgeReason = "Unicode / diacritics")
        } else {
          GeneratedCell("${firstNames[rng.nextInt(firstNames.size)]} ${lastNames[rng.nextInt(lastNames.size)]}".take(maxLen))
        }
      }
      SemanticType.FIRST_NAME -> GeneratedCell(firstNames[rng.nextInt(firstNames.size)].take(maxLen))
      SemanticType.LAST_NAME -> GeneratedCell(lastNames[rng.nextInt(lastNames.size)].take(maxLen))
      SemanticType.USERNAME -> {
        if (triggerEdge && schema.includeSpecialChars) {
          GeneratedCell("qa_user.99-ö${rowIndex % 100}".take(maxLen), isEdgeCase = true, edgeReason = "Special symbol handle")
        } else {
          GeneratedCell("${firstNames[rng.nextInt(firstNames.size)].lowercase()}_${rowIndex + 100}".take(maxLen))
        }
      }
      SemanticType.PHONE -> GeneratedCell("+1-555-01${(10 + rng.nextInt(89))}-${1000 + rng.nextInt(8999)}")
      SemanticType.ADDRESS -> {
        if (triggerEdge && schema.includeLongStrings) {
          val overflow = "${100 + rng.nextInt(9000)} ${lastNames[rng.nextInt(lastNames.size)]} Boulevard, Building Suite ${rowIndex + 10}, Logistics Industrial Park North".padEnd(min(maxLen, 140), 'X')
          GeneratedCell(overflow.take(maxLen), isEdgeCase = true, edgeReason = "Max-length boundary")
        } else {
          GeneratedCell("${100 + rng.nextInt(8900)} Oakwood Ave".take(maxLen))
        }
      }
      SemanticType.CITY -> GeneratedCell(cities[rng.nextInt(cities.size)])
      SemanticType.COUNTRY -> GeneratedCell(countries[rng.nextInt(countries.size)].take(maxLen))
      SemanticType.POSTAL_CODE -> GeneratedCell((10000 + rng.nextInt(89999)).toString())
      SemanticType.COMPANY -> {
        if (triggerEdge && schema.includeSpecialChars) {
          GeneratedCell(specialCharStrings[1].take(maxLen), isEdgeCase = true, edgeReason = "Ampersand & quote escape")
        } else {
          GeneratedCell(companies[rng.nextInt(companies.size)].take(maxLen))
        }
      }
      SemanticType.JOB_TITLE -> GeneratedCell(jobTitles[rng.nextInt(jobTitles.size)].take(maxLen))
      SemanticType.URL -> GeneratedCell("https://api.${safeDomains[rng.nextInt(safeDomains.size)]}/v2/items/${rowIndex + 1}")
      SemanticType.IP_ADDRESS -> GeneratedCell("198.51.100.${1 + rng.nextInt(253)}")
      SemanticType.CURRENCY_AMOUNT -> {
        val cents = if (triggerEdge) 999999 else (500 + rng.nextInt(45000))
        GeneratedCell(String.format(Locale.US, "%.2f", cents / 100.0))
      }
      SemanticType.INTEGER -> {
        val num = if (triggerEdge) Int.MAX_VALUE / 100 else rng.nextInt(1, 500)
        GeneratedCell(num.toString())
      }
      SemanticType.PERCENTAGE -> GeneratedCell(rng.nextInt(0, 101).toString())
      SemanticType.BOOLEAN -> GeneratedCell((rng.nextInt(10) > 2).toString())
      SemanticType.TIMESTAMP_ISO -> {
        val day = 1 + rng.nextInt(28)
        val hr = rng.nextInt(24)
        val min = rng.nextInt(60)
        GeneratedCell(String.format(Locale.US, "2026-11-%02dT%02d:%02d:00Z", day, hr, min))
      }
      SemanticType.DATE_ONLY -> {
        val month = 1 + rng.nextInt(12)
        val day = 1 + rng.nextInt(28)
        GeneratedCell(String.format(Locale.US, "2026-%02d-%02d", month, day))
      }
      SemanticType.ENUM_CHOICE -> GeneratedCell(statuses[rng.nextInt(statuses.size)].take(maxLen))
      SemanticType.JSON_PAYLOAD -> GeneratedCell("{\"trace\":\"df_${rowIndex + 1}\",\"synthetic\":true}")
      SemanticType.PARAGRAPH -> {
        if (triggerEdge && schema.includeLongStrings) {
          val base = "Boundary payload test: ${specialCharStrings[rng.nextInt(specialCharStrings.size)]} — "
          val repeated = base.repeat(4).take(min(maxLen, 180))
          GeneratedCell(repeated, isEdgeCase = true, edgeReason = "Overflow + Unicode")
        } else {
          GeneratedCell("Synthetic test note #${rowIndex + 1} for ${table.name}.")
        }
      }
      SemanticType.SHORT_TEXT, SemanticType.PRIMARY_KEY_INT, SemanticType.UUID, SemanticType.FOREIGN_KEY -> {
        if (triggerEdge && schema.includeSpecialChars) {
          GeneratedCell(specialCharStrings[rng.nextInt(specialCharStrings.size)].take(maxLen), isEdgeCase = true, edgeReason = "Special characters")
        } else if (triggerEdge && schema.includeLongStrings) {
          GeneratedCell("STR_${rowIndex}_".padEnd(min(maxLen, 64), 'Z').take(maxLen), isEdgeCase = true, edgeReason = "Length overflow")
        } else {
          GeneratedCell("${field.name.take(8)}_${rowIndex + 1001}".take(maxLen))
        }
      }
    }
  }

  private fun deterministicUuid(seed: Long, tableName: String, index: Long): String {
    val key = "$seed:$tableName:$index"
    return UUID.nameUUIDFromBytes(key.toByteArray()).toString()
  }

  private fun mixSeed(seed: Long, tableName: String, rowIndex: Long): Long {
    var h = seed * 6364136223846793005L + 1442695040888963407L
    for (c in tableName) {
      h = h * 31L + c.code
    }
    return h xor (rowIndex * -7046029254386353131L)
  }

  private fun formatSqlValue(value: String?, field: FieldDef): String {
    if (value == null) return "NULL"
    val semantic = field.resolvedSemanticType()
    return when {
      semantic == SemanticType.PRIMARY_KEY_INT ||
        semantic == SemanticType.INTEGER ||
        semantic == SemanticType.CURRENCY_AMOUNT ||
        semantic == SemanticType.PERCENTAGE ||
        semantic == SemanticType.BOOLEAN ||
        (semantic == SemanticType.FOREIGN_KEY && value.all { it.isDigit() }) -> value
      else -> "'${value.replace("'", "''")}'"
    }
  }

  private fun formatJsonValue(value: String?, field: FieldDef): String {
    if (value == null) return "null"
    val semantic = field.resolvedSemanticType()
    return when {
      semantic == SemanticType.PRIMARY_KEY_INT ||
        semantic == SemanticType.INTEGER ||
        semantic == SemanticType.CURRENCY_AMOUNT ||
        semantic == SemanticType.PERCENTAGE ||
        semantic == SemanticType.BOOLEAN ||
        (semantic == SemanticType.FOREIGN_KEY && value.all { it.isDigit() }) -> value
      semantic == SemanticType.JSON_PAYLOAD -> value
      else -> "\"${escapeJson(value)}\""
    }
  }

  private fun escapeJson(s: String): String {
    return s.replace("\\", "\\\\")
      .replace("\"", "\\\"")
      .replace("\n", "\\n")
      .replace("\r", "\\r")
      .replace("\t", "\\t")
  }
}
