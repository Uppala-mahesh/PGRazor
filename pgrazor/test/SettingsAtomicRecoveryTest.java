package dev.pgrazor;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;

public final class SettingsAtomicRecoveryTest {
    private static final class Store {
        final Path destination, pending;
        boolean dropCommit, aborted, failDirectorySync;
        int replacements, directorySyncs;
        Store(Path parent) {
            destination = parent.resolve("settings.properties");
            pending = parent.resolve("settings.properties.new");
        }
        FileOutputStream start() throws IOException { return new FileOutputStream(pending.toFile()); }
        FileInputStream open() throws IOException { return new FileInputStream(destination.toFile()); }
        void finish(FileOutputStream out) {
            try {
                out.close();
                if (!dropCommit) {
                    Files.move(pending, destination, StandardCopyOption.ATOMIC_MOVE,
                               StandardCopyOption.REPLACE_EXISTING);
                    replacements++;
                }
            } catch(IOException error) { throw new UncheckedIOException(error); }
        }
        void abort(FileOutputStream out) {
            try { out.close(); Files.deleteIfExists(pending); aborted = true; }
            catch (IOException error) { throw new UncheckedIOException(error); }
        }
        void syncParent() throws IOException {
            directorySyncs++;
            if (failDirectorySync) throw new IOException("injected directory sync error");
        }
        void write(Properties snapshot) throws IOException {
            SettingsWriter.writeAtomically(snapshot, this::start, this::finish, this::abort, this::open, this::syncParent);
        }
        String read() throws IOException {
            Properties p = new Properties();
            try (InputStream in = open()) { p.load(in); }
            return p.getProperty("color");
        }
    }
    private static Properties value(String s) {
        Properties p = new Properties(); p.setProperty("color", s); return p;
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("settings-atomic-recovery");
        Store fixture = new Store(directory);
        try {
            fixture.write(value("blue"));
            Properties descriptorFailure = new Properties() {
                @Override public void store(OutputStream out, String comments) throws IOException {
                    super.store(out, comments);
                    out.close(); // Inject failed descriptor sync after serialization.
                }
            };
            descriptorFailure.setProperty("color", "red");
            if (!"rename".equals(args[0])) {
                try {
                    fixture.write(descriptorFailure);
                    throw new AssertionError("Descriptor failure reported success");
                } catch (IOException expected) {}
                check(fixture.aborted && "blue".equals(fixture.read()), "Failed sync replaced committed state");
            }
            fixture.dropCommit = true;
            try {
                fixture.write(value("red"));
                throw new AssertionError("Ignored replacement failure reported success");
            } catch (IOException expected) {}
            check("blue".equals(fixture.read()), "Last committed state not recoverable");
            fixture.dropCommit = false;
            fixture.write(value("green"));
            check("green".equals(fixture.read()), "A subsequent save did not recover");
            fixture.aborted = false;
            fixture.failDirectorySync = true;
            try {
                fixture.write(value("yellow"));
                throw new AssertionError("Directory sync failure reported success");
            } catch (IOException expected) {
                check(expected.getMessage().contains("durability"), "Directory failure did not explain durability");
            }
            check(!fixture.aborted && "yellow".equals(fixture.read()), "Cannot roll back a visible rename");
            fixture.failDirectorySync = false;
            fixture.write(value("purple"));
            check("purple".equals(fixture.read()), "A subsequent directory sync did not recover");
            java.util.List<IOException> reported = new java.util.ArrayList<>();
            SettingsWriter writer = new SettingsWriter(Runnable::run, fixture::write, reported::add);
            fixture.failDirectorySync = true;
            int previous = fixture.replacements;
            writer.submit(value("orange"));
            for (int retry = 0; retry < 2; retry++) {
                try { writer.flush(5000); throw new AssertionError("Failure lost while retrying"); }
                catch(SettingsWriter.CommittedButUnconfirmed expected) {}
            }
            check(fixture.replacements == previous+1 && reported.size()==1, "Retry rewrote or re-reported");
            fixture.failDirectorySync = false;
            writer.flush(5000);
            check(fixture.replacements == previous+1 && "orange".equals(fixture.read()), "Retry rebuilt settings");
            fixture.failDirectorySync = true;
            writer.submit(value("white"));
            check(reported.size() == 2, "Successful sync did not clear report latch");
            System.out.println("PASS file sync, ignored replacement, unconfirmed directory sync, and recovery");
        } finally {
            Files.deleteIfExists(fixture.pending);
            Files.deleteIfExists(fixture.destination);
            Files.deleteIfExists(directory);
        }
    }
}
