package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

class VolleysTest {

    private final Volleys volleys = new Volleys();
    private final UUID steve = id("steve");
    private final UUID alex = id("alex");

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theThreeArrowsOfMultishotAreOneShotLedByTheFirst() {
        UUID centre = id("centre");

        assertThat(volleys.next(steve, 40, EquipmentSlot.HAND, centre)).isEqualTo(new Volleys.Grouped(centre, false));
        assertThat(volleys.next(steve, 40, EquipmentSlot.HAND, id("left")))
            .isEqualTo(new Volleys.Grouped(centre, true));
        assertThat(volleys.next(steve, 40, EquipmentSlot.HAND, id("right")))
            .isEqualTo(new Volleys.Grouped(centre, true));
    }

    @Test
    void theNextTickStartsANewShot() {
        volleys.next(steve, 40, EquipmentSlot.HAND, id("first"));

        assertThat(volleys.next(steve, 41, EquipmentSlot.HAND, id("second")))
            .isEqualTo(new Volleys.Grouped(id("second"), false));
        assertThat(volleys.next(steve, 41, EquipmentSlot.HAND, id("third")))
            .isEqualTo(new Volleys.Grouped(id("second"), true));
    }

    @Test
    void theOtherHandStartsANewShot() {
        volleys.next(steve, 40, EquipmentSlot.HAND, id("main"));

        assertThat(volleys.next(steve, 40, EquipmentSlot.OFF_HAND, id("off")))
            .isEqualTo(new Volleys.Grouped(id("off"), false));
    }

    @Test
    void anotherShooterInTheSameTickStartsANewShot() {
        volleys.next(steve, 40, EquipmentSlot.HAND, id("steve's"));

        assertThat(volleys.next(alex, 40, EquipmentSlot.HAND, id("alex's")))
            .isEqualTo(new Volleys.Grouped(id("alex's"), false));
        assertThat(volleys.next(steve, 40, EquipmentSlot.HAND, id("steve's again")))
            .isEqualTo(new Volleys.Grouped(id("steve's again"), false));
    }

    @Test
    void theFirstProjectileEverLeadsItsShot() {
        assertThat(volleys.next(steve, 0, EquipmentSlot.HAND, id("first")))
            .isEqualTo(new Volleys.Grouped(id("first"), false));
    }
}
