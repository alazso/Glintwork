plugins {
    id("so.alaz.taffy.paper-plugin")
}

description = "Custom enchantments for Paper servers, with CrazyEnchantments items read in place."

dependencies {
    compileOnly(alaz.paper.api)
    implementation(project(":glintwork-api"))
    implementation(alaz.taffy.platform)
    implementation(alaz.taffy.config)
    implementation(alaz.taffy.gui)
    implementation(alaz.taffy.hooks)
    implementation(alaz.taffy.metrics)

    testImplementation(alaz.paper.api)
    testImplementation(alaz.junit.jupiter)
    testImplementation(alaz.assertj.core)
    testImplementation(alaz.taffy.test)
    testImplementation(alaz.mockito.core)
    testRuntimeOnly(alaz.junit.platform.launcher)
}

tasks.named<Test>("test") {
    inputs.file(layout.projectDirectory.file("README.md"))
        .withPropertyName("readme").withPathSensitivity(PathSensitivity.RELATIVE)
}

coverage {
    exclusions.addAll("**/GlintworkPlugin.class", "**/ServerMaterials.class", "**/ItemAccess*.class", "**/ItemPresenter.class", "**/ItemEnchanter*.class", "**/BookItems*.class", "**/BookListener.class", "**/StationListener.class", "**/TokenUseListener.class", "**/LostBookItems.class", "**/HandOpenListener*.class", "**/DustItems.class", "**/DustListener*.class", "**/ScrollItems.class", "**/ScrollListener*.class", "**/ScramblerItems.class", "**/XpBottleItems.class", "**/ScramblerListener*.class", "**/SlotCrystalItems.class", "**/SlotCrystalListener*.class", "**/ProtectionCrystalItems.class", "**/ProtectionCrystalListener*.class", "**/ProtectionCrystalDeathListener.class", "**/LostBookEffects.class", "**/TokenFeedListener.class", "**/GlintworkCommand.class", "**/engine/bukkit/**", "**/hook/bukkit/**", "**/mechanic/bukkit/**", "**/drop/bukkit/**", "**/hook/EconomyHook.class", "**/hook/OwnedThreads.class", "**/hook/ServerXpBars.class", "**/hook/BukkitSlots*.class", "**/gui/ShopMenu*.class", "**/gui/ShopItemsMenu*.class", "**/gui/ScramblerMenu*.class", "**/gui/TinkererMenu*.class", "**/gui/TinkererReader.class", "**/gui/InfoMenu*.class", "**/gui/ShopLayouts.class", "**/gui/InfoLayouts.class", "**/gui/ShopMessenger.class", "**/gui/ShopOpener.class", "**/gui/ShopTableListener.class", "**/gui/BlacksmithMenu*.class", "**/gui/BlacksmithListener.class", "**/item/BlacksmithItems.class")
}
