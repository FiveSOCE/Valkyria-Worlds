plugins { java }
group = "com.valkyria"
version = "0.1.0"
repositories { mavenCentral(); maven("https://repo.papermc.io/repository/maven-public/") }
val paperApiVersion = providers.gradleProperty("paperApiVersion").orElse("1.21.11-R0.1-SNAPSHOT")
val compileJavaVersion = providers.gradleProperty("compileJavaVersion").map(String::toInt).orElse(21)
val bytecodeJavaVersion = providers.gradleProperty("bytecodeJavaVersion").map(String::toInt).orElse(21)
dependencies { compileOnly("io.papermc.paper:paper-api:${paperApiVersion.get()}") }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(compileJavaVersion.get())) }
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8"; options.release.set(bytecodeJavaVersion.get()) }
tasks.jar { archiveFileName.set("ValkyriaWorlds_1.21.11-26.3.jar"); manifest.attributes["Main-Class"]="com.valkyria.worlds.OfflineWorlds" }
