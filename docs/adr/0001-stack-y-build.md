# ADR-0001 — Kotlin + Compose nativo, un módulo Gradle, build solo en GitHub Actions

- **Estado:** Aceptada
- **Fecha:** 2026-12-16
- **Tarea:** #2 · PR #11
- **Decide:** Tomás

## Contexto
App personal de solo lectura para un Kia, en un repo público. En el equipo de desarrollo no hay Android SDK ni
JDK 17 (Gradle 9 lo necesita), así que no se puede compilar ni probar en local.

## Decisión
Kotlin + Jetpack Compose nativo, proyecto Gradle de un solo módulo `:app` (Kotlin DSL y catálogo
`gradle/libs.versions.toml`), wrapper de Gradle commiteado y validado, y toda la verificación en el workflow
`APK Android`: tests JVM, lint y APK debug. `compileSdk` 37.1 porque Compose 1.13.1 lo exige.

## Opciones consideradas
| Opción | A favor | En contra |
|---|---|---|
| **Kotlin + Compose nativo, build en Actions** | Estándar de Android; el repo abre en Android Studio; acceso directo a Keystore | Cada verificación exige un run de Actions |
| Multiplataforma / Capacitor (como `calculadora-puntos`) | Reutiliza el enfoque de otro repo | Peor encaje con Keystore y almacenamiento seguro — descartada |
| Flutter | Un solo código para varias plataformas | Se necesita solo Android — descartada |
| Multi-módulo (`:core`, `:data`, `:app`) desde ya | Separación estricta | Más configuración sin código que la justifique; se extrae cuando haga falta |

## Consecuencias
- Toda verificación Android depende de CI: cada cambio necesita un run en verde y su URL como evidencia.
- Versiones fijadas en el catálogo y actualizadas a mano (sin Dependabot por ahora).
- Un módulo hasta que haga falta separar lógica pura; `core/` ya es Kotlin sin `android.*` para facilitarlo.
- `compileSdk` 37.1 es una versión menor de la API: depende de que el runner traiga la plataforma
  `android-37.1` (hoy la trae `ubuntu-latest`). Revisar si cambia la imagen del runner o el BOM de Compose.
