package org.jd.gui.service.fileloader;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZipFileLoaderProviderTest {
    @Test
    @ResourceLock(Resources.LOCALE)
    void acceptsUppercaseZipExtensionInTurkish(@TempDir Path directory) throws IOException {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            ZipFileLoaderProvider loader = new ZipFileLoaderProvider();
            assertTrue(loader.accept(null, Files.createFile(directory.resolve("archive.ZIP")).toFile()));
            assertFalse(loader.accept(null, Files.createFile(directory.resolve("archive.ZIP.txt")).toFile()));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void rejectsMissingDirectoryAndUnreadableZipFiles(@TempDir Path directory) throws IOException {
        ZipFileLoaderProvider loader = new ZipFileLoaderProvider();
        assertFalse(loader.accept(null, directory.resolve("missing.zip").toFile()));
        assertFalse(loader.accept(null, Files.createDirectory(directory.resolve("directory.zip")).toFile()));

        Path archive = Files.createFile(directory.resolve("unreadable.zip"));
        // Simulate denied read access independently of filesystem permissions and CI privileges.
        File unreadable = new File(archive.toString()) {
            @Override
            public boolean canRead() {
                return false;
            }
        };
        assertFalse(loader.accept(null, unreadable));
    }
}
