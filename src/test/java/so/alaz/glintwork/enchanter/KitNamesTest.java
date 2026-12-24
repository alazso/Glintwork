package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigLoadException;

class KitNamesTest {

    private final Map<String, String> english = Map.of("kit.scout.name", "Scout Kit");
    private final Map<String, String> german = Map.of("kit.scout.name", "Kundschafter");
    private final KitNames names = new KitNames((locale, key) -> Optional.ofNullable(
        (Locale.GERMAN.equals(locale) ? german : english).get(key)));

    @Test
    void theNameIsTheTextOfTheLanguageFile() throws ConfigLoadException {
        Kit scout = KitFixtures.kit("scout", KitFixtures.MINIMAL);

        assertThat(names.name(Locale.ENGLISH, scout)).isEqualTo("Scout Kit");
        assertThat(names.name(Locale.GERMAN, scout)).isEqualTo("Kundschafter");
        assertThat(names.name(null, scout)).isEqualTo("Scout Kit");
    }

    @Test
    void aKitWithoutANameIsShownByItsIdInTitleCase() throws ConfigLoadException {
        assertThat(names.name(Locale.ENGLISH, KitFixtures.kit("night_raid_2", KitFixtures.MINIMAL)))
            .isEqualTo("Night Raid 2");
        assertThat(KitNames.titled("starter")).isEqualTo("Starter");
        assertThat(KitNames.titled("a__b_")).isEqualTo("A B");
    }

    @Test
    void theKeysFollowTheId() {
        assertThat(KitNames.key("scout")).isEqualTo("kit.scout.name");
        assertThat(KitNames.descriptionKey("scout")).isEqualTo("kit.scout.description");
    }
}
