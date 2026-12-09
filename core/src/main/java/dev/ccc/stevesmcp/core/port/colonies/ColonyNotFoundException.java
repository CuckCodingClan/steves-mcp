package dev.ccc.stevesmcp.core.port.colonies;

/** No colony has this id (it may have been abandoned since the id was read). */
public final class ColonyNotFoundException extends RuntimeException {

    private final int colonyId;

    public ColonyNotFoundException(int colonyId) {
        super("no colony with id " + colonyId);
        this.colonyId = colonyId;
    }

    /** The id exists in several dimensions and the caller did not say which. */
    public static ColonyNotFoundException ambiguous(int colonyId, java.util.List<String> dimensions) {
        return new ColonyNotFoundException(colonyId, "colony id " + colonyId + " exists in several dimensions ("
                + String.join(", ", dimensions) + "); pass dimension");
    }

    private ColonyNotFoundException(int colonyId, String message) {
        super(message);
        this.colonyId = colonyId;
    }

    public int colonyId() {
        return colonyId;
    }
}
