/*
 * © 2026 Nicolas Baumann (@nbauma109)
 * This project is distributed under the GPLv3 license.
 * This is a Copyleft license that gives the user the right to use,
 * copy and modify the code freely for non-commercial purposes.
 */

package org.jd.gui.util.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class TextReaderTest {

    @TempDir
    Path directory;

    @Test
    void theTextOfAFileIsReadAsUtf8() throws IOException {
        File file = Files.writeString(directory.resolve("notes.txt"), "été\nsecond line").toFile();

        assertThat(TextReader.getText(file)).isEqualTo("été\nsecond line");
    }

    @Test
    void aMissingFileHasNoText() {
        assertThat(TextReader.getText(directory.resolve("missing.txt").toFile())).isEmpty();
    }
}
