package com.krikbuzz.core;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/**
 * Sends items to ONE client, in seq order, with no gaps and no duplicates.
 * Replay and live delivery are the same code: "send everything after my cursor".
 */
public final class CursorSender<T> {
    private final LongFunction<List<T>> readAfter; // next batch with seq > cursor, ascending
    private final ToLongFunction<T> seqOf;
    private final Consumer<T> send;
    private final Executor executor;
    private final Consumer<RuntimeException> onError;
    private final AtomicInteger pending = new AtomicInteger();
    private long cursor; // only touched by the single running drain

    public CursorSender(long since, LongFunction<List<T>> readAfter, ToLongFunction<T> seqOf,
                        Consumer<T> send, Executor executor, Consumer<RuntimeException> onError) {
        this.cursor = since;
        this.readAfter = readAfter;
        this.seqOf = seqOf;
        this.send = send;
        this.executor = executor;
        this.onError = onError;
    }

    /** Call on connect and whenever new items may exist. Safe to call from any thread. */
    public void signal() {
        // Only the caller that moves the counter from 0 starts a drain.
        if (pending.getAndIncrement() == 0) executor.execute(this::drain);
    }

    private void drain() {
        try {
            int seen = pending.get();
            while (seen != 0) {
                List<T> batch = readAfter.apply(cursor);
                while (!batch.isEmpty()) {
                    for (T item : batch) {
                        long seq = seqOf.applyAsLong(item);
                        if (seq <= cursor) continue;
                        send.accept(item);
                        cursor = seq;
                    }
                    batch = readAfter.apply(cursor);
                }
                // If signals arrived while we were reading, go round again.
                seen = pending.addAndGet(-seen);
            }
        } catch (RuntimeException e) {
            onError.accept(e); // the client reconnects with its last seq
        }
    }
}
