// Fichero raíz: solo declara los plugins; cada módulo los aplica.
// Kotlin va integrado en AGP 9 (no se aplica org.jetbrains.kotlin.android).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
