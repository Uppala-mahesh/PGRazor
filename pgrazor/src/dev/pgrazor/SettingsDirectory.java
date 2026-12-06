package dev.pgrazor;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;

/** Identity of an existing directory, captured before the file replacement. */
final class SettingsDirectory implements SettingsWriter.SyncParent {
    private final File path;
    private final StructStat expected;

    SettingsDirectory(File path) throws IOException {
        if (path == null) throw new IOException("Settings parent is missing");
        this.path = path;
        try {
            expected = Os.stat(path.getPath()); // Deliberately follows legitimate app-data symlinks.
            requireDirectory(expected);
        } catch (ErrnoException error) {
            throw new IOException("Cannot resolve settings directory", error);
        }
    }

    @Override public void sync() throws IOException {
        FileDescriptor opened = null;
        try {
            opened = Os.open(path.getPath(), OsConstants.O_RDONLY | OsConstants.O_CLOEXEC, 0);
            StructStat descriptor = Os.fstat(opened);
            sameDirectory(expected, descriptor);
            sameDirectory(descriptor, Os.stat(path.getPath()));
            Os.fsync(opened);
            sameDirectory(descriptor, Os.stat(path.getPath()));
        } catch (ErrnoException error) {
            throw new IOException("Cannot sync settings directory", error);
        } finally {
            if (opened != null) try { Os.close(opened); }
            catch (ErrnoException ignored) { /* Do not mask sync failure. */ }
        }
    }

    private static void requireDirectory(StructStat value) throws IOException {
        if (!OsConstants.S_ISDIR(value.st_mode)) throw new IOException("Settings parent is not a directory");
    }

    private static void sameDirectory(StructStat expected, StructStat seen) throws IOException {
        requireDirectory(seen);
        if (expected.st_dev != seen.st_dev || expected.st_ino != seen.st_ino)
            throw new IOException("Settings directory changed during replacement or sync");
    }
}
