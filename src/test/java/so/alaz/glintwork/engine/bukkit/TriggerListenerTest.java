package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

class TriggerListenerTest {

    private static <T extends LivingEntity> T shooter(Class<T> type, boolean valid, boolean online) {
        return type.cast(Proxy.newProxyInstance(TriggerListenerTest.class.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "isValid" -> valid;
                case "isOnline" -> online;
                default -> throw new UnsupportedOperationException(method.getName());
            }));
    }

    @Test
    void aShooterThatDiedOrWasRemovedIsGone() {
        assertThat(TriggerListener.gone(shooter(LivingEntity.class, true, false))).isFalse();
        assertThat(TriggerListener.gone(shooter(LivingEntity.class, false, false))).isTrue();
    }

    @Test
    void aPlayerWhoLeftTheServerIsGone() {
        assertThat(TriggerListener.gone(shooter(Player.class, true, true))).isFalse();
        assertThat(TriggerListener.gone(shooter(Player.class, true, false))).isTrue();
        assertThat(TriggerListener.gone(shooter(Player.class, false, true))).isFalse();
    }
}
