package dev.ccc.stevesmcp.mod;

import dev.ccc.stevesmcp.core.CallAwaiter;
import dev.ccc.stevesmcp.core.GameThread;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/**
 * Runs core's reads on the server thread. Waits at most the timeout; a read that has not started by then is
 * cancelled and never runs.
 */
public final class NeoForgeGameThread implements GameThread {

    private final MinecraftServer server;

    public NeoForgeGameThread(MinecraftServer server) {
        this.server = server;
    }

    @Override
    public <T> T call(Callable<T> task, Duration timeout) throws Exception {
        if (server.isSameThread()) {
            return task.call();
        }
        CompletableFuture<T> future = new CompletableFuture<>();
        server.execute(() -> {
            // A cancelled future means the caller gave up: do not do the work.
            if (future.isCancelled()) {
                return;
            }
            try {
                future.complete(task.call());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        });
        return CallAwaiter.await(future, timeout);
    }
}
