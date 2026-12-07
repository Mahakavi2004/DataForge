package com.example

import com.example.data.model.ExportFormat
import com.example.data.model.GenerationSchema
import com.example.data.model.SemanticType
import com.example.data.model.SourceFormat
import com.example.engine.SchemaParser
import com.example.engine.SyntheticDataGenerator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedWriter
import java.io.StringWriter

class DataForgeEngineTest {

  @Test
  fun sqlDdlParserInfersTablesPrimaryAndForeignKeys() {
    val tpl = SchemaParser.starterTemplates.first()
    val tables = SchemaParser.parse(tpl.ddl, SourceFormat.SQL_DDL)

    assertEquals(3, tables.size)
    assertEquals("customers", tables[0].name)
    assertEquals("orders", tables[1].name)
    assertEquals("order_items", tables[2].name)

    val customerFk = tables[1].fields.first { it.name == "customer_id" }
    assertEquals(SemanticType.FOREIGN_KEY.name, customerFk.semanticType)
    assertEquals("customers", customerFk.foreignTable)
    assertEquals("customer_id", customerFk.foreignColumn)
  }

  @Test
  fun seededGenerationIsDeterministicAndPreservesForeignKeyIntegrity() {
    val tpl = SchemaParser.starterTemplates.first()
    val tables = SchemaParser.parse(tpl.ddl, SourceFormat.SQL_DDL)
    val schema = GenerationSchema(
      name = "E-Commerce",
      sourceFormat = SourceFormat.SQL_DDL.name,
      rawDdl = tpl.ddl,
      tables = tables,
      seed = 1337L,
      defaultRowsPerTable = 25L,
      edgeCaseRatePct = 20L,
      includeSpecialChars = true,
      includeLongStrings = true,
      includeIrregularEmails = true,
      includeNullables = true,
      anonymizePii = true,
    )

    val runA = SyntheticDataGenerator.generatePreview(schema, previewLimitPerTable = 25)
    val runB = SyntheticDataGenerator.generatePreview(schema, previewLimitPerTable = 25)

    assertEquals(runA.tables[0].rows, runB.tables[0].rows)
    assertEquals(runA.tables[1].rows, runB.tables[1].rows)
    assertTrue(runA.previewEdgeCases > 0)

    val customerPks = runA.tables[0].rows.mapNotNull { it.first().value }.toSet()
    val orderCustomerFks = runA.tables[1].rows.mapNotNull { it[1].value }
    assertTrue(orderCustomerFks.all { customerPks.contains(it) })
  }

  @Test
  fun streamingSqlExportWritesValidInserts() = runBlocking {
    val tpl = SchemaParser.starterTemplates.first()
    val tables = SchemaParser.parse(tpl.ddl, SourceFormat.SQL_DDL)
    val schema = GenerationSchema(
      name = "E-Commerce",
      tables = tables,
      seed = 42L,
      defaultRowsPerTable = 10L,
    )
    val sw = StringWriter()
    val (rowsWritten, _) = SyntheticDataGenerator.streamExportToWriter(
      schema = schema,
      format = ExportFormat.SQL,
      writer = BufferedWriter(sw),
      maxExportRowsCap = 10L,
      onProgress = { _, _, _ -> },
    )
    val output = sw.toString()
    assertEquals(50L, rowsWritten) // 10 + 20 + 20 (child tables have 2x multiplier)
    assertTrue(output.contains("INSERT INTO customers"))
    assertTrue(output.contains("INSERT INTO orders"))
    assertTrue(output.contains("INSERT INTO order_items"))
  }
}
