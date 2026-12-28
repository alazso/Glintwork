package so.alaz.glintwork.api.relation;

/** One relation source Glintwork asks. Implemented by Glintwork. */
public interface RelationRegistration {

    /** The source. */
    RelationSource source();

    /** Whether Glintwork still asks it: it was not unregistered, and neither its plugin nor Glintwork disabled. */
    boolean isRegistered();

    /** Removes the source and logs one line; does nothing when it is no longer registered. Any thread. */
    void unregister();
}
