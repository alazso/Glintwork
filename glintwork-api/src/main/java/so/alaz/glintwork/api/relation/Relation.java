package so.alaz.glintwork.api.relation;

/** How one entity stands to another, as a relation source sees them. */
public enum Relation {
    /** On the same side: a harmful effect spares the other, and an ally effect reaches it. */
    FRIENDLY,
    /** Neither friend nor foe, or the source has no view of the pair. */
    NEUTRAL,
    /** On opposing sides. */
    HOSTILE
}
