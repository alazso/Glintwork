package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.platform.WorldMatcher;

class FlightTest {

    private final EngineTypes types = EngineTypes.empty();
    private final DefinitionParser parser;
    private final List<Protection.FlightArea> areas = new ArrayList<>();

    FlightTest() {
        BuiltInTriggers.register(types.triggers());
        Protection protection = (Protection) Proxy.newProxyInstance(FlightTest.class.getClassLoader(),
            new Class<?>[] {Protection.class}, (proxy, method, arguments) -> {
                areas.add((Protection.FlightArea) arguments[2]);
                return Protection.Decision.deny(Protection.Action.ALLOW_FLIGHT, "not here");
            });
        Host host = (Host) Proxy.newProxyInstance(FlightTest.class.getClassLoader(), new Class<?>[] {Host.class},
            (proxy, method, arguments) -> {
                throw new UnsupportedOperationException(method.getName());
            });
        FlightServer server = (FlightServer) Proxy.newProxyInstance(FlightTest.class.getClassLoader(),
            new Class<?>[] {FlightServer.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "playing" -> true;
                case "mayFly", "flying", "airborne", "pvp" -> false;
                case "marker" -> FlightKeeper.NONE;
                case "place" -> new Location(null, 0, 64, 0);
                default -> throw new UnsupportedOperationException(method.getName());
            });
        FlightEffects.register(types, new FlightKeeper(new FlightKeeper.Context(server, host, Relations.NONE,
            protection, FlightView.NONE, new FlightStats(), id -> true, () -> 0)));
        parser = new DefinitionParser(types, () -> new Vocabulary(Set.of("boots"), Set.of(), Set.of("common")));
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static String file(String trigger, String extra, String options) {
        return "config-version: 1\nmax-level: 1\ngroups: [boots]\ntriggers:\n  - trigger: " + trigger + "\n" + extra
            + "    effects: [{type: flight" + options + "}]\n";
    }

    private List<String> errors(String text) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("wings", "wings.yml", yaml(text)));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    private Effect effect() {
        return types.effects().find(Flight.ID).orElseThrow();
    }

    @Test
    void flightLoadsOnlyUnderIntervalWithNoChanceCooldownOrConditions() throws Exception {
        TriggerBinding binding = parser.parse("wings", "wings.yml", yaml(file(BuiltInTriggers.INTERVAL, "",
            ", worlds: [world, 'sky*'], regions: [spawn, 'world:market'], enemy-radius: 0, warning: 0s")))
            .entry().triggers().getFirst();

        assertThat(binding.effects()).singleElement().satisfies(use -> assertThat(use.type()).isEqualTo(Flight.ID));
        assertThat(errors(file("melee_hit", "", ""))).containsExactly("triggers[0].effects[0].type is flight, which"
            + " acts only under the trigger interval; move it under trigger: interval.");
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "    chance: 50\n    cooldown: 5s\n", "")))
            .containsExactly(
                "triggers[0].chance is set, but flight must run at each activation of its trigger; remove chance.",
                "triggers[0].cooldown is set, but flight must run at each activation of its trigger; remove"
                    + " cooldown.");
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "    conditions: [{type: sneaking}]\n", "")))
            .contains("triggers[0].conditions is set, but flight must run at each activation of its trigger; remove"
                + " conditions.");
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "", ", worlds: [world]}, {type: flight, worlds: [sky]")))
            .containsExactly("triggers[0].effects[1].type is flight, which the enchantment already holds; keep one"
                + " flight effect in the file.");
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "", "") + "  - trigger: interval\n"
            + "    effects: [{type: flight}]\n")).containsExactly("triggers[1].effects[0].type is flight, which the"
                + " enchantment already holds; keep one flight effect in the file.");
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "", ", enemy-radius: 65"))).hasSize(1);
        assertThat(errors(file(BuiltInTriggers.INTERVAL, "", ", warning: 31s"))).hasSize(1);
        assertThat(effect().onGenerated()).isFalse();
        assertThat(effect().everyTime()).isTrue();
        assertThat(effect().description()).contains("only under the trigger interval");
    }

    @Test
    void theOptionsMakeTheAreaOfEachCheck() throws Exception {
        TriggerBinding listed = parser.parse("wings", "wings.yml", yaml(file(BuiltInTriggers.INTERVAL, "",
            ", worlds: [world, 'sky*'], regions: [spawn]"))).entry().triggers().getFirst();
        TriggerBinding bare = parser.parse("wings", "wings.yml", yaml(file(BuiltInTriggers.INTERVAL, "", "")))
            .entry().triggers().getFirst();
        Player player = AuraRig.mob(Player.class, "Steve");

        Activation activation = new Activation(BuiltInTriggers.INTERVAL, player, "wings", 1, null);
        assertThat(TestActivations.unchanged(activation,
            () -> effect().apply(activation, listed.effects().getFirst().options()))).isTrue();
        Activation second = new Activation(BuiltInTriggers.INTERVAL, player, "wings", 1, null);
        effect().apply(second, bare.effects().getFirst().options());

        assertThat(areas).containsExactly(
            new Protection.FlightArea(WorldMatcher.of(List.of("world", "sky*")), List.of("spawn")),
            new Protection.FlightArea(null, List.of()));
        assertThat(TestActivations.notes(activation)).containsExactly("No flight: not here.");
    }

    @Test
    void onlyAPlayerFlies() {
        LivingEntity zombie = AuraRig.mob(LivingEntity.class, "Zombie");
        Activation activation = new Activation(BuiltInTriggers.INTERVAL, zombie, "wings", 1, null);

        assertThat(TestActivations.unchanged(activation, () -> effect().apply(activation, Options.NONE))).isTrue();
        assertThat(TestActivations.notes(activation)).containsExactly("Only a player flies.");
        assertThat(Duration.ofSeconds(3)).isEqualTo(Flight.WARNING.fallback());
    }
}
