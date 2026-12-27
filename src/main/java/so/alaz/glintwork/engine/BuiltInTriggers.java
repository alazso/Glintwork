package so.alaz.glintwork.engine;

import java.util.List;

/** The triggers that ship with the plugin. */
public final class BuiltInTriggers {

    /** The holder hits an entity in melee. */
    public static final String MELEE_HIT = "melee_hit";
    /** The wearer takes damage. */
    public static final String DAMAGE_TAKEN = "damage_taken";
    /** The holder launches a projectile. */
    public static final String PROJECTILE_LAUNCH = "projectile_launch";
    /** A projectile the holder launched hits an entity or a block. */
    public static final String PROJECTILE_HIT = "projectile_hit";
    /** A projectile the holder shot reaches a friend of the holder, once per friend and shot. */
    public static final String PROJECTILE_FRIEND = "projectile_friend";
    /** The holder digs a block and no plugin cancelled the break. */
    public static final String BLOCK_MINED = "block_mined";
    /** The holder breaks a block. */
    public static final String BLOCK_BREAK = "block_break";
    /** A block the holder broke drops its items. */
    public static final String BLOCK_DROP = "block_drop";
    /**
     * The holder right-clicks a block with the item, including a block that answers the click such as a chest or a
     * door, and no plugin denied the use.
     */
    public static final String BLOCK_USE = "block_use";
    /**
     * The holder starts to dig a block with the item in the main hand, and no plugin cancelled the hit. A player in
     * creative mode, and a hit in adventure or spectator mode on a block the item may not break, start nothing.
     */
    public static final String BLOCK_DAMAGE = "block_damage";
    /**
     * A player holder kills a living entity other than an armor stand or a mannequin. Its effects that act on the world
     * wait until the death stands.
     */
    public static final String KILL = "kill";
    /**
     * The wearer dies; an armor stand or a mannequin starts nothing. Its effects that act on the world wait until the
     * death stands.
     */
    public static final String DEATH = "death";
    /** The holder reels in a fishing rod. */
    public static final String FISH = "fish";
    /**
     * Once a second while a player wears or holds the item in a slot where it is active; mobs, armor stands and
     * mannequins start nothing.
     */
    public static final String INTERVAL = "interval";

    /** How often the hits of the projectiles of one shot may start an enchantment: hit, projectile or shot. */
    public static final Option<String> PER_HIT = Option.optional("per",
        OptionTypes.choice("hit, projectile or shot", () -> List.of("hit", "projectile", "shot")), "hit",
        "How often a hit may start the enchantment: hit, for every hit; projectile, once for each projectile; shot,"
            + " once, and only for the projectile the shot began with, so the side arrows of Multishot and the extra"
            + " arrows of MultiArrow never start it.");
    /** How often the launches of the projectiles of one shot may start an enchantment: projectile or shot. */
    public static final Option<String> PER_LAUNCH = Option.optional("per",
        OptionTypes.choice("projectile or shot", () -> List.of("projectile", "shot")), "projectile",
        "How often a launch may start the enchantment: projectile, for every projectile; shot, only for the"
            + " projectile the shot began with, such as the middle arrow of Multishot.");
    /** How often the friends the projectiles of one shot reach may start an enchantment: hit, projectile or shot. */
    public static final Option<String> PER_FRIEND = Option.optional("per",
        OptionTypes.choice("hit, projectile or shot", () -> List.of("hit", "projectile", "shot")), "hit",
        "How often a friend a projectile reaches may start the enchantment: hit, for every friend reached;"
            + " projectile, once for each projectile; shot, once, and only for the projectile the shot began with."
            + " Each friend is reached at most once per shot whatever this says.");

    private BuiltInTriggers() {
    }

    /** Registers every built-in trigger in {@code triggers}. */
    public static void register(TypeRegistry<EngineType> triggers) {
        triggers.register(TypeSpec.of(MELEE_HIT, "The holder hits an entity in melee."));
        triggers.register(TypeSpec.of(DAMAGE_TAKEN, "The wearer takes damage."));
        triggers.register(new TypeSpec(PROJECTILE_LAUNCH, "The holder launches a projectile.",
            OptionSchema.of(PER_LAUNCH)));
        triggers.register(new TypeSpec(PROJECTILE_HIT, "A projectile the holder launched hits an entity or a block.",
            OptionSchema.of(PER_HIT)));
        triggers.register(new TypeSpec(PROJECTILE_FRIEND, "A projectile the holder shot reaches a friend, a player on"
            + " the holder's team, once per friend and shot. The projectile does the friend no harm.",
            OptionSchema.of(PER_FRIEND)));
        triggers.register(TypeSpec.of(BLOCK_BREAK, "The holder breaks a block."));
        triggers.register(TypeSpec.of(BLOCK_DROP, "A block the holder broke drops its items."));
        triggers.register(TypeSpec.of(BLOCK_MINED, "The holder digs a block and no plugin cancelled the break."));
        triggers.register(TypeSpec.of("interact", "The holder uses the item on a block or in the air."));
        triggers.register(TypeSpec.of(BLOCK_USE, "The holder right-clicks a block with the item, including a block that"
            + " answers the click such as a chest or a door, and no plugin denied the use."));
        triggers.register(TypeSpec.of(BLOCK_DAMAGE, "The holder starts to dig a block with the item in the main hand,"
            + " and no plugin cancelled the hit. A player in creative mode, and a hit in adventure or spectator mode"
            + " on a block the item may not break, start nothing."));
        triggers.register(TypeSpec.of(KILL, "A player holder kills a living entity other than an armor stand or a"
            + " mannequin. Effects that act on the world wait until the death stands."));
        triggers.register(TypeSpec.of(DEATH, "The wearer dies. An armor stand or a mannequin starts nothing. Effects"
            + " that act on the world wait until the death stands."));
        triggers.register(TypeSpec.of("equip_change", "The item enters or leaves a slot it is active in."));
        triggers.register(TypeSpec.of("sneak", "The wearer starts or stops sneaking."));
        triggers.register(TypeSpec.of("move_block", "The wearer moves from one block to another."));
        triggers.register(TypeSpec.of(FISH, "The holder reels in a fishing rod."));
        triggers.register(TypeSpec.of(INTERVAL, "Once a second while a player wears or holds the item in a slot where"
            + " it is active. Mobs, armor stands and mannequins start nothing."));
    }
}
