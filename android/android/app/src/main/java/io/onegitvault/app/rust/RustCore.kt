package io.onegitvault.app.rust

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

object RustCore {
    init {
        System.loadLibrary("onegitvault_core")
    }

    external fun invoke(action: String, payloadJson: String): String
}

@Serializable
data class RustEnvelope(
    val ok: Boolean = false,
    val data: JsonElement? = null,
    val error: String? = null,
)

object RustJson {
    val codec = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    inline fun <reified T> call(action: String, payloadJson: String = "{}"): Result<T> {
        return try {
            val raw = RustCore.invoke(action, payloadJson)
            val env = codec.decodeFromString<RustEnvelope>(raw)
            if (env.ok && env.data != null) {
                Result.success(codec.decodeFromJsonElement<T>(env.data))
            } else {
                Result.failure(IllegalStateException(env.error ?: "Unknown Rust error on $action"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
