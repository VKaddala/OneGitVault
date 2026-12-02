package io.onegitvault.app.rust

import io.onegitvault.app.rust.JniRequest
import io.onegitvault.app.rust.JniResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import com.google.protobuf.ByteString

object RustCore {
    init {
        System.loadLibrary("onegitvault_core")
    }

    external fun invoke(action: String, payloadJson: String): String
    external fun invokeProto(payload: ByteArray): ByteArray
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

object RustProto {
    fun call(action: String, payloadJson: String = "{}"): Result<ByteArray> {
        return try {
            val req = JniRequest.newBuilder()
                .setAction(action)
                .setPayload(ByteString.copyFromUtf8(payloadJson))
                .build()
            
            val rawRes = RustCore.invokeProto(req.toByteArray())
            val env = JniResponse.parseFrom(rawRes)
            
            if (env.ok) {
                Result.success(env.data.toByteArray())
            } else {
                Result.failure(IllegalStateException(env.error.takeIf { it.isNotEmpty() } ?: "Unknown Rust proto error on $action"))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
