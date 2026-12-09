package dev.ccc.stevesmcp.core;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Waits for a future within a time budget on an HTTP worker thread. On timeout the future is cancelled, so
 * queued work that has not begun never runs; the caller gets a {@link TimeoutException}.
 */
public final class CallAwaiter {

    private CallAwaiter() {
    }

    public static <T> T await(Future<T> future, Duration timeout) throws Exception {
        long millis = timeout.toMillis();
        try {
            return future.get(millis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new TimeoutException("timed out after " + millis + " ms");
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new InterruptedException("the call was interrupted before it finished");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            throw new IllegalStateException(Objects.toString(cause.getMessage(), cause.getClass().getSimpleName()), cause);
        }
    }
}
