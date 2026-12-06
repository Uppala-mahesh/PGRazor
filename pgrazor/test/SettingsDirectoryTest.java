package dev.pgrazor;

import android.system.Os;
import android.system.StructStat;
import java.io.File;
import java.io.IOException;

/** Runs the production adapter against fault-injectable Android system-call doubles. */
public final class SettingsDirectoryTest {
    private static void check(boolean result,String reason) {
        if (!result) throw new AssertionError(reason);
    }
    private static void fails(SettingsDirectory dir,String reason) throws Exception {
        try { dir.sync(); throw new AssertionError("Accepted " + reason); }
        catch(IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        File path = new File("/fixture/app-data-symlink");
        SettingsDirectory dir = new SettingsDirectory(path);
        Os.failOpen = true;
        fails(dir,"open failure");
        check(Os.opened == 0 && Os.synced == 0 && Os.closed == 0, "Invalid descriptor used after open error");
        Os.failOpen = false;
        Os.descriptor = new StructStat(1,1,0100600);
        fails(dir,"regular file descriptor");
        Os.descriptor = new StructStat(2,1,0040700);
        fails(dir,"wrong device");
        Os.descriptor = new StructStat(1,2,0040700);
        fails(dir,"wrong inode");
        check(Os.opened == 3 && Os.synced == 0 && Os.closed == 3, "Fsynced wrong identity or leaked descriptor");
        Os.descriptor = Os.named;
        Os.failSync = true;
        fails(dir,"fsync error");
        check(Os.closed == 4, "Descriptor leaked on fsync error");
        Os.failSync = false;
        Os.changeAfterSync = true;
        fails(dir,"pathname changed during sync");
        Os.changeAfterSync = false;
        Os.named = Os.descriptor; // Same resolved inode; symlink is not rejected by open flags.
        dir.sync();
        check(Os.synced == 3 && Os.closed == 6, "Recovery did not sync and close");
        System.out.println("PASS directory open, type, device/inode, fsync and pathname replacement faults");
    }
}
