package dev.ccc.stevesmcp.core;

import java.time.Duration;
import java.util.concurrent.Callable;

/**
 * Runs game reads on the server thread. Implemented by the mod. An implementation waits at most
 * {@code timeout} and throws {@link java.util.concurrent.TimeoutException} when the work did not finish; work that
 * has not started by then must not run later.
 */
public interface GameThread {

    <T> T call(Callable<T> task, Duration timeout) throws Exception;
}
