package so.alaz.glintwork.mechanic;

/** Why a block of the block group was left in place. */
public enum Skip {
    /** It holds a block entity, such as a chest. */
    BLOCK_ENTITY,
    /** A block on one of its faces holds a block entity, such as a wall sign. */
    SUPPORTS_BLOCK_ENTITY,
    /** An item frame or a painting hangs on it. */
    HOLDS_HANGING,
    /** Its hardness is below 0, as for bedrock. */
    UNBREAKABLE,
    /** The tool does not harvest it. */
    WRONG_TOOL
}
