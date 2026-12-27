// Lumen TV — launcher Android TV épuré pour Sony Bravia (AG9)

buildscript {
    dependencies {
        // AGP 9 compile le Kotlin lui-même (built-in Kotlin) : on fixe ici la version du Kotlin Gradle plugin.
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.sonarqube)
}

// SonarQube Community tourne sur le runner GitHub le temps de l'analyse (.github/scripts/sonar_server.sh) :
// ni compte ni jeton à garder, l'adresse et le jeton jetable viennent de l'environnement de la CI.
sonar {
    properties {
        property("sonar.projectKey", "lumen-tv")
        property("sonar.projectName", "Lumen TV")
        property("sonar.sourceEncoding", "UTF-8")
    }
}
project(":app") {
    sonar {
        setAndroidVariant("debug")
        properties {
            property("sonar.coverage.jacoco.xmlReportPaths", "build/reports/coverage/test/debug/report.xml")
            property("sonar.androidLint.reportPaths", "build/reports/lint-results-debug.xml")
            // Le même texte dans plusieurs langues n'est pas du code dupliqué.
            property("sonar.cpd.exclusions", "**/res/values*/**,**/assets/**")
        }
    }
}
