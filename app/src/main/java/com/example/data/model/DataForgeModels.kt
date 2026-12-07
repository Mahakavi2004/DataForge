package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SemanticType(
  val label: String,
  val badge: String,
  val description: String,
) {
  PRIMARY_KEY_INT("Auto Increment ID", "PK", "Sequential integer primary key"),
  UUID("UUID v4", "UUID", "Universally unique 128-bit identifier"),
  FOREIGN_KEY("Foreign Key", "FK", "References parent table key for relational integrity"),
  FULL_NAME("Full Name", "NAME", "Synthetic anonymized person name"),
  FIRST_NAME("First Name", "FIRST", "Synthetic given name"),
  LAST_NAME("Last Name", "LAST", "Synthetic surname"),
  USERNAME("Username", "USER", "Handle with optional edge-case symbols"),
  EMAIL("Email Address", "EMAIL", "Synthetic .example/.test email with RFC edge cases"),
  PHONE("Phone Number", "PHONE", "Synthetic 555-01xx E.164/formatted number"),
  ADDRESS("Street Address", "ADDR", "Synthetic street address"),
  CITY("City", "CITY", "Global city name"),
  COUNTRY("Country Code", "ISO", "ISO 3166-1 alpha-2 country code"),
  POSTAL_CODE("Postal Code", "ZIP", "Regional postal or ZIP code"),
  COMPANY("Company Name", "ORG", "Synthetic organization name"),
  JOB_TITLE("Job Title", "ROLE", "Role or title"),
  URL("URL", "URL", "Synthetic HTTPS URL"),
  IP_ADDRESS("IPv4 / IPv6", "IP", "RFC 5737 TEST-NET IP address"),
  CURRENCY_AMOUNT("Currency Decimal", "MONEY", "Monetary amount with 2 decimal places"),
  INTEGER("Integer", "INT", "Bounded integer value"),
  PERCENTAGE("Percentage", "PCT", "Numeric value from 0 to 100"),
  BOOLEAN("Boolean", "BOOL", "True/false flag"),
  TIMESTAMP_ISO("Timestamp", "TS", "ISO-8601 UTC timestamp"),
  DATE_ONLY("Date", "DATE", "YYYY-MM-DD calendar date"),
  SHORT_TEXT("Short String", "TEXT", "Short varchar text with boundary testing"),
  PARAGRAPH("Long Text", "LOB", "Multi-sentence text with Unicode stress"),
  ENUM_CHOICE("Status / Enum", "ENUM", "Domain status value"),
  JSON_PAYLOAD("JSON Metadata", "JSON", "Structured JSON metadata object");

  companion object {
    fun safeValueOf(raw: String?): SemanticType {
      return entries.firstOrNull { it.name == raw } ?: SHORT_TEXT
    }
  }
}

enum class SourceFormat(val label: String) {
  SQL_DDL("SQL DDL"),
  JSON_SCHEMA("JSON Schema"),
  CUSTOM("Custom Builder");

  companion object {
    fun safeValueOf(raw: String?): SourceFormat {
      return entries.firstOrNull { it.name == raw } ?: SQL_DDL
    }
  }
}

enum class ExportFormat(
  val label: String,
  val extension: String,
  val mimeType: String,
) {
  SQL("SQL Inserts", "sql", "application/sql"),
  JSON("JSON Dataset", "json", "application/json"),
  CSV("CSV Table Bundle", "csv", "text/csv"),
  PREVIEW("In-App Preview", "txt", "text/plain");

  companion object {
    fun safeValueOf(raw: String?): ExportFormat {
      return entries.firstOrNull { it.name == raw } ?: SQL
    }
  }
}

@Keep
@IgnoreExtraProperties
data class FieldDef(
  val name: String = "",
  val rawType: String = "VARCHAR(120)",
  val semanticType: String = SemanticType.SHORT_TEXT.name,
  val primaryKey: Boolean = false,
  val nullable: Boolean = false,
  val maxLength: Long = 120L,
  val foreignTable: String = "",
  val foreignColumn: String = "",
) {
  fun resolvedSemanticType(): SemanticType = SemanticType.safeValueOf(semanticType)

  fun toMap(): Map<String, Any> {
    return mapOf(
      "name" to name.take(100),
      "rawType" to rawType.take(64),
      "semanticType" to semanticType,
      "primaryKey" to primaryKey,
      "nullable" to nullable,
      "maxLength" to maxLength.coerceIn(1L, 65535L),
      "foreignTable" to foreignTable.take(100),
      "foreignColumn" to foreignColumn.take(100),
    )
  }
}

@Keep
@IgnoreExtraProperties
data class TableDef(
  val name: String = "",
  val rowMultiplier: Long = 1L,
  val fields: List<FieldDef> = emptyList(),
) {
  fun toMap(): Map<String, Any> {
    return mapOf(
      "name" to name.take(100),
      "rowMultiplier" to rowMultiplier.coerceIn(1L, 100L),
      "fields" to fields.map { it.toMap() },
    )
  }
}

@Keep
@IgnoreExtraProperties
data class GenerationSchema(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val description: String = "",
  val sourceFormat: String = SourceFormat.SQL_DDL.name,
  val rawDdl: String = "",
  val tables: List<TableDef> = emptyList(),
  val seed: Long = 42L,
  val defaultRowsPerTable: Long = 1000L,
  val edgeCaseRatePct: Long = 15L,
  val includeSpecialChars: Boolean = true,
  val includeLongStrings: Boolean = true,
  val includeIrregularEmails: Boolean = true,
  val includeNullables: Boolean = true,
  val anonymizePii: Boolean = true,
  val lastGeneratedRows: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedSourceFormat(): SourceFormat = SourceFormat.safeValueOf(sourceFormat)

  fun toCreateMap(uid: String): Map<String, Any> {
    val map = mutableMapOf<String, Any>(
      "userId" to uid,
      "name" to name.trim().take(100),
      "sourceFormat" to resolvedSourceFormat().name,
      "rawDdl" to rawDdl.take(64000),
      "tables" to tables.take(20).map { it.toMap() },
      "seed" to seed.coerceIn(0L, Int.MAX_VALUE.toLong()),
      "defaultRowsPerTable" to defaultRowsPerTable.coerceIn(1L, 10_000_000L),
      "edgeCaseRatePct" to edgeCaseRatePct.coerceIn(0L, 50L),
      "includeSpecialChars" to includeSpecialChars,
      "includeLongStrings" to includeLongStrings,
      "includeIrregularEmails" to includeIrregularEmails,
      "includeNullables" to includeNullables,
      "anonymizePii" to anonymizePii,
      "lastGeneratedRows" to lastGeneratedRows.coerceIn(0L, 100_000_000L),
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    val cleanDesc = description.trim().take(500)
    if (cleanDesc.isNotEmpty()) {
      map["description"] = cleanDesc
    }
    return map
  }

  fun toUpdateMap(): Map<String, Any> {
    val map = mutableMapOf<String, Any>(
      "name" to name.trim().take(100),
      "description" to description.trim().take(500),
      "sourceFormat" to resolvedSourceFormat().name,
      "rawDdl" to rawDdl.take(64000),
      "tables" to tables.take(20).map { it.toMap() },
      "seed" to seed.coerceIn(0L, Int.MAX_VALUE.toLong()),
      "defaultRowsPerTable" to defaultRowsPerTable.coerceIn(1L, 10_000_000L),
      "edgeCaseRatePct" to edgeCaseRatePct.coerceIn(0L, 50L),
      "includeSpecialChars" to includeSpecialChars,
      "includeLongStrings" to includeLongStrings,
      "includeIrregularEmails" to includeIrregularEmails,
      "includeNullables" to includeNullables,
      "anonymizePii" to anonymizePii,
      "lastGeneratedRows" to lastGeneratedRows.coerceIn(0L, 100_000_000L),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    return map
  }
}

@Keep
@IgnoreExtraProperties
data class GenerationRun(
  @DocumentId val id: String = "",
  val userId: String = "",
  val schemaId: String = "",
  val schemaName: String = "",
  val seed: Long = 42L,
  val rowsGenerated: Long = 0L,
  val edgeCasesInjected: Long = 0L,
  val exportFormat: String = ExportFormat.PREVIEW.name,
  val durationMs: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
) {
  fun resolvedExportFormat(): ExportFormat = ExportFormat.safeValueOf(exportFormat)

  fun toCreateMap(uid: String): Map<String, Any> {
    return mapOf(
      "userId" to uid,
      "schemaId" to schemaId.take(128),
      "schemaName" to schemaName.trim().ifEmpty { "Untitled Schema" }.take(100),
      "seed" to seed.coerceIn(0L, Int.MAX_VALUE.toLong()),
      "rowsGenerated" to rowsGenerated.coerceIn(1L, 100_000_000L),
      "edgeCasesInjected" to edgeCasesInjected.coerceIn(0L, 100_000_000L),
      "exportFormat" to resolvedExportFormat().name,
      "durationMs" to durationMs.coerceIn(0L, 3_600_000L),
      "createdAt" to FieldValue.serverTimestamp(),
    )
  }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  val photoUrl: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)
