package az.qoshul.app.core.backend

/**
 * Loop 80 (prompt §7.3): server xətaları TIPLƏRƏ görə ayrılır —
 * „Bağlantı xətası“ maskalanması ləğv edilib. Hər tip öz mesajını daşıyır;
 * [ContractOrCastError] — skrinşotdakı PostgrestResult ClassCastException
 * sinfinin — əslində KONTRAKT xətasıdır, şəbəkə xətası DEYİL.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    /** Server 4xx/5xx — biznes xətası (rate-limit, handle alınmış və s.). */
    data class HttpError(val code: Int, val message: String) : ApiResult<Nothing>

    /** SerializationException / MissingFieldException — KONTRAKT xətası. */
    data class SerializationError(val field: String?, val cause: Throwable) : ApiResult<Nothing>

    /** ClassCastException və s. — KONTRAKT/CAST xətası (skrinşot günahkarı). */
    data class ContractOrCastError(val cause: Throwable) : ApiResult<Nothing>

    /** IOException/timeout/DNS — əsl şəbəkə problemi. */
    data class NetworkError(val cause: java.io.IOException) : ApiResult<Nothing>

    companion object {
        /**
         * Throwable → ApiResult klassifikatoru. CancellationException
         * HEÇ VAXT udulmur — çağırana yenidən buraxılır (prompt §7.3).
         */
        @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
        fun classify(t: Throwable): ApiResult<Nothing> = when {
            t is kotlinx.coroutines.CancellationException -> throw t
            t is java.io.IOException -> NetworkError(t)
            t is kotlinx.serialization.SerializationException ->
                SerializationError((t as? kotlinx.serialization.MissingFieldException)?.missingFields?.firstOrNull(), t)
            t is ClassCastException -> ContractOrCastError(t)
            t is IllegalStateException && t.message?.contains("HTTP ") == true ->
                HttpError(extractHttp(t.message), t.message ?: "")
            else -> ContractOrCastError(t)
        }

        private fun extractHttp(msg: String?): Int =
            msg?.substringAfter("HTTP ")?.take(3)?.toIntOrNull() ?: 0
    }
}

/** İstifadəçi-yönümlü mesaj — tipə görə (artıq hər şey „Bağlantı xətası“ deyil). */
fun ApiResult<*>.userMessage(): String = when (this) {
    is ApiResult.Success -> ""
    is ApiResult.HttpError -> when (code) {
        401 -> "Oturum etibarsızdır — yenidən daxil ol"
        422 -> message.ifEmpty { "Məlumat qəbul edilmədi (kontrakt)" }
        429 -> "Çox sorğu — bir az gözlə və yenidən cəhd et"
        else -> message.ifEmpty { "Server xətası ($code)" }
    }
    is ApiResult.SerializationError ->
        "Tətbiq versiyası köhnələib — kontrakt sahəsi ($field) tanınmır; yenilə"
    is ApiResult.ContractOrCastError ->
        "Cavab formatı gözləniləndən fərqlidir (kontrakt xətası) — dəstək ilə əlaqə"
    is ApiResult.NetworkError ->
        "Şəbəkə yoxdur və ya server cavab vermir — interneti yoxla"
}
