// Adapted from aomarai/minecraft-mcp (MIT), core/.../DaemonSchedulers.java
package dev.ccc.stevesmcp.core.http;

import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.util.concurrent.ThreadFactory;

/**
 * Makes every thread that Reactor starts a daemon thread. The MCP SDK's transport starts a session sweeper on a
 * non-daemon scheduler thread that would otherwise outlive the server and keep the JVM from exiting. The mod
 * relocates Reactor, so this affects only our own copy.
 */
public final class DaemonSchedulers {

    private static final Schedulers.Factory DAEMON = new Schedulers.Factory() {
        @Override
        public Scheduler newBoundedElastic(int threadCap, int taskCap, ThreadFactory threads, int ttlSeconds) {
            return Schedulers.Factory.super.newBoundedElastic(threadCap, taskCap, daemon(threads), ttlSeconds);
        }

        @Override
        public Scheduler newParallel(int parallelism, ThreadFactory threads) {
            return Schedulers.Factory.super.newParallel(parallelism, daemon(threads));
        }

        @Override
        public Scheduler newSingle(ThreadFactory threads) {
            return Schedulers.Factory.super.newSingle(daemon(threads));
        }
    };

    private DaemonSchedulers() {
    }

    /** Idempotent. Call before anything creates a Reactor scheduler. */
    public static void install() {
        Schedulers.setFactory(DAEMON);
    }

    private static ThreadFactory daemon(ThreadFactory delegate) {
        return runnable -> {
            Thread thread = delegate.newThread(runnable);
            thread.setDaemon(true);
            return thread;
        };
    }
}
