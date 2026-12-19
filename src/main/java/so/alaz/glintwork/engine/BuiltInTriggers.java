package so.alaz.glintwork.engine;

/** The triggers that ship with the plugin. */
public final class BuiltInTriggers {

    /** The holder hits an entity in melee. */
    public static final String MELEE_HIT = "melee_hit";
    /** A projectile the holder launched hits an entity or a block. */
    public static final String PROJECTILE_HIT = "projectile_hit";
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

    private BuiltInTriggers() {
    }

    /** Registers every built-in trigger in {@code triggers}. */
    public static void register(TypeRegistry<EngineType> triggers) {
        triggers.register(TypeSpec.of(MELEE_HIT, "The holder hits an entity in melee."));
        triggers.register(TypeSpec.of("damage_taken", "The wearer takes damage."));
        triggers.register(TypeSpec.of("projectile_launch", "The holder launches a projectile."));
        triggers.register(TypeSpec.of(PROJECTILE_HIT, "A projectile the holder launched hits an entity or a block."));
        triggers.register(TypeSpec.of(BLOCK_BREAK, "The holder breaks a block."));
        triggers.register(TypeSpec.of(BLOCK_DROP, "A block the holder broke drops its items."));
        triggers.register(TypeSpec.of(BLOCK_MINED, "The holder digs a block and no plugin cancelled the break."));
        triggers.register(TypeSpec.of("interact", "The holder uses the item on a block or in the air."));
        triggers.register(TypeSpec.of(BLOCK_USE, "The holder right-clicks a block with the item, including a block that"
            + " answers the click such as a chest or a door, and no plugin denied the use."));
        triggers.register(TypeSpec.of("kill", "The holder kills an entity."));
        triggers.register(TypeSpec.of("death", "The wearer dies."));
        triggers.register(TypeSpec.of("equip_change", "The item enters or leaves a slot it is active in."));
        triggers.register(TypeSpec.of("sneak", "The wearer starts or stops sneaking."));
        triggers.register(TypeSpec.of("move_block", "The wearer moves from one block to another."));
        triggers.register(TypeSpec.of("fish", "The holder reels in a fishing rod."));
    }
}
