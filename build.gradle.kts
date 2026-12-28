import java.util.zip.ZipFile

plugins {
    id("so.alaz.taffy.paper-plugin")
}

description = "Custom enchantments for Paper servers, with CrazyEnchantments items read in place."

dependencies {
    compileOnly(alaz.paper.api)
    compileOnly(alaz.luckperms.api)
    // The server provides Log4j Core; the version is the one the Paper floor server bundles.
    compileOnly("org.apache.logging.log4j:log4j-core:2.25.2")
    implementation(project(":glintwork-api"))
    implementation(alaz.taffy.platform)
    implementation(alaz.taffy.config)
    implementation(alaz.taffy.gui)
    implementation(alaz.taffy.hooks)
    implementation(alaz.taffy.metrics)
    implementation(alaz.taffy.storage)
    // The server provides slf4j-api and the SQLite driver; HikariCP is not on a server.
    implementation(alaz.hikari) {
        exclude(group = "org.slf4j")
    }

    testImplementation(alaz.paper.api)
    testImplementation(alaz.luckperms.api)
    testImplementation(alaz.junit.jupiter)
    testImplementation(alaz.assertj.core)
    testImplementation(alaz.taffy.test)
    testImplementation(alaz.mockito.core)
    testRuntimeOnly(alaz.junit.platform.launcher)
    // The version the Paper floor server bundles.
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.49.1.0")
    testRuntimeOnly("org.apache.logging.log4j:log4j-core:2.25.2")
}

// The API's sources are compiled against the Paper floor with the plugin's.
tasks.named<JavaCompile>("compileAgainstPaperFloor") {
    source(layout.projectDirectory.dir("glintwork-api/src/main/java"))
}

coverage {
    exclusions.addAll("**/GlintworkPlugin.class", "**/ServerMaterials.class", "**/ItemAccess*.class", "**/ItemPresenter.class", "**/ItemEnchanter*.class", "**/BookItems*.class", "**/BookListener.class", "**/StationListener.class", "**/TokenUseListener.class", "**/LostBookItems.class", "**/HandOpenListener*.class", "**/DustItems.class", "**/DustListener*.class", "**/ScrollItems.class", "**/ScrollListener*.class", "**/ScramblerItems.class", "**/XpBottleItems.class", "**/ScramblerListener*.class", "**/SlotCrystalItems.class", "**/SlotCrystalListener*.class", "**/ProtectionCrystalItems.class", "**/ProtectionCrystalListener*.class", "**/ProtectionCrystalDeathListener.class", "**/LostBookEffects.class", "**/TokenFeedListener.class", "**/GlintworkCommand.class", "**/engine/bukkit/**", "**/enchanter/bukkit/**", "**/hook/bukkit/**", "**/mechanic/bukkit/**", "**/drop/bukkit/**", "**/hook/EconomyHook.class", "**/hook/OwnedThreads.class", "**/hook/ServerXpBars.class", "**/hook/BukkitSlots*.class", "**/gui/ShopMenu*.class", "**/gui/ShopItemsMenu*.class", "**/gui/ScramblerMenu*.class", "**/gui/TinkererMenu*.class", "**/gui/TinkererReader.class", "**/gui/InfoMenu*.class", "**/gui/ShopLayouts.class", "**/gui/InfoLayouts.class", "**/gui/ShopMessenger.class", "**/gui/ShopOpener.class", "**/gui/ShopTableListener.class", "**/gui/BlacksmithMenu*.class", "**/gui/BlacksmithListener.class", "**/item/BlacksmithItems.class", "**/item/KitItems.class", "**/service/bukkit/**")
}

val hikariLicense = "META-INF/licenses/HikariCP-${alaz.hikari.get().version}/LICENSE"

tasks.shadowJar {
    relocate("com.zaxxer.hikari", "so.alaz.glintwork.libs.hikari")
    // The HikariCP jar holds no license file for the license collector to copy.
    from("src/main/licenses/HikariCP/LICENSE") {
        into(hikariLicense.substringBeforeLast('/'))
    }
}

/**
 * Fails unless the plugin jar holds HikariCP under `so/alaz/glintwork/libs/hikari/`, no entry under `com/zaxxer/`,
 * `org/sqlite/` or `org/slf4j/`, a Taffy storage class that names HikariCP by its relocated class name, and the
 * license of HikariCP at [license].
 */
abstract class VerifyShadedStorage : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val jar: RegularFileProperty

    @get:Input
    abstract val license: Property<String>

    @TaskAction
    fun verify() {
        val problems = mutableListOf<String>()
        ZipFile(jar.get().asFile).use { zip ->
            for (entry in zip.entries()) {
                FORBIDDEN.firstOrNull { entry.name.startsWith(it) }?.let { prefix ->
                    problems += "${entry.name}: entry under $prefix"
                }
            }
            if (zip.getEntry(POOL) == null) {
                problems += "$POOL is missing"
            }
            if (zip.getEntry(license.get()) == null) {
                problems += "${license.get()} is missing"
            }
            val storage = zip.getEntry(STORAGE)
            if (storage == null) {
                problems += "$STORAGE is missing"
            } else {
                val text = zip.getInputStream(storage).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
                if (!text.contains(POOL_NAME)) {
                    problems += "$STORAGE does not name $POOL_NAME"
                }
                if (text.contains("com.zaxxer") || text.contains("com/zaxxer")) {
                    problems += "$STORAGE names com.zaxxer"
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "${jar.get().asFile.name} does not hold the storage libraries as expected:\n" +
                    problems.joinToString("\n"),
            )
        }
    }

    private companion object {
        const val POOL = "so/alaz/glintwork/libs/hikari/HikariDataSource.class"
        const val POOL_NAME = "so.alaz.glintwork.libs.hikari.HikariDataSource"
        const val STORAGE = "so/alaz/glintwork/libs/taffy/storage/Storage.class"
        val FORBIDDEN = listOf("com/zaxxer/", "org/sqlite/", "org/slf4j/")
    }
}

val verifyShadedStorage = tasks.register<VerifyShadedStorage>("verifyShadedStorage") {
    group = "verification"
    description = "Checks that the plugin jar holds HikariCP relocated with its license and no SQLite driver or slf4j."
    jar.set(tasks.shadowJar.flatMap { it.archiveFile })
    license.set(hikariLicense)
}

tasks.named("check") {
    dependsOn(verifyShadedStorage)
}
