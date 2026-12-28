package so.alaz.glintwork.api.relation;

/** Whether Glintwork asks a relation source. */
public enum SourceState {
    /** Glintwork asks it. */
    ON,
    /** Glintwork does not ask it, and it changes nothing, as when its feature is switched off. */
    OFF,
    /**
     * It cannot answer, as when the data behind it failed to load: every relation that no source calls friendly is
     * unknown, so a harmful effect stops and no ally effect reaches, as when scoreboard teams cannot be read.
     */
    FAILED
}
