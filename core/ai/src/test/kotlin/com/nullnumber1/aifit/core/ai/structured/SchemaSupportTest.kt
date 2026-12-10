package com.nullnumber1.aifit.core.ai.structured

import com.nullnumber1.aifit.core.ai.client.AiError
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val OPENAI_BODY =
  """
  {"error":{"message":"Invalid value: 'json_schema' is not supported for this model.",
  "type":"invalid_request_error","param":"response_format","code":"unsupported_value"}}
  """
    .trimIndent()

private const val OPENROUTER_BODY =
  """
  {"error":{"message":"Provider does not support response_format json_schema for this model",
  "code":400}}
  """
    .trimIndent()

private const val ANTHROPIC_PROXY_BODY =
  """
  {"type":"error","error":{"type":"invalid_request_error",
  "message":"structured outputs are not supported by this model"}}
  """
    .trimIndent()

class SchemaSupportTest {
  @Test
  fun `schema naming 400 bodies from all provider styles are recognised`() {
    listOf(OPENAI_BODY, OPENROUTER_BODY, ANTHROPIC_PROXY_BODY).forEach { body ->
      assertTrue(isSchemaUnsupported(AiError.Http(400, body)), body)
    }
    assertTrue(isSchemaUnsupported(AiError.Http(400, "RESPONSE_FORMAT is unSupported")))
    assertTrue(isSchemaUnsupported(AiError.Http(400, "Json_Schema rejected")))
  }

  @Test
  fun `other errors keep their behaviour`() {
    listOf(
        AiError.Http(400, "invalid api key"),
        AiError.Http(400, "model 'gpt-synthetic' does not exist"),
        AiError.Http(400, "the plan has an unknown exercise"),
        AiError.Http(422, "response_format is not supported"),
        AiError.Http(500, "response_format is not supported"),
        AiError.Network("response_format is not supported"),
        AiError.Timeout,
        AiError.InvalidResponse("json_schema"),
        AiError.Refused,
        AiError.Truncated,
      )
      .forEach { error -> assertFalse(isSchemaUnsupported(error), error.toString()) }
  }
}
