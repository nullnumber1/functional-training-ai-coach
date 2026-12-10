package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.model.SchemaDialect
import kotlin.test.Test
import kotlin.test.assertEquals

class SchemaDialectForTest {
  @Test
  fun `anthropic host selects the anthropic dialect regardless of case and port`() {
    assertEquals(SchemaDialect.Anthropic, schemaDialectFor("https://api.anthropic.com/v1/"))
    assertEquals(SchemaDialect.Anthropic, schemaDialectFor("https://API.Anthropic.com:443/v1"))
  }

  @Test
  fun `any other or empty base url selects openai strict`() {
    assertEquals(SchemaDialect.OpenAiStrict, schemaDialectFor("https://api.openai.com/v1/"))
    assertEquals(SchemaDialect.OpenAiStrict, schemaDialectFor(""))
  }
}
