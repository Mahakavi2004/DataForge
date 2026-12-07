package com.example.engine

import com.example.data.model.FieldDef
import com.example.data.model.SemanticType
import com.example.data.model.SourceFormat
import com.example.data.model.TableDef
import org.json.JSONObject

data class SchemaTemplate(
  val id: String,
  val title: String,
  val subtitle: String,
  val format: SourceFormat,
  val ddl: String,
)

object SchemaParser {

  val starterTemplates: List<SchemaTemplate> = listOf(
    SchemaTemplate(
      id = "ecommerce",
      title = "E-Commerce Orders",
      subtitle = "3 tables • FK customer & order integrity",
      format = SourceFormat.SQL_DDL,
      ddl = """
CREATE TABLE customers (
  customer_id INT PRIMARY KEY,
  full_name VARCHAR(80) NOT NULL,
  email VARCHAR(120) NOT NULL,
  phone VARCHAR(24),
  shipping_address VARCHAR(180),
  country_code VARCHAR(4) NOT NULL,
  is_verified BOOLEAN NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE orders (
  order_id UUID PRIMARY KEY,
  customer_id INT NOT NULL REFERENCES customers(customer_id),
  order_total DECIMAL(10,2) NOT NULL,
  status VARCHAR(24) NOT NULL,
  promo_code VARCHAR(32),
  ordered_at TIMESTAMP NOT NULL
);

CREATE TABLE order_items (
  item_id INT PRIMARY KEY,
  order_id UUID NOT NULL,
  sku_title VARCHAR(100) NOT NULL,
  quantity INT NOT NULL,
  unit_price DECIMAL(10,2) NOT NULL,
  notes VARCHAR(255),
  FOREIGN KEY (order_id) REFERENCES orders(order_id)
);
      """.trimIndent(),
    ),
    SchemaTemplate(
      id = "saas_auth",
      title = "SaaS Multi-Tenant",
      subtitle = "3 tables • Orgs, users & API tokens",
      format = SourceFormat.SQL_DDL,
      ddl = """
CREATE TABLE organizations (
  org_id UUID PRIMARY KEY,
  company_name VARCHAR(90) NOT NULL,
  domain_url VARCHAR(120) NOT NULL,
  plan_status VARCHAR(20) NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE TABLE users (
  user_id UUID PRIMARY KEY,
  org_id UUID NOT NULL REFERENCES organizations(org_id),
  username VARCHAR(40) NOT NULL,
  email VARCHAR(120) NOT NULL,
  job_title VARCHAR(64),
  last_ip VARCHAR(45),
  active BOOLEAN NOT NULL
);

CREATE TABLE api_keys (
  key_id INT PRIMARY KEY,
  user_id UUID NOT NULL REFERENCES users(user_id),
  label VARCHAR(64) NOT NULL,
  metadata JSONB,
  expires_on DATE
);
      """.trimIndent(),
    ),
    SchemaTemplate(
      id = "fintech_ledger",
      title = "FinTech Ledger",
      subtitle = "JSON Schema • Accounts & transactions",
      format = SourceFormat.JSON_SCHEMA,
      ddl = """
{
  "title": "ledger_entries",
  "type": "object",
  "properties": {
    "entry_id": { "type": "string", "format": "uuid" },
    "account_holder": { "type": "string", "maxLength": 90 },
    "contact_email": { "type": "string", "format": "email" },
    "amount_usd": { "type": "number" },
    "currency_status": { "type": "string", "maxLength": 16 },
    "ip_address": { "type": "string", "format": "ipv4" },
    "settled": { "type": "boolean" },
    "posted_at": { "type": "string", "format": "date-time" }
  },
  "required": ["entry_id", "account_holder", "contact_email", "amount_usd", "settled", "posted_at"]
}
      """.trimIndent(),
    ),
  )

  fun parse(rawInput: String, format: SourceFormat): List<TableDef> {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return emptyList()

    val tables = when {
      format == SourceFormat.JSON_SCHEMA || trimmed.startsWith("{") || trimmed.startsWith("[") -> {
        parseJsonSchema(trimmed)
      }
      else -> parseSqlDdl(trimmed)
    }
    return inferImplicitForeignKeys(sortTablesTopologically(tables))
  }

  private fun parseSqlDdl(sql: String): List<TableDef> {
    val cleaned = sql
      .replace(Regex("--[^\\n]*"), "")
      .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")

    val tableRegex = Regex(
      pattern = "CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?(?:[`\"\\[]?\\w+[`\"\\]]?\\.)?[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\(([\\s\\S]*?)\\)\\s*;",
      option = RegexOption.IGNORE_CASE,
    )

    val matches = tableRegex.findAll(cleaned).toList()
    if (matches.isEmpty()) {
      // Fallback: try parsing a CREATE TABLE without trailing semicolon
      val openMatch = Regex(
        pattern = "CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?(?:[`\"\\[]?\\w+[`\"\\]]?\\.)?[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\(([\\s\\S]+)\\)",
        option = RegexOption.IGNORE_CASE,
      ).find(cleaned) ?: return emptyList()
      return listOfNotNull(parseSingleSqlTable(openMatch.groupValues[1], openMatch.groupValues[2]))
    }

    return matches.mapNotNull { match ->
      parseSingleSqlTable(match.groupValues[1], match.groupValues[2])
    }
  }

  private fun parseSingleSqlTable(tableName: String, body: String): TableDef? {
    val parts = splitTopLevelCommas(body)
    val fields = mutableListOf<FieldDef>()
    val tablePkCols = mutableSetOf<String>()
    val fkMap = mutableMapOf<String, Pair<String, String>>()

    for (rawPart in parts) {
      val part = rawPart.trim()
      if (part.isEmpty()) continue
      val upper = part.uppercase()

      // Table-level PRIMARY KEY (col1, ...)
      if (upper.startsWith("PRIMARY KEY") || Regex("^CONSTRAINT\\s+\\S+\\s+PRIMARY\\s+KEY", RegexOption.IGNORE_CASE).containsMatchIn(part)) {
        val pkMatch = Regex("PRIMARY\\s+KEY\\s*\\(([^)]+)\\)", RegexOption.IGNORE_CASE).find(part)
        if (pkMatch != null) {
          pkMatch.groupValues[1].split(",").forEach { col ->
            tablePkCols.add(col.trim().trim('`', '"', '[', ']'))
          }
        }
        continue
      }

      // Table-level FOREIGN KEY (col) REFERENCES parent(col)
      if (upper.startsWith("FOREIGN KEY") || Regex("^CONSTRAINT\\s+\\S+\\s+FOREIGN\\s+KEY", RegexOption.IGNORE_CASE).containsMatchIn(part)) {
        val fkMatch = Regex(
          "FOREIGN\\s+KEY\\s*\\(\\s*[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\)\\s*REFERENCES\\s+[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\(\\s*[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\)",
          RegexOption.IGNORE_CASE,
        ).find(part)
        if (fkMatch != null) {
          fkMap[fkMatch.groupValues[1]] = fkMatch.groupValues[2] to fkMatch.groupValues[3]
        }
        continue
      }

      if (upper.startsWith("UNIQUE") || upper.startsWith("INDEX") || upper.startsWith("KEY ") || upper.startsWith("CHECK")) {
        continue
      }

      // Column definition: name type [constraints...]
      val colMatch = Regex("^[`\"\\[]?(\\w+)[`\"\\]]?\\s+([A-Za-z0-9_]+(?:\\s*\\([^)]+\\))?)([\\s\\S]*)$").find(part)
        ?: continue
      val colName = colMatch.groupValues[1]
      val rawType = colMatch.groupValues[2].uppercase().replace(Regex("\\s+"), "")
      val rest = colMatch.groupValues[3]
      val restUpper = rest.uppercase()

      val isPk = restUpper.contains("PRIMARY KEY") || tablePkCols.contains(colName)
      val isNotNull = restUpper.contains("NOT NULL") || isPk
      val maxLen = extractMaxLength(rawType, colName)

      val inlineRef = Regex(
        "REFERENCES\\s+[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\(\\s*[`\"\\[]?(\\w+)[`\"\\]]?\\s*\\)",
        RegexOption.IGNORE_CASE,
      ).find(rest)

      val fkTarget = if (inlineRef != null) {
        inlineRef.groupValues[1] to inlineRef.groupValues[2]
      } else {
        fkMap[colName]
      }

      val semantic = inferSemanticType(
        colName = colName,
        rawType = rawType,
        isPrimaryKey = isPk,
        hasForeignKey = fkTarget != null,
      )

      fields.add(
        FieldDef(
          name = colName,
          rawType = rawType,
          semanticType = semantic.name,
          primaryKey = isPk,
          nullable = !isNotNull,
          maxLength = maxLen,
          foreignTable = fkTarget?.first ?: "",
          foreignColumn = fkTarget?.second ?: "",
        )
      )
    }

    // Apply any table-level FKs / PKs discovered after column definitions
    val finalizedFields = fields.map { field ->
      val pkFlag = field.primaryKey || tablePkCols.contains(field.name)
      val fk = fkMap[field.name]
      if (fk != null && field.foreignTable.isEmpty()) {
        field.copy(
          primaryKey = pkFlag,
          nullable = if (pkFlag) false else field.nullable,
          semanticType = SemanticType.FOREIGN_KEY.name,
          foreignTable = fk.first,
          foreignColumn = fk.second,
        )
      } else if (pkFlag != field.primaryKey) {
        field.copy(
          primaryKey = true,
          nullable = false,
          semanticType = inferSemanticType(field.name, field.rawType, isPrimaryKey = true, hasForeignKey = field.foreignTable.isNotEmpty()).name,
        )
      } else {
        field
      }
    }

    if (finalizedFields.isEmpty()) return null
    val multiplier = if (finalizedFields.any { it.foreignTable.isNotEmpty() }) 2L else 1L
    return TableDef(name = tableName, rowMultiplier = multiplier, fields = finalizedFields)
  }

  private fun parseJsonSchema(jsonText: String): List<TableDef> {
    return try {
      val root = JSONObject(jsonText)
      val tableName = root.optString("title", "synthetic_records")
        .lowercase()
        .replace(Regex("[^a-z0-9_]+"), "_")
        .ifBlank { "synthetic_records" }

      val requiredSet = mutableSetOf<String>()
      val reqArr = root.optJSONArray("required")
      if (reqArr != null) {
        for (i in 0 until reqArr.length()) {
          requiredSet.add(reqArr.optString(i))
        }
      }

      val props = root.optJSONObject("properties")
      val fields = mutableListOf<FieldDef>()
      if (props != null) {
        val keys = props.keys()
        while (keys.hasNext()) {
          val key = keys.next()
          val propObj = props.optJSONObject(key) ?: continue
          val jsonType = propObj.optString("type", "string").lowercase()
          val format = propObj.optString("format", "").lowercase()
          val maxLen = propObj.optLong("maxLength", 120L).coerceIn(1L, 4096L)
          val rawType = when {
            format == "uuid" -> "UUID"
            format == "date-time" -> "TIMESTAMP"
            format == "date" -> "DATE"
            jsonType == "integer" -> "INT"
            jsonType == "number" -> "DECIMAL(10,2)"
            jsonType == "boolean" -> "BOOLEAN"
            else -> "VARCHAR($maxLen)"
          }
          val isPk = key == "id" || key.endsWith("_id") && fields.isEmpty()
          val semantic = when (format) {
            "uuid" -> SemanticType.UUID
            "email" -> SemanticType.EMAIL
            "date-time" -> SemanticType.TIMESTAMP_ISO
            "date" -> SemanticType.DATE_ONLY
            "ipv4", "ipv6" -> SemanticType.IP_ADDRESS
            "uri", "url" -> SemanticType.URL
            else -> inferSemanticType(key, rawType, isPrimaryKey = isPk, hasForeignKey = false)
          }
          fields.add(
            FieldDef(
              name = key,
              rawType = rawType,
              semanticType = semantic.name,
              primaryKey = isPk,
              nullable = !requiredSet.contains(key) && !isPk,
              maxLength = maxLen,
            )
          )
        }
      } else {
        // Sample JSON object fallback: infer directly from key/value pairs
        val keys = root.keys()
        while (keys.hasNext()) {
          val key = keys.next()
          val value = root.opt(key)
          val rawType = when (value) {
            is Boolean -> "BOOLEAN"
            is Int, is Long -> "INT"
            is Double, is Float -> "DECIMAL(10,2)"
            null -> "VARCHAR(120)"
            else -> "VARCHAR(120)"
          }
          val isPk = key == "id"
          fields.add(
            FieldDef(
              name = key,
              rawType = rawType,
              semanticType = inferSemanticType(key, rawType, isPrimaryKey = isPk, hasForeignKey = false).name,
              primaryKey = isPk,
              nullable = !isPk,
              maxLength = 120L,
            )
          )
        }
      }

      if (fields.isEmpty()) emptyList()
      else listOf(TableDef(name = tableName, rowMultiplier = 1L, fields = fields))
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun inferImplicitForeignKeys(tables: List<TableDef>): List<TableDef> {
    if (tables.size < 2) return tables
    val pkLookup = mutableMapOf<String, Pair<String, String>>()
    for (t in tables) {
      val pk = t.fields.firstOrNull { it.primaryKey } ?: t.fields.firstOrNull()
      if (pk != null) {
        pkLookup[pk.name.lowercase()] = t.name to pk.name
        pkLookup["${t.name.lowercase().removeSuffix("s")}_id"] = t.name to pk.name
      }
    }
    return tables.map { table ->
      val updatedFields = table.fields.map { field ->
        if (!field.primaryKey && field.foreignTable.isEmpty()) {
          val match = pkLookup[field.name.lowercase()]
          if (match != null && match.first != table.name) {
            field.copy(
              semanticType = SemanticType.FOREIGN_KEY.name,
              foreignTable = match.first,
              foreignColumn = match.second,
            )
          } else {
            field
          }
        } else {
          field
        }
      }
      table.copy(fields = updatedFields)
    }
  }

  fun sortTablesTopologically(tables: List<TableDef>): List<TableDef> {
    val byName = tables.associateBy { it.name.lowercase() }
    val visited = mutableSetOf<String>()
    val result = mutableListOf<TableDef>()

    fun visit(table: TableDef, stack: MutableSet<String>) {
      val key = table.name.lowercase()
      if (visited.contains(key) || stack.contains(key)) return
      stack.add(key)
      for (field in table.fields) {
        val parentKey = field.foreignTable.lowercase()
        val parent = byName[parentKey]
        if (parent != null && parentKey != key) {
          visit(parent, stack)
        }
      }
      stack.remove(key)
      visited.add(key)
      result.add(table)
    }

    tables.forEach { visit(it, mutableSetOf()) }
    return result
  }

  private fun splitTopLevelCommas(input: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var depth = 0
    var inSingleQuote = false
    for (ch in input) {
      when (ch) {
        '\'' -> {
          inSingleQuote = !inSingleQuote
          current.append(ch)
        }
        '(' -> {
          if (!inSingleQuote) depth++
          current.append(ch)
        }
        ')' -> {
          if (!inSingleQuote && depth > 0) depth--
          current.append(ch)
        }
        ',' -> {
          if (!inSingleQuote && depth == 0) {
            result.add(current.toString())
            current.clear()
          } else {
            current.append(ch)
          }
        }
        else -> current.append(ch)
      }
    }
    if (current.isNotEmpty()) result.add(current.toString())
    return result
  }

  private fun extractMaxLength(rawType: String, colName: String): Long {
    val match = Regex("\\((\\d+)").find(rawType)
    if (match != null) {
      return match.groupValues[1].toLongOrNull()?.coerceIn(1L, 65535L) ?: 120L
    }
    return when {
      rawType.contains("TEXT") || colName.contains("notes") || colName.contains("bio") -> 500L
      rawType.contains("UUID") -> 36L
      else -> 120L
    }
  }

  fun inferSemanticType(
    colName: String,
    rawType: String,
    isPrimaryKey: Boolean,
    hasForeignKey: Boolean,
  ): SemanticType {
    if (hasForeignKey) return SemanticType.FOREIGN_KEY
    val name = colName.lowercase()
    val type = rawType.uppercase()

    if (isPrimaryKey) {
      return if (type.contains("UUID") || type.contains("CHAR(36)") || type.contains("TEXT")) {
        SemanticType.UUID
      } else {
        SemanticType.PRIMARY_KEY_INT
      }
    }

    return when {
      type.contains("UUID") -> SemanticType.UUID
      type.contains("JSON") -> SemanticType.JSON_PAYLOAD
      type.contains("BOOL") || name.startsWith("is_") || name.startsWith("has_") || name == "active" || name == "settled" || name == "verified" -> SemanticType.BOOLEAN
      name.contains("email") -> SemanticType.EMAIL
      name.contains("phone") || name.contains("mobile") || name.contains("tel") -> SemanticType.PHONE
      name == "first_name" || name == "fname" -> SemanticType.FIRST_NAME
      name == "last_name" || name == "lname" -> SemanticType.LAST_NAME
      name.contains("full_name") || name.contains("holder") || name == "name" || name.contains("customer_name") -> SemanticType.FULL_NAME
      name.contains("username") || name.contains("handle") -> SemanticType.USERNAME
      name.contains("address") || name.contains("street") -> SemanticType.ADDRESS
      name == "city" -> SemanticType.CITY
      name.contains("country") -> SemanticType.COUNTRY
      name.contains("zip") || name.contains("postal") -> SemanticType.POSTAL_CODE
      name.contains("company") || name.contains("org") || name.contains("vendor") -> SemanticType.COMPANY
      name.contains("job") || name.contains("role") -> SemanticType.JOB_TITLE
      name.contains("url") || name.contains("website") || name.contains("domain") -> SemanticType.URL
      name.contains("ip") -> SemanticType.IP_ADDRESS
      name.contains("price") || name.contains("amount") || name.contains("total") || name.contains("balance") || name.contains("salary") || type.contains("DECIMAL") || type.contains("NUMERIC") -> SemanticType.CURRENCY_AMOUNT
      name.contains("pct") || name.contains("percent") || name.contains("discount") -> SemanticType.PERCENTAGE
      name.contains("status") || name.contains("state") || name.contains("tier") -> SemanticType.ENUM_CHOICE
      name.contains("note") || name.contains("desc") || name.contains("bio") || name.contains("comment") || type.contains("TEXT") -> SemanticType.PARAGRAPH
      type.contains("TIMESTAMP") || name.endsWith("_at") -> SemanticType.TIMESTAMP_ISO
      type.contains("DATE") || name.endsWith("_on") || name.contains("birth") -> SemanticType.DATE_ONLY
      type.contains("INT") -> SemanticType.INTEGER
      else -> SemanticType.SHORT_TEXT
    }
  }
}
