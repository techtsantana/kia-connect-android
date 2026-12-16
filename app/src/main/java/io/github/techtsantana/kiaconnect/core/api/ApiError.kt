// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py.
package io.github.techtsantana.kiaconnect.core.api

/**
 * Error de la API de Kia como valor.
 *
 * No es Throwable: no lleva traza ni cause. Ningún campo guarda resMsg, retMsg, "error" ni el cuerpo
 * de la respuesta. Los únicos textos que vienen de la respuesta son [Server.retCode] y
 * [Server.resCode], y solo si pasan una lista blanca de forma y longitud.
 */
sealed class ApiError {
    abstract val httpStatus: Int?

    /** Texto propio en español para la UI y los logs. Nunca contiene datos de la respuesta salvo códigos saneados. */
    abstract val userMessage: String

    /** retCode "F", o formato {"error": …}, o retCode+retMsg conocido. */
    @ConsistentCopyVisibility
    data class Server internal constructor(
        val kind: ServerErrorKind,
        /** Saneado: solo si casa `^[A-Za-z]{1,4}$`; si no, null. */
        val retCode: String?,
        /** Saneado: solo si casa `^[A-Za-z0-9-]{1,12}$`; si no, null. */
        val resCode: String?,
        override val httpStatus: Int?,
    ) : ApiError() {
        init {
            // Invariante también aquí: copy() llama al constructor primario y pasa por este init.
            // El mensaje es fijo: nunca incluye el valor rechazado.
            require(retCode == null || RET_CODE.matches(retCode)) { "retCode sin sanear" }
            require(resCode == null || RES_CODE.matches(resCode)) { "resCode sin sanear" }
        }

        override val userMessage: String
            get() = "Kia devolvió un error (código ${resCode ?: "?"})."
    }

    /** HTTP fuera de 200..299 con un cuerpo que no es un error de envoltorio reconocible. */
    data class Http(override val httpStatus: Int) : ApiError() {
        override val userMessage: String
            get() = "Respuesta HTTP inesperada ($httpStatus)."
    }

    /** Cuerpo que no se puede interpretar. */
    data class Malformed(val reason: MalformedReason, override val httpStatus: Int?) : ApiError() {
        override val userMessage: String
            get() = "Respuesta de Kia ilegible (${reason.name})."
    }

    companion object {
        private val RET_CODE = Regex("^[A-Za-z]{1,4}$")
        private val RES_CODE = Regex("^[A-Za-z0-9-]{1,12}$")

        /**
         * Único sitio que construye [Server]: lo que no casa el patrón se convierte en null.
         */
        internal fun server(
            kind: ServerErrorKind,
            rawRetCode: String?,
            rawResCode: String?,
            httpStatus: Int?,
        ): Server = Server(
            kind = kind,
            retCode = rawRetCode?.takeIf { RET_CODE.matches(it) },
            resCode = rawResCode?.takeIf { RES_CODE.matches(it) },
            httpStatus = httpStatus,
        )
    }
}

enum class ServerErrorKind {
    /** resCode 7501; "error" = token caducado; retMsg "Received unexpected statusCode". */
    AUTH,

    /** 4002. */
    DEVICE_ID,

    /** 4004. */
    DUPLICATE_REQUEST,

    /** 4005. */
    UNSUPPORTED,

    /** 4081, 9999. */
    TIMEOUT,

    /** 5031. */
    SERVICE_UNAVAILABLE,

    /** 5091. */
    RATE_LIMIT,

    /** 5921. */
    NO_DATA,

    /** Cualquier otro resCode, u otro texto en "error". */
    UNKNOWN,
    ;

    companion object {
        /** Tabla resCode → tipo de error de ApiImplType1.py (_check_response_for_errors). */
        internal fun fromResCode(code: String?): ServerErrorKind = when (code) {
            "7501" -> AUTH
            "4002" -> DEVICE_ID
            "4004" -> DUPLICATE_REQUEST
            "4005" -> UNSUPPORTED
            "4081", "9999" -> TIMEOUT
            "5031" -> SERVICE_UNAVAILABLE
            "5091" -> RATE_LIMIT
            "5921" -> NO_DATA
            else -> UNKNOWN
        }
    }
}

enum class MalformedReason { NOT_JSON, NOT_AN_OBJECT, UNKNOWN_ENVELOPE, MISSING_PAYLOAD, UNEXPECTED_SHAPE }
