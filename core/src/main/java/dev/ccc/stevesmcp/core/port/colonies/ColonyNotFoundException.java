package dev.ccc.stevesmcp.core.port.colonies;

/** No colony has this id (it may have been abandoned since the id was read). */
public final class ColonyNotFoundException extends RuntimeException {

    private final int colonyId;

    public ColonyNotFoundException(int colonyId) {
        super("no colony with id " + colonyId);
        this.colonyId = colonyId;
    }

    public int colonyId() {
        return colonyId;
    }
}
