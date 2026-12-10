package com.nullnumber1.aifit.core.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialInfo

/**
 * A short hint copied into the generated JSON Schema, so the model sees units and rules that are
 * not implied by a property name and type. On a class it describes the object schema; on a property
 * it describes that property's schema.
 */
@OptIn(ExperimentalSerializationApi::class)
@SerialInfo
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.CLASS)
annotation class SchemaDescription(val text: String)
