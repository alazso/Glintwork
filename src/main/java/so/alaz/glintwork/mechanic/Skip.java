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
    WRONG_TOOL,
    /** It is a crop that is not grown, or a block {@link Crops} never counts as grown. */
    NOT_GROWN,
    /** The block on top of it is not air. */
    COVERED,
    /** A block hangs on one of its four sides, such as a wall torch, a ladder or a vine. */
    ATTACHED,
    /** A hoe does not turn it into farmland. */
    NOT_TILLABLE
}
