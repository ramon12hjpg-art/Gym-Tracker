// Top-level build file. Los plugins se declaran aquí y se aplican en :app.
plugins {
    alias(libs.plugins.android.application) apply false
    // Fija la versión de Kotlin (AGP 9 trae Kotlin integrado).
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}
