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

// Analyse SonarQube Cloud (gratuite pour un dépôt public). Lancée par la CI à chaque push : ./gradlew sonar
sonar {
    properties {
        property("sonar.projectKey", "Momo-ELb_lumen-tv")
        property("sonar.organization", "momo-elb")
        property("sonar.host.url", "https://sonarcloud.io")
        property("sonar.projectName", "Lumen TV")
        property("sonar.sourceEncoding", "UTF-8")
        property(
            "sonar.coverage.jacoco.xmlReportPaths",
            "app/build/reports/coverage/test/debug/report.xml",
        )
        property("sonar.androidLint.reportPaths", "app/build/reports/lint-results-debug.xml")
    }
}
