package dev.pgrazor;

import java.io.IOException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Serializes immutable snapshots off the caller thread, coalescing queued changes. */
final class SettingsWriter {
    interface Sink { void write(Properties snapshot) throws IOException; }

    interface OpenOutput { FileOutputStream open() throws IOException; }
    interface OpenInput { FileInputStream open() throws IOException; }
    interface SyncParent { void sync() throws IOException; }

    static final class CommittedButUnconfirmed extends IOException {
        private final SyncParent retry;
        CommittedButUnconfirmed(SyncParent retry, IOException cause) {
            super("Settings committed; directory durability is unconfirmed", cause);
            this.retry = retry;
        }
        void retrySync() throws CommittedButUnconfirmed { confirm(retry); }
    }

    private static void confirm(SyncParent syncParent) throws CommittedButUnconfirmed {
        try { syncParent.sync(); }
        catch (IOException error) { throw new CommittedButUnconfirmed(syncParent, error); }
    }


    static void writeAtomically(Properties snapshot, OpenOutput start,
            Consumer<FileOutputStream> finish, Consumer<FileOutputStream> abort,
            OpenInput reopen, SyncParent syncParent) throws IOException {
        FileOutputStream output = start.open();
        try {
            snapshot.store(output, "PGRazor settings");
            // Android AtomicFile.finishWrite returns void and can log an fsync error.
            // Make that boundary observable by callers before allowing a replacement.
            output.getFD().sync();
            finish.accept(output);
            output = null;
        } finally {
            if (output != null) abort.accept(output);
        }
        // Some Android releases also log failed replacement instead of throwing.
        Properties committed = new Properties();
        try (FileInputStream input = reopen.open()) { committed.load(input); }
        if (!snapshot.equals(committed)) throw new IOException("Settings replacement was not committed");
        confirm(syncParent); // Once visible, retry syncing only; never attempt a rollback here.
    }

    private final Executor executor;
    private final Sink sink;
    private final Consumer<IOException> errors;
    private Properties pending;
    private long submitted, completed;
    private boolean draining;
    private IOException failure;
    private Properties unconfirmedSnapshot;
    private CommittedButUnconfirmed unconfirmed;
    private boolean retryDirectory;

    SettingsWriter(Executor executor, Sink sink, Consumer<IOException> errors) {
        this.executor = executor;
        this.sink = sink;
        this.errors = errors;
    }

    void submit(Properties values) {
        boolean schedule;
        synchronized (this) {
            pending = new Properties();
            pending.putAll(values);
            submitted++;
            schedule = !draining;
            draining = true;
        }
        if (schedule) scheduleDrain();
    }

    private void scheduleDrain() {
        try { executor.execute(this::drain); }
        catch (RuntimeException error) {
            IOException wrapped = new IOException("Settings worker unavailable", error);
            synchronized (this) {
                pending = null;
                retryDirectory = false;
                completed = submitted;
                failure = wrapped;
                draining = false;
                notifyAll();
            }
            report(wrapped);
        }
    }

    private void drain() {
        while (true) {
            Properties snapshot;
            CommittedButUnconfirmed retry;
            long revision;
            synchronized (this) {
                if (pending == null && !retryDirectory) { draining = false; notifyAll(); return; }
                snapshot = pending == null ? unconfirmedSnapshot : pending;
                retry = unconfirmed != null && unconfirmedSnapshot.equals(snapshot) ? unconfirmed : null;
                revision = submitted;
                pending = null;
                retryDirectory = false;
            }
            IOException error = apply(snapshot,retry);
            boolean shouldReport;
            synchronized (this) {
                completed = revision;
                shouldReport = remember(snapshot,error);
                notifyAll();
            }
            if (shouldReport) report(error);
        }
    }

    private IOException apply(Properties snapshot, CommittedButUnconfirmed retry) {
        try {
            if (retry != null) retry.retrySync();
            else sink.write(snapshot);
            return null;
        } catch (IOException problem) { return problem; }
        catch (RuntimeException problem) { return new IOException("Settings write failed", problem); }
    }

    /** Caller must exclude submissions and drain pending writes before a synchronous replacement. */
    synchronized void writeExclusive(Properties values) throws IOException {
        if (completed != submitted || pending != null)
            throw new IOException("Cannot replace settings with a write pending");
        Properties snapshot = new Properties();
        snapshot.putAll(values);
        CommittedButUnconfirmed retry =
            unconfirmed != null && unconfirmedSnapshot.equals(snapshot) ? unconfirmed : null;
        IOException error = apply(snapshot,retry);
        if (remember(snapshot,error)) report(error);
        if (error != null) throw error;
    }

    private boolean remember(Properties snapshot, IOException error) {
        failure = error;
        if (error instanceof CommittedButUnconfirmed) {
            boolean first = unconfirmed == null;
            unconfirmed = (CommittedButUnconfirmed) error;
            unconfirmedSnapshot = snapshot;
            return first;
        }
        if (error == null) {
            unconfirmed = null;
            unconfirmedSnapshot = null;
        }
        return error != null;
    }

    private void report(IOException error) {
        try { errors.accept(error); } catch (RuntimeException ignored) { /* Logging cannot stall writes. */ }
    }

    /** Waits for at least the snapshot current at entry; failures never masquerade as durability. */
    synchronized void flush(long timeoutMillis) throws IOException {
        // One sync-only retry per explicit flush of an already completed unconfirmed revision.
        boolean schedule = false;
        if (failure instanceof CommittedButUnconfirmed && completed == submitted) {
            retryDirectory = true;
            submitted++;
            schedule = !draining;
            draining = true;
        }
        final long target = submitted;
        if (schedule) scheduleDrain();
        long remaining = TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        long before = System.nanoTime();
        while (completed < target) {
            if (remaining <= 0) throw new IOException("Timed out waiting for settings to save");
            try { TimeUnit.NANOSECONDS.timedWait(this, remaining); }
            catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while saving settings", error);
            }
            long now = System.nanoTime();
            remaining -= now - before;
            before = now;
        }
        if (failure instanceof CommittedButUnconfirmed) throw (CommittedButUnconfirmed) failure;
        if (failure != null) throw new IOException("Settings were not saved", failure);
    }
}
