package dev.mascwa.pulse.data.worldstate

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant

// Lenient reads of the engine's payloads, shared by the manifest and the clusters. A field that is
// missing, null or of the wrong kind reads as null (or empty), never as a crash.

internal fun JsonObject.obj(key: String) = this[key] as? JsonObject
internal fun JsonObject.objects(key: String) = (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
internal fun JsonObject.strings(key: String) =
    (this[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
internal fun JsonObject.prim(key: String) = this[key] as? JsonPrimitive
internal fun JsonObject.str(key: String) = prim(key)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
internal fun JsonObject.long(key: String) = prim(key)?.longOrNull
internal fun JsonObject.int(key: String) = prim(key)?.intOrNull
internal fun JsonObject.double(key: String) = prim(key)?.doubleOrNull
internal fun JsonObject.bool(key: String) = prim(key)?.contentOrNull?.toBooleanStrictOrNull()
internal fun JsonObject.instant(key: String) = str(key)?.let { runCatching { Instant.parse(it) }.getOrNull() }
