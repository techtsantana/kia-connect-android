package io.github.techtsantana.kiaconnect.data.net

import okhttp3.HttpUrl

/**
 * Bases de los tres hosts de Kia Connect Europa (región 1). Van en el código y no en el perfil de firma: así un
 * perfil importado no puede mandar la contraseña ni los tokens a otro servidor (Q-T2). Los tests usan otras
 * bases (MockWebServer).
 */
class KiaEuEndpoints(val idpBase: HttpUrl, val cciBase: HttpUrl, val ccapiBase: HttpUrl) {
    companion object {
        /** PRODUCTION: valores de KiaUvoApiEU.py:105-106,112,166 @125bf82 (https). */
        val PRODUCTION: KiaEuEndpoints = KiaEuEndpoints(
            idpBase = HttpUrl.Builder().scheme("https").host("idpconnect-eu.kia.com").build(),
            cciBase = HttpUrl.Builder().scheme("https").host("cci-api-eu.kia.com").build(),
            ccapiBase = HttpUrl.Builder().scheme("https").host("prd.eu-ccapi.kia.com").port(8080).build(),
        )
    }
}
