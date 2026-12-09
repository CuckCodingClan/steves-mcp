package dev.ccc.stevesmcp.core.port;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** The readers the mod registered. A capability without a reader has no tools. */
public final class Readers {

    private final ServerReader server;

    private Readers(ServerReader server) {
        this.server = server;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Set<Capability> capabilities() {
        EnumSet<Capability> set = EnumSet.noneOf(Capability.class);
        if (server != null) {
            set.add(Capability.SERVER);
        }
        return set;
    }

    public boolean has(Capability capability) {
        return capabilities().contains(capability);
    }

    public Optional<ServerReader> server() {
        return Optional.ofNullable(server);
    }

    public static final class Builder {
        private ServerReader server;

        public Builder server(ServerReader reader) {
            this.server = reader;
            return this;
        }

        public Readers build() {
            return new Readers(server);
        }
    }
}
