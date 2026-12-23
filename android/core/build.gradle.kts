plugins { `java-library` }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies { implementation("org.bouncycastle:bcprov-jdk18on:1.86") }
val selfTest = tasks.register<JavaExec>("selfTest") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("app.phantom.core.CoreTests")
}
tasks.named("check") { dependsOn(selfTest) }
tasks.test { enabled = false } // selfTest runs the tests
