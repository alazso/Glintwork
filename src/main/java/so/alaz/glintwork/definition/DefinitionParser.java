package so.alaz.glintwork.definition;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Condition;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineType;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.glintwork.engine.TypeRegistry;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.YamlFolder;

/**
 * Turns one definition file into an {@link EnchantmentDefinition}, or into the errors of the file. A file with an
 * error gives no definition: every value that is not accepted, every key the format does not have and every
 * unknown engine type, group, category or slot is an error with the path of the key and a fix. The keys beside a
 * type that is not known are not checked, because their names depend on the type.
 *
 * <p>An effect that names the triggers it acts under is an error under any other trigger, and an effect that
 * refuses generated events is an error under a trigger with {@code on-generated: true}. A {@code damage_taken}
 * entry whose every effect changes the hit or heals the wearer gets {@link TriggerBinding#defends()}. Each parse
 * runs with its vocabulary as the one {@link Vocabulary#parsing()} gives.
 *
 * <p>Thread-safe when the registries and the vocabulary supplier are.
 */
public final class DefinitionParser {

    /** The key that holds the layout version of a definition file. */
    public static final String VERSION_KEY = "config-version";

    /** The layout version this build reads. */
    public static final int VERSION = 1;

    /** The chance of a trigger to activate, in percent. */
    public static final Option<Scaled> CHANCE = Option.optional("chance", OptionTypes.scaled(0, 100),
        Scaled.constant(100), "The chance to activate, in percent.");

    /** The time before the same player can activate a trigger again. */
    public static final Option<Duration> COOLDOWN = Option.optional("cooldown", OptionTypes.duration(), Duration.ZERO,
        "The time before the same player can activate it again.");

    /** Whether an event Glintwork caused activates a trigger. */
    public static final Option<Boolean> ON_GENERATED = Option.optional("on-generated", OptionTypes.bool(), false,
        "Whether damage, block breaks and other events Glintwork caused activate it.");

    private static final OptionSchema TRIGGER = OptionSchema.of(CHANCE, COOLDOWN, ON_GENERATED);
    private static final OptionType<Integer> MAX_LEVEL = OptionTypes.integer(1, 255);
    private static final List<String> ROOT_KEYS = List.of(VERSION_KEY, "id", "enabled", "max-level", "groups", "slots",
        "categories", "conflicts", "triggers", "passive", "mechanic");
    private static final List<String> TRIGGER_KEYS = List.of("trigger", "conditions", "effects");

    private final EngineTypes types;
    private final Supplier<Vocabulary> vocabulary;

    /**
     * @param types the registries a file may name types from, read at each parse
     * @param vocabulary gives the groups and categories a file may name, asked once for each parse
     */
    public DefinitionParser(EngineTypes types, Supplier<Vocabulary> vocabulary) {
        this.types = Objects.requireNonNull(types, "types");
        this.vocabulary = Objects.requireNonNull(vocabulary, "vocabulary");
    }

    /**
     * Parses one file, as {@link YamlFolder.ReportingParser} asks.
     *
     * @param id the file name without {@code .yml}, which is the id of the enchantment
     * @param fileName the name of the file
     * @param yaml the parsed file
     * @throws ConfigLoadException when the file has an error, with every error as a {@link ConfigProblem}
     */
    public YamlFolder.Parsed<EnchantmentDefinition> parse(String id, String fileName, YamlConfiguration yaml)
        throws ConfigLoadException {
        Vocabulary names = vocabulary.get();
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        return Vocabulary.during(names, () -> new Run(id, reader, names).parse());
    }

    private record Scope(ConfigReader reader, Collection<String> keys) {
    }

    private final class Run {

        private final String id;
        private final ConfigReader reader;
        private final Vocabulary names;
        private final List<Scope> scopes = new ArrayList<>();
        private final List<String> unresolved = new ArrayList<>();

        Run(String id, ConfigReader reader, Vocabulary names) {
            this.id = id;
            this.reader = reader;
            this.names = names;
        }

        YamlFolder.Parsed<EnchantmentDefinition> parse() throws ConfigLoadException {
            List<String> rootKeys = new ArrayList<>(ROOT_KEYS);
            scopes.add(new Scope(reader, rootKeys));
            reader.value(VERSION_KEY);
            checkId();
            Boolean enabled = reader.value("enabled") == null ? Boolean.TRUE
                : OptionTypes.bool().read(reader, "enabled");
            Integer maxLevel = required(reader, "max-level", MAX_LEVEL);
            Set<String> groups = names("groups", "an item group", names.groups());
            if (groups != null && groups.isEmpty()) {
                reader.error("groups", "is missing", "add at least one item group, such as [sword]");
            }
            Set<String> slotNames = names("slots", "a slot", Slot.ids());
            Set<String> categories = names("categories", "a category", names.categories());
            Set<String> conflicts = conflicts();

            boolean hasTriggers = reader.value("triggers") != null;
            boolean hasPassive = reader.value("passive") != null;
            boolean hasMechanic = reader.value("mechanic") != null;
            List<TriggerBinding> triggers = List.of();
            List<TypeUse> passives = List.of();
            TypeUse mechanic = null;
            if (hasMechanic && (hasTriggers || hasPassive)) {
                reader.error("mechanic", "cannot be set together with " + (hasTriggers ? "triggers" : "passive"),
                    "remove one of the two");
            } else if (hasMechanic) {
                mechanic = mechanic(rootKeys);
            } else if (hasTriggers || hasPassive) {
                triggers = hasTriggers ? triggers() : List.of();
                passives = hasPassive ? passives() : List.of();
            } else {
                reader.error("triggers", "is missing", "add triggers, passive, or a mechanic with its type");
            }

            Strict.rejectLostKeys(reader);
            rejectUnknownKeys();
            List<ConfigProblem> problems = reader.problems().stream()
                .map(problem -> new ConfigProblem(problem.file(), problem.path(), ConfigProblem.Severity.ERROR,
                    problem.message(), problem.fix()))
                .toList();
            if (!problems.isEmpty()) {
                throw ConfigLoadException.withProblems(
                    String.join(" ", problems.stream().map(ConfigProblem::message).toList()), problems);
            }
            Set<Slot> slots = new LinkedHashSet<>();
            slotNames.forEach(name -> slots.add(Slot.find(name).orElseThrow()));
            return new YamlFolder.Parsed<>(
                new EnchantmentDefinition(id, enabled, maxLevel, groups, slots, categories, conflicts, triggers, passives,
                    mechanic),
                List.of());
        }

        private void checkId() {
            if (!Ids.valid(id)) {
                reader.error("the file name without .yml is the id of the enchantment and must be " + Ids.EXPECTED
                    + ", such as sticky_shot.yml; rename the file.");
            }
            Object declared = reader.value("id");
            if (declared != null && !id.equals(declared)) {
                reader.error("id", "is " + ConfigReader.describe(declared) + ", which differs from the file name",
                    "set it to " + id + " or remove it");
            }
        }

        private @Nullable Set<String> conflicts() {
            Set<String> conflicts = names("conflicts", "an enchantment id", null);
            if (conflicts != null && conflicts.contains(id)) {
                reader.error("conflicts", "lists " + id + ", the enchantment of this file", "remove it");
            }
            return conflicts;
        }

        /**
         * The texts at {@code path} without repeats, each checked against {@code known}, or against the form of an
         * id when {@code known} is {@code null}.
         */
        private @Nullable Set<String> names(String path, String noun, @Nullable Collection<String> known) {
            boolean isList = reader.value(path) instanceof List<?>;
            List<String> texts = OptionTypes.list(reader, path, "a list");
            if (texts == null) {
                return null;
            }
            Set<String> names = new LinkedHashSet<>();
            boolean failed = false;
            for (int index = 0; index < texts.size(); index++) {
                String name = texts.get(index);
                String at = isList ? path + "[" + index + "]" : path;
                if (known == null && !Ids.valid(name)) {
                    reader.error(at, "is \"" + name + "\", which is not " + noun, "write it as " + Ids.EXPECTED);
                    failed = true;
                } else if (known != null && !known.contains(name)) {
                    reader.error(at, "is \"" + name + "\", which is not " + noun, Suggest.fix(name, known));
                    failed = true;
                } else {
                    names.add(name);
                }
            }
            return failed ? null : names;
        }

        private List<TriggerBinding> triggers() {
            List<TriggerBinding> bindings = new ArrayList<>();
            List<ConfigReader> entries = reader.sections("triggers");
            if (entries.isEmpty() && reader.value("triggers") instanceof List<?> list && list.isEmpty()) {
                reader.error("triggers", "has no entry", "add an entry with trigger and effects");
            }
            Set<String> held = new HashSet<>();
            for (ConfigReader entry : entries) {
                List<String> keys = new ArrayList<>(TRIGGER_KEYS);
                keys.addAll(TRIGGER.names());
                scopes.add(new Scope(entry, keys));
                EngineType trigger = type(entry, "trigger", types.triggers());
                Options common = TRIGGER.read(entry, "");
                Options options = Options.NONE;
                if (trigger != null) {
                    keys.addAll(trigger.options().names());
                    options = trigger.options().read(entry, "");
                }
                List<TypeUse> conditions = uses(entry, "conditions", types.conditions(), (use, type) -> {
                    if (type instanceof Condition condition) {
                        only(use, type, "holds", condition.triggers(), trigger);
                    }
                });
                boolean generated = common.get(ON_GENERATED);
                boolean[] refused = {false};
                String[] everyTime = {null};
                List<TypeUse> effects = uses(entry, "effects", types.effects(), (use, type) -> {
                    if (!(type instanceof Effect effect)) {
                        return;
                    }
                    if (effect.everyTime()) {
                        if (everyTime[0] == null) {
                            everyTime[0] = type.id();
                        }
                        if (!held.add(type.id())) {
                            use.error("type", "is " + type.id() + ", which the enchantment already holds",
                                "keep one " + type.id() + " effect in the file");
                        }
                    }
                    only(use, type, "acts", effect.triggers(), trigger);
                    if (generated && !effect.onGenerated() && !refused[0]) {
                        refused[0] = true;
                        entry.error("on-generated", "is true, but " + type.id()
                            + " never runs on an event an enchantment caused", "remove on-generated");
                    }
                });
                if (everyTime[0] != null) {
                    for (String gate : List.of("conditions", "chance", "cooldown")) {
                        if (entry.value(gate) != null) {
                            entry.error(gate, "is set, but " + everyTime[0] + " must run at each activation of its"
                                + " trigger", "remove " + gate);
                        }
                    }
                }
                if (effects.isEmpty() && !(entry.value("effects") instanceof List<?> list && !list.isEmpty())) {
                    entry.error("effects", entry.value("effects") == null ? "is missing" : "has no entry",
                        "add at least one effect with its type");
                }
                if (trigger != null) {
                    bindings.add(new TriggerBinding(trigger.id(), common.get(CHANCE), common.get(COOLDOWN),
                        common.get(ON_GENERATED), defends(trigger, effects), options, conditions, effects));
                }
            }
            return bindings;
        }

        /**
         * Reports the use {@code use} of {@code type} when {@code type} may be used only under the triggers
         * {@code allowed} and {@code trigger} is not one of them.
         *
         * @param verb what the type does under its triggers, such as {@code acts}
         */
        private static void only(ConfigReader use, EngineType type, String verb, Set<String> allowed,
                                 @Nullable EngineType trigger) {
            if (trigger == null || allowed.isEmpty() || allowed.contains(trigger.id())) {
                return;
            }
            List<String> sorted = allowed.stream().sorted().toList();
            use.error("type", "is " + type.id() + ", which " + verb + " only under the "
                    + (sorted.size() == 1 ? "trigger " : "triggers ") + String.join(", ", sorted),
                sorted.size() == 1 ? "move it under trigger: " + sorted.getFirst()
                    : "move it under one of the triggers " + String.join(", ", sorted));
        }

        /**
         * Whether a binding of {@code trigger} with {@code effects} defends the wearer: the trigger is
         * {@code damage_taken} and every effect changes the hit or heals the wearer.
         */
        private boolean defends(EngineType trigger, List<TypeUse> effects) {
            if (!BuiltInTriggers.DAMAGE_TAKEN.equals(trigger.id()) || effects.isEmpty()) {
                return false;
            }
            for (TypeUse use : effects) {
                Effect effect = types.effects().find(use.type()).orElse(null);
                if (effect == null || (effect.stage() != Effect.Stage.EVENT
                    && !BuiltInEffects.healsTheActor(effect, use.options()))) {
                    return false;
                }
            }
            return true;
        }

        private List<TypeUse> passives() {
            List<TypeUse> passives = uses(reader, "passive", types.passives(), (use, type) -> { });
            if (passives.isEmpty() && !(reader.value("passive") instanceof List<?> list && !list.isEmpty())) {
                reader.error("passive", "has no entry", "add an entry with its type");
            }
            return passives;
        }

        /**
         * The uses in the list at {@code path}.
         *
         * @param check runs for each use whose type is known, with the reader of its entry
         */
        private List<TypeUse> uses(ConfigReader owner, String path, TypeRegistry<? extends EngineType> registry,
                                   BiConsumer<ConfigReader, EngineType> check) {
            List<TypeUse> uses = new ArrayList<>();
            for (ConfigReader entry : owner.sections(path)) {
                List<String> keys = new ArrayList<>(List.of("type"));
                scopes.add(new Scope(entry, keys));
                EngineType type = type(entry, "type", registry);
                if (type != null) {
                    keys.addAll(type.options().names());
                    uses.add(new TypeUse(type.id(), type.options().read(entry, "")));
                    check.accept(entry, type);
                }
            }
            return uses;
        }

        private @Nullable TypeUse mechanic(List<String> rootKeys) {
            if (!reader.isSection("mechanic")) {
                reader.error("mechanic", "is " + ConfigReader.describe(reader.value("mechanic"))
                    + ", which is not a group of keys", "put type and the options of the mechanic beneath it");
                return null;
            }
            rootKeys.add("type");
            EngineType type = type(reader, "mechanic.type", types.mechanics());
            if (type == null) {
                return null;
            }
            rootKeys.addAll(type.options().names());
            return new TypeUse(type.id(), type.options().read(reader, "mechanic."));
        }

        private @Nullable EngineType type(ConfigReader from, String path,
                                          TypeRegistry<? extends EngineType> registry) {
            String chosen = required(from, path, OptionTypes.choice(registry.noun(), registry::ids));
            EngineType type = chosen == null ? null : registry.find(chosen).orElse(null);
            if (type == null) {
                String failed = reader.problems().getLast().path();
                unresolved.add(failed.substring(0, failed.lastIndexOf('.') + 1));
            }
            return type;
        }

        private <T> @Nullable T required(ConfigReader from, String path, OptionType<T> type) {
            if (from.value(path) == null) {
                from.error(path, "is missing", "add " + type.expected());
                return null;
            }
            return type.read(from, path);
        }

        private void rejectUnknownKeys() {
            List<String> failed = new ArrayList<>(unresolved);
            reader.problems().stream().map(ConfigProblem::path).filter(Objects::nonNull)
                .forEach(path -> failed.add(path + "."));
            for (Scope scope : List.copyOf(scopes)) {
                for (String unread : scope.reader().unreadKeys()) {
                    if (failed.stream().anyMatch(unread::startsWith)) {
                        continue;
                    }
                    String key = unread.substring(unread.lastIndexOf('.') + 1);
                    List<String> known = new ArrayList<>(scope.keys());
                    known.addAll(OptionTypes.SCALED_KEYS);
                    String closest = Suggest.closest(key, known);
                    reader.error(unread, "is not a key a definition has",
                        closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
                }
            }
        }
    }
}
