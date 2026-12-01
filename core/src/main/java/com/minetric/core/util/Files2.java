package com.minetric.core.util;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;

/** Writing files so a crash never leaves half of one, readable by the server's user only. */
public final class Files2 {

    private Files2() {
    }

    /** Writes through a temporary file then moves it in place, so a crash never leaves half a file. */
    public static void writeAtomically(Path file, byte[] content, boolean ownerOnly) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(temporary, content);
        if (ownerOnly) ownerOnly(temporary);
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException error) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Readable by the server's user only, where the file system has such permissions (not on Windows). */
    public static void ownerOnly(Path file) {
        try {
            Files.setPosixFilePermissions(file, EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
        }
        catch (UnsupportedOperationException | IOException error) {
            // no POSIX permissions here
        }
    }
}
