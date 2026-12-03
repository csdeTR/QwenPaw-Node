buildscript {
    dependencies {
        // AGP 9 内置 Kotlin 的运行时 KGP 版本较低；显式抬到项目使用的 2.4.21。
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
        classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.14")
    }
}

plugins {
    id("com.android.application") version "9.5.1" apply false
    id("com.android.compose.screenshot") version "0.0.1-alpha16" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.14" apply false
}
