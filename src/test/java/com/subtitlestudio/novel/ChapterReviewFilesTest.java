package com.subtitlestudio.novel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChapterReviewFilesTest {

    @TempDir
    Path root;

    private Path dir() throws IOException {
        return Files.createDirectories(root.resolve("reviews"));
    }

    /** Creates {@code reviews/<relative>} (relative may include a folder). */
    private void touch(String relative) throws IOException {
        write(relative, "x");
    }

    private void write(String relative, String text) throws IOException {
        Path file = dir().resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private String read(String relative) throws IOException {
        return Files.readString(root.resolve("reviews").resolve(relative), StandardCharsets.UTF_8);
    }

    private List<String> names(String relativeFolder) throws IOException {
        Path folder = root.resolve("reviews").resolve(relativeFolder);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(folder)) {
            return s.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private ChapterReviewFiles files() {
        return new ChapterReviewFiles(root.resolve("reviews"));
    }

    @Test
    void newestByKey() throws IOException {
        touch("BH/review-BH--ch-7--2026-11-24.md");
        touch("BH/review-BH--ch-7--2026-11-25.md");
        touch("BH/review-BH--ch-7--2026-11-25-v2.md");
        touch("BH/review-BH--ch-70--2026-11-26.md");
        touch("BHX/review-BHX--ch-7--2026-12-01.md");

        assertThat(files().newest("BH", "ch-7")).hasValueSatisfying(
                p -> assertThat(p.getFileName().toString()).isEqualTo("review-BH--ch-7--2026-11-25-v2.md"));
    }

    @Test
    void newestReadsFromTheProfileFolder() throws IOException {
        touch("P/review-P--ch-2--2026-11-23.md");
        touch("P/review-P--ch-2--2026-11-24.md");
        touch("review-P--ch-2--2026-12-01.md"); // left flat: ignored

        assertThat(files().newest("P", "ch-2")).hasValueSatisfying(p -> {
            assertThat(p.getParent().getFileName().toString()).isEqualTo("P");
            assertThat(p.getFileName().toString()).isEqualTo("review-P--ch-2--2026-11-24.md");
        });
    }

    @Test
    void newestEmptyWhenNoFileOrNoFolder() throws IOException {
        assertThat(files().newest("P", "ch-5")).isEmpty();
        touch("P/review-P--ch-4--2026-11-23.md");
        assertThat(files().newest("P", "ch-5")).isEmpty();
    }

    @Test
    void patternText() {
        assertThat(ChapterReviewFiles.pattern("TheDebtCalledYou", "ch-5"))
                .isEqualTo("TheDebtCalledYou/review-TheDebtCalledYou--ch-5--*.md");
    }

    @Test
    void renameKeepsFilesInTheProfileFolder() throws IOException {
        touch("BH/review-BH--ch-7--2026-11-24.md");
        touch("BH/review-BH--ch-7--2026-11-25.md");
        touch("BH/review-BH--ch-7--2026-11-25-v2.md");
        touch("BH/review-BH--ch-70--2026-11-26.md");

        files().rename("BH", "ch-7", "ch-8");

        assertThat(names("BH")).containsExactly("review-BH--ch-70--2026-11-26.md",
                "review-BH--ch-8--2026-11-24.md", "review-BH--ch-8--2026-11-25-v2.md",
                "review-BH--ch-8--2026-11-25.md");
        assertThat(names("")).isEmpty();
    }

    @Test
    void renameNeverOverwrites() throws IOException {
        write("BH/review-BH--ch-8--2026-11-25.md", "target");
        write("BH/review-BH--ch-7--2026-11-25.md", "moved");

        files().rename("BH", "ch-7", "ch-8");

        assertThat(read("BH/review-BH--ch-8--2026-11-25.md")).isEqualTo("target");
        assertThat(read("BH/review-BH--ch-8--2026-11-25-v2.md")).isEqualTo("moved");
    }

    @Test
    void renameIgnoresOtherProfilesAndUnmatchedNames() throws IOException {
        touch("Q/review-Q--ch-3--2026-11-01.md");
        touch("P/notes.md");
        touch("P/review-P--ch-3--draft.md");

        files().rename("P", "ch-3", "ch-4");

        assertThat(names("P")).containsExactly("notes.md", "review-P--ch-3--draft.md");
        assertThat(names("Q")).containsExactly("review-Q--ch-3--2026-11-01.md");
    }

    @Test
    void archiveMovesToProfileArchive() throws IOException {
        touch("P/review-P--ch-2--2026-11-01.md");
        touch("P/review-P--ch-2--2026-11-02-v2.md");
        touch("P/review-P--ch-3--2026-11-01.md");

        files().archive("P", "ch-2");

        assertThat(names("P")).containsExactly("review-P--ch-3--2026-11-01.md");
        assertThat(names("P/_archive")).containsExactly(
                "review-P--ch-2--2026-11-01.md", "review-P--ch-2--2026-11-02-v2.md");

        touch("P/review-P--ch-2--2026-11-01.md");
        files().archive("P", "ch-2");
        assertThat(names("P/_archive")).contains("review-P--ch-2--2026-11-01-1.md");
    }

    @Test
    void renameProfileMovesFolderAndFileNames() throws IOException {
        touch("Old/review-Old--ch-1--2026-11-23.md");
        touch("Old/review-Old--nhan-vat--2026-11-01-v2.md");
        touch("Old/_archive/review-Old--ch-9--2026-11-02.md");
        touch("Older/review-Older--ch-1--2026-11-01.md");

        files().renameProfile("Old", "New");

        assertThat(names("New")).containsExactly(
                "review-New--ch-1--2026-11-23.md", "review-New--nhan-vat--2026-11-01-v2.md");
        assertThat(names("New/_archive")).containsExactly("review-New--ch-9--2026-11-02.md");
        assertThat(root.resolve("reviews/Old")).doesNotExist();
        assertThat(names("Older")).containsExactly("review-Older--ch-1--2026-11-01.md");
    }

    @Test
    void renameProfileMergesWithoutOverwriting() throws IOException {
        write("New/review-New--ch-1--2026-11-23.md", "existing");
        write("Old/review-Old--ch-1--2026-11-23.md", "moved");

        files().renameProfile("Old", "New");

        assertThat(read("New/review-New--ch-1--2026-11-23.md")).isEqualTo("existing");
        assertThat(read("New/review-New--ch-1--2026-11-23-v2.md")).isEqualTo("moved");
    }

    @Test
    void moveFlatFilesSortsIntoFolders() throws IOException {
        touch("review-A--ch-1--2026-11-23.md");
        touch("review-B--ch-2--2026-11-24-v2.md");
        touch("_archive/review-A--ch-3--2026-11-20.md");
        touch("notes.md");
        write("A/review-A--ch-1--2026-11-23.md", "already there");

        files().moveFlatFiles();

        assertThat(read("A/review-A--ch-1--2026-11-23.md")).isEqualTo("already there");
        assertThat(read("A/review-A--ch-1--2026-11-23-v2.md")).isEqualTo("x"); // the moved file, next free -vN
        assertThat(names("B")).containsExactly("review-B--ch-2--2026-11-24-v2.md");
        assertThat(names("A/_archive")).containsExactly("review-A--ch-3--2026-11-20.md");
        assertThat(names("")).containsExactly("notes.md");
        assertThat(names("_archive")).isEmpty();

        files().moveFlatFiles(); // second run: nothing left to do
        assertThat(names("A")).containsExactly("review-A--ch-1--2026-11-23-v2.md", "review-A--ch-1--2026-11-23.md");
        assertThat(names("")).containsExactly("notes.md");
    }

    @Test
    void moveFlatFilesArchiveClashGetsSuffix() throws IOException {
        touch("A/_archive/review-A--ch-3--2026-11-20.md");
        touch("_archive/review-A--ch-3--2026-11-20.md");

        files().moveFlatFiles();

        assertThat(names("A/_archive")).containsExactly(
                "review-A--ch-3--2026-11-20-1.md", "review-A--ch-3--2026-11-20.md");
        assertThat(names("_archive")).isEmpty();
    }

    @Test
    void profileWithPathCharactersHasNoFolder() throws IOException {
        dir();
        Path outside = root.resolve("evil");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("review-..--ch-1--2026-11-23.md"), "x");
        ChapterReviewFiles files = files();

        assertThat(files.newest("a/b", "ch-1")).isEmpty();
        assertThat(files.newest("..", "ch-1")).isEmpty();
        assertThat(files.newest("a\\b", "ch-1")).isEmpty();
        files.rename("..", "ch-1", "ch-2");
        files.archive("..", "ch-1");
        files.renameProfile("P", "..");
        files.migrateLegacy("..", Map.of(1, "ch-1"));

        assertThat(root.resolve("reviews/_archive")).doesNotExist();
        assertThat(names("../evil")).containsExactly("review-..--ch-1--2026-11-23.md");
        try (Stream<Path> s = Files.list(root)) {
            assertThat(s.map(p -> p.getFileName().toString()).sorted().toList()).containsExactly("evil", "reviews");
        }
    }

    @Test
    void flatFileOfAPathLikeProfileIsLeftAlone() throws IOException {
        touch("review-..--ch-1--2026-11-23.md");

        files().moveFlatFiles();

        assertThat(names("")).containsExactly("review-..--ch-1--2026-11-23.md");
    }

    @Test
    void profileNamesWithSpacesDotsAndVietnameseLettersAreFolders() throws IOException {
        touch("Bóng Lưng v1.2/review-Bóng Lưng v1.2--ch-1--2026-11-23.md");

        assertThat(files().newest("Bóng Lưng v1.2", "ch-1")).isPresent();
    }

    @Test
    void migrateLegacyRenamesByPositionIntoTheProfileFolder() throws IOException {
        touch("review-BH-ch-8-2026-11-25.md");
        touch("review-BH-ch-8-2026-11-25-v2.md");
        touch("review-BH-ch-40-2026-11-20.md");

        files().migrateLegacy("BH", Map.of(8, "ch-7"));

        assertThat(names("BH")).containsExactly("review-BH--ch-7--2026-11-25-v2.md", "review-BH--ch-7--2026-11-25.md");
        assertThat(names("")).containsExactly("review-BH-ch-40-2026-11-20.md");
    }
}
