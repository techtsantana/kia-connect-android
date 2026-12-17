# Plan — #4 · Guardar credenciales y tokens cifrados con Android Keystore

Issue #4 (`enhancement`, `en-curso`, `prioridad:alta`; «Parte de #1», sin comentarios). Es la T3 del plan de la v1
(`docs/superpowers/plans/2026-12-16-1-v1-solo-lectura.md`, §A fila T3, §C.1-§C.3, P7 y la respuesta M7 a 🛡plan).
Base: `main` @ `5dba0ac`. Fecha: 2026-12-17. Autor: planner. Estado: **listo para implementar**. Tomás dio OK previo
a los planes #3-#10 y a las suposiciones Q1-Q7 (P7 con el valor por defecto).
Revisión 2 (2026-12-17): incorpora los hallazgos S1-S7 de la pasada 🛡plan (SECURE, todos menores). Ver «Respuesta a
🛡plan» al final.
Rama propuesta: `feat/4-securestore-keystore`.

**Tramo: Compleja.** Unos 20 ficheros entre código, tests y docs, una dependencia nueva (DataStore 1.3.0) y
criptografía. Un solo sistema, sin red ni datos reales. El riesgo está en tres sitios. Primero, el formato del
cifrado (IV, AAD, cómo se clasifican los fallos). Segundo, que nada vuelque un secreto en `toString()`, en un log o en
los informes públicos de CI. Tercero, que la parte de `AndroidKeyStore` **no se puede ejecutar en CI**: queda «no
verificada en dispositivo» hasta #6. La cubren CA1-CA9 en JVM, y CA16 por revisión y lint.

---

## Contexto

**Qué se pide (resumen propio).** Un almacén `SecureStore` que guarde cifrados los secretos de la app: usuario y,
si se marca «recordar», contraseña; tokens; `deviceId`; y el «perfil de firma» de P1 = A. Cifrado AES-256-GCM con una
clave no exportable de `AndroidKeyStore`, y el ciphertext en DataStore. «Cerrar sesión» lo borra todo. El backup
sigue desactivado. No hay `Log.*` (todo log pasaría por `Redactor`) y los datos del coche no se guardan en disco. El
cifrado se prueba en JVM con un proveedor de clave falso. Sin pantallas: nadie llama todavía al almacén (lo usarán #6
y las pantallas). El resumen coincide con el cuerpo de la issue; la única ampliación es el perfil de firma, que sale
de la decisión P1 = A anotada en #1.

**Decisiones ya tomadas (issue #1, comentario de Tomás del 2026-12-16):**

- **P1 = A.** Los valores de la app oficial de Kia nunca van al repo ni al APK. El usuario importa un «perfil de firma»
  (JSON) y la app lo guarda cifrado según §C.1. Aquí solo hace falta que el almacén lo pueda guardar; la pantalla y la
  validación del perfil son de otra tarea.
- **P9 = (a).** #5 (APK release no depurable) va antes de usar la cuenta real. Este almacén **no protege** frente a
  código que corra dentro del proceso de un APK `debuggable` (§C.1); por eso va #5 antes de #6.
- **P7** (¿guardar la contraseña?): se aplica el valor por defecto del plan v1. **No se guarda** salvo que el usuario
  marque «recordar». Es una suposición confirmable (Q1).

**Comprobado en el repo (`main` @ `5dba0ac`):**

- `core/` = `Redactor.kt` y `core/api/` (Kotlin puro). `data/` no existe (`AGENTS.md` §«Estructura y capas»). No hay
  ninguna llamada de log en `app/src/main`: `git grep -nE "android\.util\.Log|\bLog\.|println|print\(|System\.(out|err)|printStackTrace" -- app/src/main`
  no devuelve nada.
- `AndroidManifest.xml:6-8` ya tiene `android:allowBackup="false"`, `dataExtractionRules="@xml/data_extraction_rules"`
  y `fullBackupContent="@xml/backup_rules"`. `res/xml/data_extraction_rules.xml` excluye `root` y `external` en
  `cloud-backup` y `device-transfer`. `res/xml/backup_rules.xml` excluye `root` y `external`. El fichero de DataStore
  (`files/datastore/…`) cuelga de `root`, así que **ya queda excluido**: no hay que tocar ningún XML. Este PR añade un
  test que lo fija (CA14).
- No hay permisos en el manifiesto, y este PR no añade ninguno.
- `app/build.gradle.kts:51-58`: `testOptions.unitTests.all { it.systemProperty("kia.fixturesDir", …) }`, el patrón
  para pasar rutas a los tests JVM. `gradle.properties`: `org.gradle.configuration-cache=true`; la propiedad de #3 ya
  funciona con él (CI de #3 en verde).
- `settings.gradle.kts:15-27`: `google()` filtrado a `com.android.*|com.google.*|androidx.*` y `mavenCentral()` sin
  filtro. `androidx.datastore` y `androidx.tracing` salen de `google()`. `kotlinx-coroutines`, `atomicfu` y `okio`
  salen de `mavenCentral()`. No hace falta tocar repositorios.
- `minSdk = 26`, `targetSdk = 36`, `compileSdk` 37.1, AGP 9.5.3, Kotlin 2.4.21, `lint { abortOnError = true }`.
- **En local no hay JDK 17 ni Android SDK.** El implementer no ejecuta Gradle: la única verificación de código es el
  run de Actions de su rama. **No hay tests instrumentados ni emulador**: nada que use `AndroidKeyStore` de verdad se
  ejecuta en CI.

**Dependencia: versiones leídas hoy de la fuente oficial**

| Pieza | Valor | Fuente |
|---|---|---|
| `androidx.datastore:datastore-preferences` | **1.3.0**, la última estable, publicada el 2026-10-21. Existe `1.4.0-alpha01`, que no se usa | `dl.google.com/android/maven2/androidx/datastore/datastore-preferences/maven-metadata.xml`; notas en `developer.android.com/jetpack/androidx/releases/datastore` («Version 1.3.0 — October 21, 2026»; tabla «Stable Release 1.3.0») |
| AAR `datastore-preferences-android`, `datastore-android`, `datastore-core-android`, `datastore-preferences-core-android` 1.3.0 | `minCompileSdk=34`, `minCompileSdkExtension=0`, `minAndroidGradlePluginVersion=8.1.1`, `coreLibraryDesugaringEnabled=false`, igual en las cuatro. El proyecto compila contra 37.1 con AGP 9.5.3: **cumple** | `META-INF/com/android/build/gradle/aar-metadata.properties` de cada AAR descargado de `dl.google.com` |
| Dependencias transitivas (POM 1.3.0) | `kotlinx-coroutines-core` 1.9.0 (`compile`, así que `runBlocking` está en el classpath de test sin declarar nada), `kotlin-stdlib` 2.2.20 (Gradle lo sube a 2.4.21), `okio-jvm` 3.17.0, `atomicfu-jvm` 0.28.0, `androidx.tracing:tracing-android` 2.0.1, `androidx.annotation:annotation-jvm` 1.9.1, `datastore-preferences-proto` (`runtime`) | POM de `datastore-preferences-android`, `-core-android`, `datastore-android` y `datastore-core-android` 1.3.0 |
| API usada (fuentes 1.3.0) | `preferencesDataStore(name, corruptionHandler, produceMigrations, scope): ReadOnlyProperty<Context, DataStore<Preferences>>`. `byteArrayPreferencesKey(name): Preferences.Key<ByteArray>`, `emptyPreferences()`, `mutablePreferencesOf(…)` y `suspend fun DataStore<Preferences>.edit(…)`. `ReplaceFileCorruptionHandler<T>(produceNewData: (CorruptionException) -> T)`. `interface DataStore<T> { val data: Flow<T>; suspend fun updateData(transform: suspend (T) -> T): T }` | `PreferenceDataStoreDelegate.android.kt:66-73`, `PreferencesKeys.kt:115`, `PreferencesFactory.kt:29,58`, `Preferences.kt:360`, `ReplaceFileCorruptionHandler.jvmAndAndroid.kt:34-35`, `DataStore.android.kt:24-27` (jars `-sources` 1.3.0 de `dl.google.com`) |
| ¿El DataStore real con fichero funciona en un test JVM? | **No se fía.** `datastore-core-android` referencia `android.os`/`android.content` en `DataStoreFactory`, `FileMoves_androidKt`, `DirectBootUtil_androidKt`, `MulticastFileObserver` y `SharedCounter$Factory`. En un test JVM esos métodos son stubs de `android.jar` que lanzan «Method … not mocked». En cambio `Preferences`, `MutablePreferences` y `PreferencesKeys` (`datastore-preferences-core-android`) no referencian `android.*` | Búsqueda de `android/(os\|content\|util)` en los `.class` de los AAR |
| `KeyGenParameterSpec.Builder.setUnlockedDeviceRequired(boolean)` | Desde **API 28**. En API ≤ 30 no restringe el **cifrado** con claves simétricas; el descifrado sí, mientras el dispositivo esté bloqueado | `developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder` (`data-version-added="28"` y texto del método) |
| `setRandomizedEncryptionRequired` | Por defecto `true`: en GCM **rechaza un IV del llamante** al cifrar, y el `Cipher` genera el IV, que se lee con `Cipher.getIV()` | Misma página |
| `androidx.datastore:datastore-tink` | Nuevo en 1.3.0 (`AeadSerializer`, cifrado con Tink) | Notas de 1.3.0. Se descarta (ver Decisión) |

---

## Contraste de la investigación

No hay informe de exploración para esta tarea. Se contrastan las afirmaciones del **plan v1** y de la **issue** que
sostienen decisiones de T3:

| Punto | Qué decía el plan v1 / la issue | Fuente primaria | Conclusión |
|---|---|---|---|
| `EncryptedSharedPreferences` deprecada | `security-crypto` 1.1.0 deprecó todas sus APIs | Fila del Contraste del plan v1 (leída de las notas de versión de `security`) | **verificado** en el plan v1; no se vuelve a usar |
| `setUnlockedDeviceRequired(true)` en API 28+ | sí | Referencia de `KeyGenParameterSpec.Builder`: API 28 | **verificado**. Matiz nuevo: en API ≤ 30 el cifrado no queda restringido. No cambia el diseño |
| IV aleatorio generado por `Cipher` | sí | `setRandomizedEncryptionRequired`: por defecto, IV del llamante rechazado en GCM | **verificado**. Obliga a no pasar IV al cifrar, también en el proveedor de software de los tests |
| «Backup desactivado» | `allowBackup=false` + reglas que excluyan el almacén | `AndroidManifest.xml:6-8`, `res/xml/*.xml` | **verificado: ya está** desde #2. Solo se añade un test de regresión |
| La contraseña hace falta para el reintento cuando falla el refresh | `KiaUvoApiEU.py:385-392` según el informe v1 | Upstream, no releído en esta tarea | **no verificado** aquí; no afecta a T3 (solo justifica que exista la entrada `PASSWORD`) |
| Tokens «CCI y CCS, access y refresh» | §C.1 | Upstream, no releído | **no verificado**. Las entradas `CCI_*`/`CCS_*` son provisionales y #6 puede ajustarlas (Q4) |
| «Tests JVM del cifrado con proveedor falso» | sí | DataStore real no fiable en JVM (fila de arriba) | **verificado**, con matiz: el **cifrado** se prueba con AES-GCM real de la JVM y una clave de software; el **almacenamiento**, con un `DataStore<Preferences>` en memoria |

---

## Decisión

**AES-256-GCM directo con `javax.crypto` y una clave de `AndroidKeyStore`, detrás de una interfaz `KeyProvider`.**
Cada secreto es una entrada de Preferences DataStore 1.3.0 con el blob cifrado (`ByteArray`). Las piezas quedan así:

- `core/secure/`, Kotlin puro: el formato y el cifrado (`AesGcmCipher`), la interfaz `SecureStore` y la política de
  cuenta (`AccountSecrets`).
- `data/secure/`: la implementación sobre DataStore (`DataStoreSecureStore`, **sin `android.*`**, así que se prueba en
  JVM), el proveedor real (`AndroidKeystoreKeyProvider`) y la fábrica con el `Context`.

Los tests JVM usan el **AES-GCM real de la JVM** (SunJCE) con una clave AES-256 de software. Así el formato, el IV,
la autenticación y la clasificación de errores se prueban con criptografía de verdad. Lo único que no se ejecuta es
la generación de la clave en `AndroidKeyStore`.

Elementos del diseño:

- **Formato versionado**: `[0x01][IV 12 B][ciphertext ‖ tag 16 B]`.
- **AAD** = byte de versión + `"kia.securestore:" + storageKey`. Un blob copiado a otra entrada (p. ej. la contraseña
  al hueco de un token) no se descifra.
- **Fallos como valores**: `DecryptResult` = `Ok` / `Corrupt` / `KeyUnavailable`. Nada lanza fuera del almacén y
  ninguna excepción se guarda.
- **«Cerrar sesión»** borra todas las entradas y después la clave del Keystore.

Alternativas descartadas:

- **`EncryptedSharedPreferences` (`security-crypto`)**: deprecada (Contraste del plan v1).
- **`datastore-tink` (nuevo en 1.3.0)**: cifra el fichero entero con Tink. Añade Tink al APK y un keyset que hay que
  gestionar y envolver a su vez con una clave de Keystore: más piezas para lo mismo. Además el plan v1 y la issue
  piden Keystore directo. Su API no se ha investigado a fondo: si se quisiera, sería otra decisión.
- **Un solo blob cifrado con todo el estado** (en vez de una entrada por secreto): cada escritura reescribe todo, un
  fallo de descifrado lo pierde todo, y quitar solo la contraseña obliga a descifrar y volver a cifrar el resto. Una
  entrada por secreto es más simple y aísla los fallos.
- **DataStore real sobre un fichero temporal en los tests JVM**: depende de clases con `android.*` (Contexto). Se usa
  un `DataStore<Preferences>` en memoria, que es una interfaz de dos miembros.
- **Borrar todo ante cualquier fallo de descifrado**: con `setUnlockedDeviceRequired(true)`, descifrar con el móvil
  bloqueado falla de forma **transitoria**, y borrarlo todo entonces obligaría a volver a iniciar sesión sin motivo.
  Por eso solo `AEADBadTagException` (dato o clave que no casan) y un formato inválido cuentan como `Corrupt` y borran
  **esa** entrada. Cualquier otro fallo es `KeyUnavailable` y no borra nada.
- **Cifrar en `AndroidKeyStore` con `setUserAuthenticationRequired(true)`** (biometría o PIN en cada uso): fuera de
  la v1 por §C.1 (asunción del plan v1, Q3).
- **StrongBox (`setIsStrongBoxBacked(true)`)**: lanza `StrongBoxUnavailableException` en móviles sin chip. Quedaría
  como mejora con *fallback*, fuera de alcance.

**Logs.** Se prohíbe **todo** `android.util.Log`, `println` y `printStackTrace` en `app/src/main`, en debug y en
release. Es más estricto que «sin `Log.*` en release»: hasta #5, el APK debug es el que se usa de verdad (§C.3). Lo
vigila un test JVM que lee las fuentes (CA13); con `isMinifyEnabled = false` (#5 lo decide), una regla de R8 no
serviría. Si una tarea futura necesita logs, añadirá un envoltorio que pase por `Redactor` y ajustará el test. Esa
decisión no es de aquí.

**ADR: sí** → `docs/adr/0003-almacen-de-secretos.md` (el 0002 lo tiene reservado #6 por el plan v1, para la región y
los secretos de Kia). Lo escribe el documenter con:

- **Contexto**: secretos de la cuenta y del perfil de firma en un móvil; repo público; un APK debug que se puede
  depurar hasta #5; sin emulador en CI.
- **Opciones**: Keystore directo + DataStore (elegida), `EncryptedSharedPreferences`, `datastore-tink`, blob único.
- **Consecuencias**:
  - El formato con byte de versión es el que heredan #6 y siguientes. Cambiarlo exige migrar o borrar las entradas.
  - El almacén no protege frente a código dentro del proceso (APK `debuggable`); de ahí #5.
  - Con el móvil bloqueado no se puede descifrar (API 28+).
  - Perder la clave (reinstalar, borrar datos) obliga a volver a iniciar sesión.
  - Un fallo **permanente** del Keystore (blob de clave inválido tras una actualización del sistema,
    `KeyStoreException`/`ProviderException` repetidos) se ve como `KeyUnavailable`: `get` da null para siempre y no se
    borra nada. La salida es «Cerrar sesión», que borra entradas y clave. #6 debe ofrecerla cuando `get` devuelva null
    con entradas presentes (S3 de 🛡plan).
  - Lo que depende de `AndroidKeyStore` no se verifica en CI.

---

## Contrato

Lo que el implementer **no** decide. Paquetes bajo `app/src/main/java/io/github/techtsantana/kiaconnect/`:
`core/secure/` (nada de `android.*`; `javax.crypto` y `java.util` sí) y `data/secure/` (`android.*` **solo** en
`AndroidKeystoreKeyProvider.kt` y `SecureStoreFactory.kt`).

### Dependencia

`gradle/libs.versions.toml`:

```toml
[versions]
datastore = "1.3.0"

[libraries]
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
```

`app/build.gradle.kts`, en `dependencies { }`: `implementation(libs.androidx.datastore.preferences)`. No se añade
`kotlinx-coroutines-test`: los tests usan `runBlocking` de `kotlinx-coroutines-core`, que llega en el classpath de
test como dependencia `compile` de DataStore.

En `testOptions.unitTests.all { }` (`app/build.gradle.kts:51-58`) se añade una **segunda** propiedad, junto a
`kia.fixturesDir`:

```kotlin
it.systemProperty(
    "kia.mainDir",
    layout.projectDirectory.dir("src/main").asFile.absolutePath,
)
```

### `core/secure/SecureStore.kt`

```kotlin
package io.github.techtsantana.kiaconnect.core.secure

/**
 * Entradas del almacén cifrado. Conjunto CERRADO: los datos del coche (estado, ubicación, viajes)
 * no entran nunca en la v1. `storageKey` es el nombre de la clave en DataStore y forma parte del AAD:
 * cambiarlo hace ilegible lo guardado.
 */
enum class SecureEntry(val storageKey: String) {
    USERNAME("username"),
    PASSWORD("password"),
    CCI_ACCESS_TOKEN("cci_access_token"),
    CCI_REFRESH_TOKEN("cci_refresh_token"),
    CCS_ACCESS_TOKEN("ccs_access_token"),
    CCS_REFRESH_TOKEN("ccs_refresh_token"),
    DEVICE_ID("device_id"),
    SIGNING_PROFILE("signing_profile"),
}

/** Almacén de secretos. Ningún método lanza; los fallos se devuelven como null o false. */
interface SecureStore {
    /** Valor en claro, o null si no existe, si no se puede descifrar ahora o si estaba corrupto (y se borra). */
    suspend fun get(entry: SecureEntry): String?

    /** true si quedó guardado (cifrado). false si fallaron la clave, el cifrado o la escritura. */
    suspend fun put(entry: SecureEntry, value: String): Boolean

    /** true si la entrada ya no existe tras la llamada. */
    suspend fun remove(entry: SecureEntry): Boolean

    /**
     * Devuelve el valor existente o guarda y devuelve `produce()`, en una sola transacción de DataStore:
     * dos llamadas concurrentes devuelven el mismo valor. null si la clave no está disponible.
     */
    suspend fun getOrPut(entry: SecureEntry, produce: () -> String): String?

    /** Borra todas las entradas y después la clave. true si las entradas quedaron borradas. */
    suspend fun clear(): Boolean
}
```

### `core/secure/KeyProvider.kt`

```kotlin
/** Origen de la clave AES-256. En la app, AndroidKeyStore; en los tests, una clave de software. */
interface KeyProvider {
    /** La clave, creándola si no existe. Puede lanzar: AesGcmCipher lo captura. */
    fun getOrCreateKey(): javax.crypto.SecretKey
    /** Borra la clave. Idempotente. Puede lanzar: quien llama lo captura. */
    fun deleteKey()
}
```

### `core/secure/AesGcmCipher.kt`

```kotlin
class AesGcmCipher(private val keyProvider: KeyProvider) {
    /** Blob `[FORMAT_VERSION][IV][ciphertext‖tag]`, o null si falla cualquier cosa. */
    fun encrypt(plaintext: ByteArray, aad: ByteArray): ByteArray?
    fun decrypt(blob: ByteArray, aad: ByteArray): DecryptResult
    /** Delegado de KeyProvider.deleteKey(); captura cualquier excepción y devuelve false. */
    fun deleteKey(): Boolean

    companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val FORMAT_VERSION: Byte = 1
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

sealed interface DecryptResult {
    /** toString() = "Ok(<redactado>)". No es data class: ni equals ni toString con el contenido. */
    class Ok(val plaintext: ByteArray) : DecryptResult
    /** Formato inválido, versión desconocida o etiqueta GCM que no casa (AEADBadTagException). */
    data object Corrupt : DecryptResult
    /** La clave no se puede obtener o usar ahora (p. ej. móvil bloqueado), o cualquier otro fallo. */
    data object KeyUnavailable : DecryptResult
}
```

Reglas de `AesGcmCipher` (literales):

1. **Cifrar**:
   - `Cipher.getInstance(TRANSFORMATION)` e `init(Cipher.ENCRYPT_MODE, key)` **sin** IV ni `GCMParameterSpec`.
   - Después `updateAAD(byteArrayOf(FORMAT_VERSION) + aad)`.
   - Se lee `iv = cipher.iv`; si es null o `iv.size != IV_BYTES`, se devuelve null.
   - Resultado: `byteArrayOf(FORMAT_VERSION) + iv + cipher.doFinal(plaintext)`.
   - Cualquier `Exception` (incluido el `getOrCreateKey()`) da null, **sin guardar la excepción**.
2. **Descifrar**:
   - `blob.size < 1 + IV_BYTES + TAG_BITS / 8` o `blob[0] != FORMAT_VERSION` → `Corrupt`, sin tocar la clave.
   - Si `getOrCreateKey()` lanza → `KeyUnavailable`.
   - `init(DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))`, `updateAAD(byteArrayOf(FORMAT_VERSION) + aad)` y
     `doFinal(resto)`.
   - `javax.crypto.AEADBadTagException` → `Corrupt`; cualquier otra `Exception` → `KeyUnavailable`. Ninguna se
     guarda ni se relanza.
3. El AAD del almacén es `"kia.securestore:${entry.storageKey}".toByteArray(Charsets.UTF_8)`. Lo construye
   `DataStoreSecureStore`, no el llamante.
4. Ningún mensaje, `toString()` ni campo contiene el texto en claro, el blob ni la clave.

### `core/secure/AccountSecrets.kt` (política de la cuenta; P7)

```kotlin
class AccountSecrets(private val store: SecureStore) {
    /** Guarda el usuario. La contraseña SOLO si rememberPassword; si no, la borra. true si todo fue bien. */
    suspend fun saveLogin(username: String, password: String, rememberPassword: Boolean): Boolean
    suspend fun username(): String?
    /** null si no se marcó «recordar» (por defecto). */
    suspend fun rememberedPassword(): String?
    /** «Olvidar contraseña» en Ajustes: borra solo PASSWORD. */
    suspend fun forgetPassword(): Boolean
    /** UUID.randomUUID().toString() creado una vez (getOrPut). Nunca derivado del hardware. null si no hay clave. */
    suspend fun deviceId(): String?
    /** Perfil de firma (P1 = A): se guarda tal cual. Validarlo es de la tarea de la pantalla. */
    suspend fun saveSigningProfile(json: String): Boolean
    suspend fun signingProfile(): String?
    /** «Cerrar sesión»: store.clear(). Borra todo, también el perfil de firma y el deviceId (Q2). */
    suspend fun logout(): Boolean
}
```

Los tokens no tienen métodos propios: #6 los lee y escribe con `SecureStore` y las entradas `CCI_*`/`CCS_*`.

### `data/secure/DataStoreSecureStore.kt`

`class DataStoreSecureStore(private val dataStore: DataStore<Preferences>, private val cipher: AesGcmCipher) : SecureStore`.
**Sin `android.*`.**

- Clave de DataStore: `byteArrayPreferencesKey(entry.storageKey)`.
- `get`:
  - Lee `dataStore.data.first()[key]`; si no hay valor → null.
  - `Ok` → `String(plaintext, Charsets.UTF_8)`.
  - `Corrupt` → null, y la entrada se borra **dentro de un `dataStore.edit { }`** y solo si el valor guardado sigue
    siendo el mismo blob (`it[key]?.contentEquals(blob) == true`). Así un `put` concurrente con un valor válido no se
    pierde (S2). No se llama a `remove(entry)`.
  - `KeyUnavailable` → null **sin borrar**.
  - Una `IOException` de DataStore → null.
- `put`: si `encrypt` da null → false. Si no, `dataStore.edit { it[key] = blob }` → true; una `IOException` → false.
- `remove`: `edit { it.remove(key) }` → true; una `IOException` → false.
- `getOrPut`: todo dentro de **un solo** `dataStore.edit { }`.
  - Si ya hay un valor que da `Ok` → se devuelve ese.
  - Si da `Corrupt` o no hay nada → `produce()`, se cifra, se guarda y se devuelve.
  - Si da `KeyUnavailable`, o si `encrypt` da null → se aborta la transacción sin escribir (con una excepción privada
    capturada fuera del `edit`) y se devuelve null.
- `clear`: `edit { it.clear() }` y **después**, **siempre**, `cipher.deleteKey()`, también si el `edit` lanzó
  `IOException` (*crypto-shredding*: sin la clave, los blobs que queden en el fichero o en restos de la flash son
  ilegibles; S4). Forma literal: `val ok = try { dataStore.edit { it.clear() }; true } catch (e: IOException) { false }`,
  luego `cipher.deleteKey()` y `return ok`. Devuelve true si el `edit` fue bien, aunque `deleteKey()` falle.
- Ningún `catch` guarda, relanza ni imprime la excepción.
- **Código `suspend`** (`DataStoreSecureStore` y `AccountSecrets`): solo se captura `IOException` y la excepción
  privada de aborto de `getOrPut`. **Nunca** `catch (e: Exception)` ni `catch (e: Throwable)`, que se tragarían la
  `CancellationException` de la corrutina (S6). El `catch (e: Exception)` solo está permitido en `AesGcmCipher` y en
  `AndroidKeystoreKeyProvider`, que no son `suspend`.

### `data/secure/AndroidKeystoreKeyProvider.kt`

`class AndroidKeystoreKeyProvider(private val alias: String) : KeyProvider`, con `@Synchronized` en los dos métodos.

- `KeyStore.getInstance("AndroidKeyStore").apply { load(null) }`.
- Se genera una clave **solo si** `!keyStore.containsAlias(alias)` (S1).
- Si el alias existe, se lee con `keyStore.getEntry(alias, null)`. Si la entrada no es una `KeyStore.SecretKeyEntry`,
  o si algo lanza, la excepción **se propaga** (`AesGcmCipher` la convierte en `KeyUnavailable`). **Nunca** se genera
  una clave nueva sobre un alias que ya existe: eso sobrescribiría la clave y haría `Corrupt` todos los secretos.
- Generación: `KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")` con:

```kotlin
KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
    .setKeySize(256)
    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setUserAuthenticationRequired(false)       // §C.1, asunción v1 (Q3)
    .apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUnlockedDeviceRequired(true)  // API 28+
    }
    .build()
```

Lo que **no** se hace:

- Llamar a `setRandomizedEncryptionRequired(false)`.
- `setIsStrongBoxBacked`.
- Exportar la clave o leer su material.

`deleteKey()` = `keyStore.deleteEntry(alias)` si existe.

### `data/secure/SecureStoreFactory.kt`

```kotlin
private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SecureStoreFactory.FILE_NAME,
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

object SecureStoreFactory {
    const val FILE_NAME = "secure_store"
    const val KEY_ALIAS = "kia_securestore_aes_gcm_v1"
    fun create(context: Context): SecureStore =
        DataStoreSecureStore(context.applicationContext.secureDataStore, AesGcmCipher(AndroidKeystoreKeyProvider(KEY_ALIAS)))
}
```

Un fichero de DataStore corrupto se sustituye por uno vacío: los secretos se pierden y toca volver a iniciar sesión.
Nadie llama a `create` en este PR.

### Formato de error

No hay errores tipados hacia fuera: `null` / `false`, como dicen las firmas. **Ninguna** clase nueva extiende
`Throwable` salvo la excepción **privada** de aborto de `getOrPut`, que no lleva mensaje ni `cause` y no sale del
fichero.

---

## Ficheros

Lista cerrada. Si hace falta un fichero que no esté aquí, el implementer para y avisa.

- **Nuevos (código)**, en `app/src/main/java/io/github/techtsantana/kiaconnect/`:
  - `core/secure/SecureStore.kt` (`SecureEntry` + `SecureStore`)
  - `core/secure/KeyProvider.kt`
  - `core/secure/AesGcmCipher.kt` (incluye `DecryptResult`)
  - `core/secure/AccountSecrets.kt`
  - `data/secure/DataStoreSecureStore.kt`
  - `data/secure/AndroidKeystoreKeyProvider.kt`
  - `data/secure/SecureStoreFactory.kt`
- **Nuevos (tests)**, en `app/src/test/java/io/github/techtsantana/kiaconnect/`:
  - `core/secure/SoftwareKeyProvider.kt`: ayudante `internal`. Genera una clave AES-256 con
    `KeyGenerator.getInstance("AES").init(256)` y cuenta las llamadas a `deleteKey()`. Tiene un modo «falla», en el
    que `getOrCreateKey()` lanza.
  - `core/secure/AesGcmCipherTest.kt`
  - `core/secure/AccountSecretsTest.kt`
  - `data/secure/InMemoryPreferencesDataStore.kt`: ayudante `internal`. Un `DataStore<Preferences>` sobre
    `MutableStateFlow` + `Mutex` que congela el resultado de cada `updateData`, con un modo «falla con `IOException`»
    y un gancho `beforeNextUpdate: (suspend () -> Unit)?` que se ejecuta una vez, fuera del `Mutex`, antes del
    siguiente `updateData` (para simular el `put` concurrente de CA6b).
  - `data/secure/DataStoreSecureStoreTest.kt`
  - `core/NoLoggingInMainSourcesTest.kt`
  - `core/BackupRulesTest.kt`
- **Modificados**:
  - `gradle/libs.versions.toml`
  - `app/build.gradle.kts` (dependencia y propiedad `kia.mainDir`)
- **Plan**: `docs/superpowers/plans/2026-12-17-4-securestore-keystore.md` (este fichero; lo commitea el implementer en
  su rama)
- **Documentación (documenter, mismo PR)**:
  - `AGENTS.md`
  - `README.md`
  - `docs/adr/0003-almacen-de-secretos.md` (nuevo)

No se tocan `AndroidManifest.xml`, `res/xml/*`, `THIRD_PARTY_NOTICES.md` (no se porta nada de upstream) ni el
workflow.

---

## Pasos

Para todos los pasos: **en local no se ejecuta Gradle.** La validación de cada paso es el run de Actions de la rama
(`gh run watch`). El implementer puede agrupar commits, pero no da un paso por bueno sin un run verde que lo incluya.
En los tests, **ningún literal asignado a un identificador con nombre de secreto** (`password`, `token`, `secret`…):
se usan valores de baja entropía como `"valor-de-prueba-1"` en constantes `SAMPLE_*`, para que la regla genérica de
gitleaks no salte.

1. **Dependencia y propiedad**: `gradle/libs.versions.toml` y `app/build.gradle.kts`, según el Contrato.
   · Patrón: `libs.versions.toml:9,21` (`kotlinxSerialization`), `app/build.gradle.kts:51-58` (`kia.fixturesDir`) y
   `:69` (`implementation(libs.kotlinx.serialization.json)`).
   · Valida: el run compila (CA17).
2. **`core/secure/KeyProvider.kt`, `AesGcmCipher.kt`** + `SoftwareKeyProvider.kt` + `AesGcmCipherTest.kt`.
   · Patrón: errores como valor de `core/api/ApiError.kt:11-48` (`sealed`) y KDoc de `core/Redactor.kt:1-44`.
   `toString()` redactado: `core/api/Vehicle.kt:40-42`. Sin precedente de criptografía en el repo: el `reviewer` y el
   `security-auditor` comparan regla a regla con el Contrato.
   · Valida: CA1-CA4 y CA15.
3. **`core/secure/SecureStore.kt`**, según el Contrato.
   · Patrón: enums con valor de `core/api/VehicleStatus.kt`.
   · Valida: CA12.
4. **`data/secure/DataStoreSecureStore.kt`** + `InMemoryPreferencesDataStore.kt` + `DataStoreSecureStoreTest.kt`.
   Los tests usan `runBlocking`, y el de concurrencia `async(Dispatchers.Default)`.
   · Patrón: ninguno en el repo (primer uso de DataStore y de corrutinas). API según las fuentes 1.3.0 citadas en
   Contexto.
   · Valida: CA5-CA9.
5. **`core/secure/AccountSecrets.kt`** + `AccountSecretsTest.kt`, que usa un `DataStoreSecureStore` real sobre
   `InMemoryPreferencesDataStore` y `SoftwareKeyProvider`.
   · Patrón: sin precedente.
   · Valida: CA10 y CA11.
6. **`data/secure/AndroidKeystoreKeyProvider.kt`, `SecureStoreFactory.kt`**, según el Contrato, literal.
   · Patrón: sin precedente en el repo. Referencia: `KeyGenParameterSpec.Builder` (doc oficial citada).
   · Valida: compila, `lintDebug` en verde (sin `NewApi`) y CA16 por revisión. **No se ejecuta en CI.**
7. **`core/NoLoggingInMainSourcesTest.kt`**:
   - Recorre `File(System.getProperty("kia.mainDir"), "java").walkTopDown()`, con los ficheros `.kt` y `.java`.
   - Falla si la propiedad o el directorio no existen, o si encuentra menos de 10 ficheros (para no pasar en vacío).
   - Patrones, línea a línea:
     - `android\.util\.Log`
     - `\bLog\.(v|d|i|w|e|wtf|println)\(`
     - `\bprintln\(`
     - `\bprint\(`
     - `System\.(out|err)`
     - `\.printStackTrace\(`
     - `\bTimber\b`
   - El mensaje da la **ruta relativa** y la línea, no el contenido.
   - Autotest: muestras construidas en tiempo de ejecución, una por patrón (`"Log" + ".d("`…), que deben detectarse.
     Además `"Logger.d("` y `"catalog.d("` **no** se detectan.
   · Patrón: `core/api/FixturePrivacyTest.kt:43-66` (autotest) y `:178-200` (recorrido y ruta relativa);
   `core/api/Fixtures.kt:10-27` (lectura de la propiedad).
   · Valida: CA13.
8. **`core/BackupRulesTest.kt`**: lee con `javax.xml.parsers.DocumentBuilderFactory` (JVM) los ficheros
   `AndroidManifest.xml`, `res/xml/data_extraction_rules.xml` y `res/xml/backup_rules.xml` bajo `kia.mainDir`, y
   comprueba CA14. El `DocumentBuilderFactory` lleva `isNamespaceAware = true` y no resuelve entidades externas
   (`setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)`).
   · Patrón: lectura de la propiedad de `Fixtures.kt:14-20`. Sin precedente de XML.
   · Valida: CA14.
9. **Push y run**: el implementer empuja la rama y espera el run. Si falla, corrige en su rama. **Para y reporta el
   log** si el fallo es:
   - de resolución de la dependencia;
   - de lint por DataStore o por `NewApi`;
   - de `getIV()` nulo o de longitud distinta de 12 en SunJCE;
   - un hallazgo de gitleaks.

   No cambia versiones, no suprime reglas de lint ni añade *allowlists* de gitleaks por su cuenta.
10. **Documenter**:
    - `AGENTS.md`:
      - Estado y tabla de capas: `core/secure/` (cifrado y política, Kotlin puro) y `data/secure/` (DataStore y
        Keystore; `android.*` solo en el proveedor y la fábrica).
      - Tabla de versiones: `datastore-preferences` 1.3.0, con `minCompileSdk` 34.
      - «Datos sensibles»:
        - Sustituir «Qué se hace con ellos está pendiente de decisión de Tomás (P1 del plan) y bloquea T4» por
          **«P1 = A (decidido el 2026-12-16, #1): el usuario importa un perfil de firma, que se guarda cifrado en
          `SecureStore` (`SIGNING_PROFILE`); nunca en el repo ni en el APK»**.
        - Añadir las reglas nuevas: contraseña solo con «recordar»; «Cerrar sesión» borra entradas y clave; sin
          `android.util.Log` ni `println` en `src/main` (lo vigila `NoLoggingInMainSourcesTest`).
        - Actualizar «Con código y tests hoy» (almacén cifrado) y añadir «no verificado en dispositivo:
          `AndroidKeystoreKeyProvider`».
      - «Todavía no existe»: quitar «almacenamiento» y dejar «pantallas que usen el almacén».
    - `README.md`: la línea de estado («no guarda datos») pasa a decir que existe, sin conectar, el almacén cifrado.
    - `docs/adr/0003-almacen-de-secretos.md`: con el contenido de «ADR» de la Decisión.
    - Sin rutas locales ni valores de Kia.

---

## Impacto

- **Capas**:
  - Se crean `core/secure/` (Kotlin puro, como exige `AGENTS.md` para `core/`) y `data/` con `data/secure/`.
  - `DataStoreSecureStore` vive en `data/` pero sin `android.*`, para poder probarlo en JVM; la regla se escribe en
    `AGENTS.md`.
  - No se tocan `ui/`, `MainActivity` ni `core/api/`.
- **Dependencias**:
  - Entran `datastore-preferences` 1.3.0 y sus transitivas, que llegan al APK: `kotlinx-coroutines-core` 1.9.0 o
    superior según la resolución, `okio` 3.17.0, `atomicfu` 0.28.0, `androidx.tracing` 2.0.1, `androidx.annotation`
    1.9.1, `datastore-core-okio-jvm` 1.3.0, `datastore-preferences-proto` 1.3.0 y, a través de este,
    `datastore-preferences-external-protobuf` 1.3.0.
  - `datastore-preferences-external-protobuf` es protobuf-lite **reempaquetado** (en `androidx.datastore.preferences.protobuf`,
    rama 4.x según 🛡plan; versión exacta no verificada). OSV no lo ve por coordenadas: un CVE de protobuf-java/lite
    hay que mirarlo a mano. Riesgo bajo: solo parsea el fichero privado de la app (S7).
  - `datastore-core-android` trae librerías nativas `libdatastore_shared_counter.so` (para el modo multiproceso, que
    no se usa).
  - El crecimiento del APK **no se ha medido** (Q6).
  - `datastore-core-android` trae `proguard.txt` de consumidor: le sirve a #5 si activa minify.
- **Agentes del repo**: el repo no tiene `.claude/agents/`: **pendiente** (nadie los crea). Aplica la cadena global.
  - El `security-auditor` debe mirar sobre todo:
    - las reglas 1-4 de `AesGcmCipher`: sin IV del llamante, AAD con versión y entrada, y la clasificación
      `AEADBadTagException` → `Corrupt` / resto → `KeyUnavailable`;
    - que ningún `catch` guarde, relance ni imprima la excepción;
    - que `DecryptResult.Ok` no sea `data class`;
    - que el `KeyGenParameterSpec` sea el del Contrato;
    - que no haya `Log`, `println` ni otra persistencia.
  - El `reviewer` compara cada regla con el Contrato y revisa CA16 a mano.
- **Otros sistemas**: ninguno. No hay red. Kia no interviene.
- **Datos y producción**: no hay despliegue. Ningún APK instalado tiene datos en este almacén (nadie llama a `create`),
  así que no hay nada que migrar. A partir de #6, cambiar `storageKey`, `KEY_ALIAS`, `FILE_NAME` o el formato dejará
  ilegible lo guardado: el byte de versión está para eso.
- **Consumidores**: #6 (login: tokens, `deviceId`, contraseña recordada y perfil de firma). Las pantallas de login y
  de Ajustes usarán `AccountSecrets` («recordar», «olvidar contraseña», «cerrar sesión»). La pantalla del perfil de
  firma usará `saveSigningProfile`.
- **Seguridad residual** (no la resuelve este PR):
  - Con un APK `debuggable` (hasta #5), quien tenga ADB puede ejecutar código en el proceso y usar la clave.
  - `setUserAuthenticationRequired(false)`: con el móvil desbloqueado, cualquier código de la app puede descifrar.

---

## Marcha atrás

- **Cómo**: el procedimiento de `AGENTS.md` §«Marcha atrás». Un PR con `git revert <merge-commit>` sobre `main`,
  nunca un push directo. Nada llama todavía al almacén, así que revertir no rompe nada más.
- **Señal**: el workflow `APK Android` en rojo en `main` (resolución de DataStore, lint, o un test de `core/secure/`),
  o un hallazgo de `secrets-scan`. Lo vigila Tomás al mergear. La primera señal en dispositivo llegará con #6: si el
  login no persiste la sesión o `get` devuelve siempre null, se mira `AndroidKeystoreKeyProvider`.
- **Datos y migraciones**: ninguno en este PR. Si tras #6 se revirtiera el almacén, en el móvil quedarían un fichero
  `secure_store` ilegible sin la app y una clave huérfana en el Keystore: se resuelve borrando los datos de la app.
  No hay copia que hacer, porque son secretos que se regeneran iniciando sesión.

---

## Verificación

- **CI (obligatorio, con la URL del run)**: workflow `APK Android` en verde en la rama y en el PR, con
  `./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace`.
  - El artefacto `informes` debe mostrar ejecutadas las clases `AesGcmCipherTest`, `DataStoreSecureStoreTest`,
    `AccountSecretsTest`, `NoLoggingInMainSourcesTest` y `BackupRulesTest`.
  - También las de regresión: `RedactorTest` y las seis de `core/api/`.
- **CI**: job `secrets-scan` en verde.
- **Local (sí se puede)**:
  - `gitleaks git --redact --no-banner <worktree>` en verde.
  - Sin rutas locales en el diff: `git diff main` filtrado por la cadena de ruta de usuario de Windows (unidad +
    `Users`), sin resultados.
  - `git grep -nE "android\.util\.Log|println|printStackTrace|System\.(out|err)" -- app/src/main` sin resultados.
  - `git grep -nE "SharedPreferences|openFileOutput|FileOutputStream|DataStoreFactory|preferencesDataStore|Room" -- app/src/main`:
    solo `preferencesDataStore` en `data/secure/SecureStoreFactory.kt`.
  - `git grep -nE "ANDROID_ID|getSerial|Build\.SERIAL|getImei|getMacAddress|setRandomizedEncryptionRequired\(false|setIsStrongBoxBacked" -- app/src/main`
    sin resultados.
  - Ninguna clave de software en `src/main` (S5):
    `git grep -nE "SecretKeySpec|KeyGenerator\.getInstance\(\"AES\"\)|KeyGenerator\.getInstance\(KeyProperties\.KEY_ALGORITHM_AES\)" -- app/src/main`
    sin resultados (la única llamada válida lleva el proveedor `"AndroidKeyStore"` como segundo argumento).
  - `git grep -nE "SoftwareKeyProvider|InMemoryPreferencesDataStore" -- app/src/main` sin resultados: solo aparecen
    bajo `app/src/test`.
  - `git grep -nE "catch \(e: (Exception|Throwable)\)" -- app/src/main/java/io/github/techtsantana/kiaconnect/data/secure/DataStoreSecureStore.kt app/src/main/java/io/github/techtsantana/kiaconnect/core/secure/AccountSecrets.kt`
    sin resultados (S6).
- **No verificado**:
  - En local, nada de Gradle (faltan JDK 17 y Android SDK).
  - **En dispositivo**: `AndroidKeystoreKeyProvider` y `SecureStoreFactory`, porque no hay emulador ni tests
    instrumentados. La primera comprobación real será la manual de #6, con el APK no depurable de #5.

  Debe constar así en el informe y en el PR.

---

## Criterios de aceptación

Rutas de test relativas a `app/src/test/java/io/github/techtsantana/kiaconnect/`.

- **CA1**: dado un texto en UTF-8 con tildes y un AAD, `decrypt(encrypt(p, aad), aad)` es `Ok` con los mismos bytes.
  - También con un texto vacío y con uno de 8 KiB (un perfil de firma grande).
  - Test: `core/secure/AesGcmCipherTest` › `roundTripReturnsSamePlaintext`, `roundTripEmptyAndLarge`.
- **CA2**: el blob cumple el formato y el IV no se repite.
  - `blob[0] == 1` y `blob.size == 1 + 12 + p.size + 16`.
  - Dos cifrados del mismo texto con la misma clave dan blobs **distintos**, con IV (bytes 1..12) distintos.
  - 1.000 cifrados dan 1.000 IV distintos.
  - Test: `AesGcmCipherTest` › `blobHasVersionIvAndTag`, `ivIsRandomPerEncryption`.
- **CA3**: cualquier manipulación da `Corrupt`, nunca una excepción:
  - un bit cambiado en el IV, en el ciphertext o en la etiqueta;
  - otro AAD;
  - otra clave (otro `SoftwareKeyProvider`);
  - blob vacío, de 28 bytes o con versión `2`.
  - Test: `AesGcmCipherTest` › `tamperingIsCorrupt`, `wrongAadIsCorrupt`, `wrongKeyIsCorrupt`, `badFormatIsCorrupt`.
- **CA4**: con un `SoftwareKeyProvider` en modo «falla», `encrypt` devuelve null y `decrypt` devuelve
  `KeyUnavailable`, sin lanzar. `deleteKey()` devuelve false si el proveedor lanza.
  - Ninguna clase de `DecryptResult` tiene un campo de tipo `Throwable` (por reflexión sobre `declaredFields`).
  - Test: `AesGcmCipherTest` › `keyFailureIsKeyUnavailable`, `resultsCarryNoThrowable`.
- **CA5**: con `DataStoreSecureStore` sobre `InMemoryPreferencesDataStore` y `SoftwareKeyProvider`:
  - `put` y luego `get` devuelve el valor para **cada** `SecureEntry`.
  - Los bytes guardados no contienen los bytes UTF-8 del valor en claro.
  - La clave de preferencias es `storageKey`.
  - `get` de una entrada sin valor da null.
  - Test: `data/secure/DataStoreSecureStoreTest` › `putThenGetEveryEntry`, `storedBytesAreNotPlaintext`,
    `missingEntryIsNull`.
- **CA6**: copiar en el almacén el blob de `PASSWORD` a la clave de `CCI_ACCESS_TOKEN` hace que
  `get(CCI_ACCESS_TOKEN)` dé null y que **esa** entrada se borre. `PASSWORD` sigue legible.
  - Test: `DataStoreSecureStoreTest` › `swappedBlobIsRejectedAndRemoved`.
- **CA6b** (S2): con un blob corrupto en `PASSWORD` y el gancho `beforeNextUpdate` haciendo `put(PASSWORD, v)` con un
  valor válido, `get(PASSWORD)` devuelve null pero **no** borra el valor nuevo: un `get` posterior devuelve `v`.
  - Test: `DataStoreSecureStoreTest` › `corruptRemovalDoesNotDeleteNewerValue`.
- **CA7**: con la clave no disponible (modo «falla» activado después de guardar):
  - `get` da null y la entrada **sigue** en el almacén;
  - al volver a activar la clave, `get` devuelve el valor;
  - `put` da false y no escribe.
  - Con el `InMemoryPreferencesDataStore` en modo `IOException`: `get` da null y `put`/`remove`/`clear` dan false, sin
    lanzar.
  - Test: `DataStoreSecureStoreTest` › `keyUnavailableDoesNotDelete`, `ioErrorsAreValues`.
- **CA8**: `clear()` deja el almacén sin ninguna clave de preferencias, llama una vez a `deleteKey()` y devuelve true.
  Después, `put` y `get` funcionan con una clave nueva.
  - Con el `InMemoryPreferencesDataStore` en modo `IOException`, `clear()` devuelve false y **también** llama una vez
    a `deleteKey()` (S4).
  - Test: `DataStoreSecureStoreTest` › `clearRemovesEverythingAndKey`, `clearDeletesKeyEvenIfEditFails`.
- **CA9**: 32 llamadas concurrentes a `getOrPut(DEVICE_ID) { UUID.randomUUID().toString() }` devuelven **el mismo**
  valor, y `produce` se ejecuta una sola vez. Con la clave no disponible, `getOrPut` da null y no escribe.
  - Test: `DataStoreSecureStoreTest` › `getOrPutIsAtomic`, `getOrPutWithoutKeyIsNull`.
- **CA10** (P7):
  - `saveLogin(u, p, rememberPassword = false)` deja `username() == u` y `rememberedPassword() == null`.
  - Con `true`, `rememberedPassword() == p`.
  - Un `saveLogin(…, false)` posterior borra la contraseña.
  - `forgetPassword()` borra solo la contraseña (el usuario y el perfil siguen).
  - `logout()` deja a null usuario, contraseña, perfil de firma, `deviceId` y todas las entradas.
  - Test: `core/secure/AccountSecretsTest` › `passwordNotStoredByDefault`, `rememberStoresPassword`,
    `uncheckingRememberDeletesPassword`, `forgetPasswordKeepsTheRest`, `logoutClearsEverything`.
- **CA11**: `deviceId()` da un UUID con `UUID.fromString(id).version() == 4`, el mismo en llamadas sucesivas, y otro
  distinto tras `logout()`. `saveSigningProfile(json)` y luego `signingProfile()` devuelve el mismo JSON.
  - Test: `AccountSecretsTest` › `deviceIdIsStableRandomUuid`, `deviceIdChangesAfterLogout`, `signingProfileRoundTrip`.
- **CA12**: `SecureEntry.entries.map { it.storageKey }` es **exactamente** la lista del Contrato, sin duplicados. Así
  no entra en silencio una entrada de datos del coche, y no cambia ninguna clave ya guardada.
  - Test: `DataStoreSecureStoreTest` › `entriesAreTheClosedSet`.
- **CA13**: `NoLoggingInMainSourcesTest` pasa sobre `src/main/java` (10 ficheros o más). Su autotest detecta una
  muestra de cada patrón y no marca `Logger.d(` ni `catalog.d(`. Los mensajes llevan la ruta relativa y la línea.
  - Test: `core/NoLoggingInMainSourcesTest` › `mainSourcesHaveNoLogging`, `detectorsCatchSamples`,
    `mainSourcesAreFound`.
- **CA14**: backup:
  - el `<application>` del manifiesto tiene `android:allowBackup="false"`,
    `android:dataExtractionRules="@xml/data_extraction_rules"` y `android:fullBackupContent="@xml/backup_rules"`;
  - `data_extraction_rules.xml` tiene, en `cloud-backup` **y** en `device-transfer`, `<exclude domain="root" path="."/>`;
  - `backup_rules.xml` tiene `<exclude domain="root" path="."/>`;
  - el manifiesto no declara `<uses-permission>`.
  - Test: `core/BackupRulesTest` › `backupIsDisabled`, `extractionRulesExcludeRoot`, `noPermissions`.
- **CA15**: ningún `toString()` lleva secretos.
  - `DecryptResult.Ok(bytes).toString()` es `"Ok(<redactado>)"`.
  - `DataStoreSecureStore`, `AccountSecrets` y `AesGcmCipher` no sobrescriben `toString()` con estado: el de `Any`
    no expone campos.
  - Test: `AesGcmCipherTest` › `okToStringIsRedacted`. El resto, por revisión (`reviewer` y `security-auditor`).
- **CA16**: `AndroidKeystoreKeyProvider` es el del Contrato:
  - AES de 256 bits, GCM y `NoPadding`, `PURPOSE_ENCRYPT | PURPOSE_DECRYPT`;
  - `setUserAuthenticationRequired(false)`;
  - `setUnlockedDeviceRequired(true)` solo con `SDK_INT >= P`;
  - sin `setRandomizedEncryptionRequired(false)` ni StrongBox;
  - genera la clave solo si `!containsAlias(alias)`; con el alias presente y una entrada que no es `SecretKeyEntry`
    (o una excepción), propaga y no regenera (S1);
  - `@Synchronized`.
  - `lintDebug` en verde (sin `NewApi`).
  - Comprobación **manual**, por revisión del `reviewer` y del `security-auditor`, más los `git grep` de Verificación
    (incluidos los de S5 y S6).
    No admite test automático: en CI no hay `AndroidKeyStore`, ni emulador, ni tests instrumentados. Queda **no
    verificado en dispositivo** hasta la prueba manual de #6.
- **CA17**: el run de Actions de la rama está en verde con `testDebugUnitTest`, `lintDebug` y `assembleDebug`, y el
  informe incluye las clases de «Verificación». `secrets-scan` en verde.
  - Comprobación: la URL del run en el PR (`gh pr checks <pr>`) y el artefacto `informes`.
- **CA18**: documentación:
  - `AGENTS.md` ya no dice que P1 esté pendiente ni que bloquee T4;
  - recoge `core/secure/`, `data/secure/`, DataStore 1.3.0 y las reglas nuevas;
  - existe `docs/adr/0003-almacen-de-secretos.md`;
  - ni los docs ni el PR tienen rutas locales ni valores de Kia.
  - Comprobación: revisión del `reviewer` y `git grep -n "pendiente de decisión" -- AGENTS.md` sin resultados.

---

## Fuera de alcance

- **Pantallas**: el «recordar contraseña» en el login (#8), el «olvidar contraseña» y el «cerrar sesión» en Ajustes, y
  la pantalla de importar el perfil de firma, con su validación de formato. Si ninguna issue de la cadena recoge Ajustes
  o el perfil de firma, el orquestador abre una («Crear la pantalla Perfil de firma para importar el JSON» / «Crear
  la pantalla de Ajustes con olvidar contraseña y cerrar sesión»).
- **Uso de los tokens y del `deviceId`** (#6). Las entradas `CCI_*`/`CCS_*` son provisionales (Q4). #6 debe ofrecer
  «Cerrar sesión» como salida cuando `get` devuelva null con entradas presentes (fallo permanente del Keystore, S3).
- **Validación del perfil de firma** (pantalla de importación): limitar el tamaño y validar el formato antes de `put`, y
  no registrarlo en logs ni en errores.
- **APK no depurable y minify/R8** (#5). La regla de consumidor de DataStore ya viaja en su AAR.
- **Un envoltorio de log con `Redactor`**: no hace falta mientras no haya logs.
- **StrongBox, biometría (`setUserAuthenticationRequired(true)`) y caché cifrada de los datos del coche**: no están en
  la v1. Serían issues nuevas si se pidieran.
- **Tests instrumentados de `AndroidKeyStore`**: issue ya anotada en el plan v1, «Añadir tests instrumentados en
  emulador en CI».
- **`gradle/verification-metadata.xml`** (pendiente desde #2): cuando llegue, debe cubrir `androidx.datastore`,
  `com.squareup.okio`, `org.jetbrains.kotlinx` (`atomicfu`, `coroutines`) y `androidx.tracing`, incluidos
  `datastore-core-okio-jvm`, `datastore-preferences-proto` y `datastore-preferences-external-protobuf`. La pantalla
  «Licencias» de #10 debe listar DataStore, Okio y atomicfu (Apache-2.0) y el protobuf reempaquetado (BSD-3-Clause)
  (S7).

---

## Preguntas abiertas

Ninguna bloquea. **Tomás dio OK previo a Q1-Q7** (y a P7 con el valor por defecto). Quedan anotadas porque
cambiarlas después es barato mientras nadie llame al almacén, y las «no verificado» se comprueban en #6.

- **Q1 (P7, suposición confirmable)**: la contraseña **no** se guarda salvo que el usuario marque «recordar», y la
  casilla viene desmarcada. Si la vida del refresh token resulta corta (no verificado, P7 del plan v1), la app pedirá
  la contraseña a menudo y quizá convenga cambiar el valor por defecto. Lo confirma Tomás.
- **Q2 (suposición confirmable)**: «Cerrar sesión» borra **todo**, como dice la issue, también el perfil de firma y
  el `deviceId`, y la clave del Keystore. La alternativa es conservar el perfil de firma (no es de la cuenta) para no
  tener que importarlo de nuevo. Lo confirma Tomás.
- **Q3 (asunción del plan v1, §C.1)**: `setUserAuthenticationRequired(false)` en v1: no se pide huella ni PIN para
  descifrar.
- **Q4 (no verificado)**: las cuatro entradas de token (`CCI_ACCESS_TOKEN`, `CCI_REFRESH_TOKEN`, `CCS_ACCESS_TOKEN`,
  `CCS_REFRESH_TOKEN`) salen de §C.1 y no se han contrastado con upstream. #6 puede añadir o renombrar entradas sin
  migración, porque no habrá datos guardados con ellas. Si se renombra, se actualiza CA12.
- **Q5 (no verificado)**: el comportamiento real de `AndroidKeyStore`, sin ejecutar en ningún dispositivo. Queda por
  ver qué pasa con `setUnlockedDeviceRequired(true)` en un móvil sin bloqueo seguro, qué excepción da al descifrar con
  el móvil bloqueado (el diseño lo trata como `KeyUnavailable`), y si `getIV()` da 12 bytes. Se comprueba en #6. En
  SunJCE (CI), que `init` sin IV genere un IV de 12 bytes lo comprueba CA2. Si no lo hace, el implementer para y
  reporta (paso 9).
- **Q6 (no medido)**: cuánto crece el APK con DataStore y sus transitivas (incluidas las `.so`). No bloquea.
- **Q7 (suposición)**: el usuario (un email, dato personal) se guarda **cifrado** aunque no se marque «recordar»,
  para poder pedir solo la contraseña al renovar. Se borra en «Cerrar sesión».

---

## Respuesta a 🛡plan

Informe: `security-feat-4-securestore-plan.md` del scratchpad de la sesión. Veredicto: **SECURE**, con 7 hallazgos
menores. Se incorporan todos; ninguno se rechaza.

| Hallazgo | Cómo queda resuelto | Dónde |
|---|---|---|
| **S1** Regeneración silenciosa de la clave ante un fallo transitorio | Se genera solo si `!containsAlias(alias)`. Con el alias presente, una entrada que no es `SecretKeyEntry` o una excepción se propagan (→ `KeyUnavailable`); nunca se regenera sobre un alias existente | Contrato (`AndroidKeystoreKeyProvider`); CA16 |
| **S2** Borrado de `Corrupt` fuera de transacción | El borrado va dentro de `edit { }` y solo si el valor guardado sigue siendo el mismo blob (`contentEquals`). Gancho `beforeNextUpdate` en el ayudante para probar la carrera | Contrato (`DataStoreSecureStore.get`); Ficheros (`InMemoryPreferencesDataStore`); CA6b |
| **S3** `KeyUnavailable` permanente | Sin cambio de código: la salida es «Cerrar sesión». Lo dice el ADR 0003 y queda como requisito para #6 | Decisión (ADR, consecuencias); Fuera de alcance |
| **S4** `clear()` debe borrar la clave aunque falle el `edit` | `deleteKey()` siempre, también tras una `IOException` (*crypto-shredding*), con la forma literal en el Contrato | Contrato (`DataStoreSecureStore.clear`); CA8 (`clearDeletesKeyEvenIfEditFails`) |
| **S5** Ninguna clave de software en `src/main` | `git grep` de `SecretKeySpec` y de `KeyGenerator.getInstance` sin proveedor `"AndroidKeyStore"`, y de `SoftwareKeyProvider`/`InMemoryPreferencesDataStore` fuera de `src/test` | Verificación; CA16 |
| **S6** `CancellationException` y `catch` genéricos en código `suspend` | Regla: en `DataStoreSecureStore` y `AccountSecrets` solo se captura `IOException` y la excepción privada de `getOrPut`; `catch (Exception)` solo en `AesGcmCipher` y `AndroidKeystoreKeyProvider`. `git grep` de comprobación | Contrato (`DataStoreSecureStore`); Verificación; CA16 |
| **S7** Árbol de dependencias incompleto | Impacto lista `datastore-core-okio-jvm`, `datastore-preferences-proto` y `datastore-preferences-external-protobuf` (protobuf-lite reempaquetado, invisible para OSV). Se añaden a la lista de `verification-metadata.xml` y a «Licencias» de #10 (BSD-3-Clause) | Impacto; Fuera de alcance |

Notas del auditor sin hallazgo, recogidas: la validación y el límite de tamaño del perfil de firma van a la pantalla
que lo importe (Fuera de alcance). Q7 la confirmó Tomás con el OK previo.

**Cambios de contrato**:
- `AndroidKeystoreKeyProvider` genera solo si no existe el alias.
- `get` borra `Corrupt` en transacción y por igualdad de blob.
- `clear` borra la clave siempre.
- Regla de `catch` en código `suspend`.

**Ficheros**: sin altas ni bajas. `InMemoryPreferencesDataStore.kt` gana el gancho `beforeNextUpdate`.

---

## Desviaciones en la implementación

Anotado por el documenter tras la implementación (`6abfc5d`); manda el código.

- «Verificación» dice «las seis de `core/api/`»: en `main` hay cinco clases de test (`ApiErrorTest`,
  `Ccs2StatusMapperTest`, `FixturePrivacyTest`, `JsonPathsTest`, `KiaResponseParserTest`). Errata del plan.
- `AesGcmCipher.decrypt` lee el IV con `copyOfRange(1, 13)` y descifra `copyOfRange(13, size)`: equivale a la regla 2.
- `NoLoggingInMainSourcesTest.detectorsCatchSamples` usa varias muestras por patrón y comprueba que cada patrón casa
  alguna; `BackupRulesTest.noPermissions` mira también `uses-permission-sdk-23`; `ioErrorsAreValues` cubre además
  `getOrPut`.
- Ayudantes de test: `InMemoryPreferencesDataStore` expone `current`; `SoftwareKeyProvider` cuenta en `deleteCalls`
  también las llamadas que lanzan y, en modo «falla», lanza también en `deleteKey()`.
- Hallazgos menores de la pasada `impl` sin resolver aquí, para #6: S10 (un proveedor nuevo por `create()`; usar una
  sola instancia de `SecureStore`) y S11 (un `put` concurrente con `logout` puede sobrevivir; cancelar o serializar
  antes). Recogidos en ADR-0003.
- Sin PR ni run posterior a `6abfc5d`: el run verde de referencia es
  https://github.com/techtsantana/kia-connect-android/actions/runs/50034922241 (102 tests, 0 fallos).
