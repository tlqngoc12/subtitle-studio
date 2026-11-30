package com.subtitlestudio.novel;

import com.subtitlestudio.config.SubtitleStudioProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Files written by the story-reviewer agent: {@code {dataDir}/reviews/<Profile>/review-<Profile>--<key>--<date>[-vN].md},
 * one folder per story (profile), where the key comes from the chapter title ({@link ChapterTitles#reviewKey}).
 * Archived reviews go to {@code <Profile>/_archive/}. Finds the newest one of a chapter and keeps the names in step
 * when a title changes, a chapter is deleted, or the profile is renamed. {@link #moveFlatFiles()} sorts files left
 * flat in {@code reviews/} (the old layout) into the folders. A profile name that could leave {@code reviews/} (a
 * path separator, {@code .} or {@code ..}) has no folder and so no files. Only files whose names match the exact
 * pattern of the profile are ever touched; failures are logged, never thrown, and contents are never logged.
 */
@Component
public class ChapterReviewFiles {

    private static final Logger log = LoggerFactory.getLogger(ChapterReviewFiles.class);
    private static final String ARCHIVE = "_archive";
    /** A review file name of any profile; the profile is the text up to the first {@code --}. */
    private static final Pattern FLAT = Pattern.compile("^review-(.+?)--([a-z0-9]+(?:-[a-z0-9]+)*)--"
            + "([0-9]{4}-[0-9]{2}-[0-9]{2})(?:-v([0-9]+))?[.]md$");

    private final Path dir;

    @Autowired
    public ChapterReviewFiles(SubtitleStudioProperties properties) {
        this(properties.dataDir().resolve("reviews"));
    }

    ChapterReviewFiles(Path reviewsDir) {
        this.dir = reviewsDir;
    }

    /** One review file of a profile, parsed from its name. */
    private record Found(Path path, String key, String date, int version) {
        String name(String profile, String newKey, int newVersion) {
            return "review-" + profile + "--" + newKey + "--" + date + (newVersion > 1 ? "-v" + newVersion : "") + ".md";
        }
    }

    /** The file name pattern shown when a chapter has no review, including the profile folder. */
    public static String pattern(String profile, String key) {
        return profile + "/review-" + profile + "--" + key + "--*.md";
    }

    /** The folder of a profile, or empty when the name is not a safe single folder name. */
    private Optional<Path> folder(String profile) {
        if (profile == null || profile.isBlank() || profile.equals(".") || profile.equals("..")
                || profile.equals(ARCHIVE) || profile.indexOf('/') >= 0 || profile.indexOf('\\') >= 0) {
            return Optional.empty();
        }
        try {
            Path p = dir.resolve(profile).normalize();
            return dir.normalize().equals(p.getParent()) ? Optional.of(p) : Optional.empty();
        } catch (RuntimeException e) { // InvalidPathException: characters the file system refuses
            return Optional.empty();
        }
    }

    /** A free target in {@code target}: the file's own name, else the next {@code -vN} of its date. */
    private static Path freeVersion(Path target, Found f, String profile, String key) {
        int version = f.version();
        Path path = target.resolve(f.name(profile, key, version));
        while (Files.exists(path)) {
            path = target.resolve(f.name(profile, key, ++version));
        }
        return path;
    }

    /** A free target in {@code target}: the name itself, else {@code -1}, {@code -2} before {@code .md}. */
    private static Path freeSuffix(Path target, String name) {
        String base = name.substring(0, name.length() - ".md".length());
        Path path = target.resolve(name);
        for (int n = 1; Files.exists(path); n++) {
            path = target.resolve(base + "-" + n + ".md");
        }
        return path;
    }

    public Optional<Path> newest(String profile, String key) {
        return list(profile, null).stream()
                .filter(f -> f.key().equals(key))
                .max(Comparator.comparing(Found::date).thenComparingInt(Found::version))
                .map(Found::path);
    }

    /**
     * Renames every version of a chapter's review to a new key. Never overwrites: when the target name is taken the
     * moved file becomes the next free {@code -vN} of that date.
     */
    public void rename(String profile, String fromKey, String toKey) {
        if (fromKey == null || toKey == null || fromKey.equals(toKey)) {
            return;
        }
        try {
            List<Found> mine = list(profile, null).stream().filter(f -> f.key().equals(fromKey))
                    .sorted(Comparator.comparing(Found::date).thenComparingInt(Found::version)).toList();
            for (Found f : mine) {
                Files.move(f.path(), freeVersion(f.path().getParent(), f, profile, toKey));
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not rename review files of {}", profile, e);
        }
    }

    /** Moves every version of a chapter's review to {@code <Profile>/_archive/}; a name clash gets {@code -1}, {@code -2}. */
    public void archive(String profile, String key) {
        try {
            List<Found> all = list(profile, null).stream().filter(f -> f.key().equals(key)).toList();
            if (all.isEmpty()) {
                return;
            }
            Path archive = Files.createDirectories(folder(profile).orElseThrow().resolve(ARCHIVE));
            for (Found f : all) {
                Files.move(f.path(), freeSuffix(archive, f.path().getFileName().toString()));
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not archive review files of {}", profile, e);
        }
    }

    /**
     * Moves a profile's folder to the new profile name and renames the files in it (and in its {@code _archive/}).
     * When the new folder already exists the files are merged without overwriting: active files become the next free
     * {@code -vN}, archived ones get {@code -1}, {@code -2}.
     */
    public void renameProfile(String from, String to) {
        if (from == null || to == null || from.equals(to)) {
            return;
        }
        try {
            Optional<Path> target = folder(to);
            if (target.isEmpty()) {
                log.warn("Review files of {} were not moved: the new name is not a usable folder name", from);
                return;
            }
            List<Found> active = list(from, null);
            List<Found> archived = list(from, ARCHIVE);
            if (active.isEmpty() && archived.isEmpty()) {
                return;
            }
            Files.createDirectories(target.get());
            for (Found f : active) {
                Files.move(f.path(), freeVersion(target.get(), f, to, f.key()));
            }
            if (!archived.isEmpty()) {
                Path archive = Files.createDirectories(target.get().resolve(ARCHIVE));
                for (Found f : archived) {
                    Files.move(f.path(), freeSuffix(archive, f.name(to, f.key(), f.version())));
                }
            }
            folder(from).ifPresent(old -> {
                deleteIfEmpty(old.resolve(ARCHIVE));
                deleteIfEmpty(old);
            });
        } catch (IOException | RuntimeException e) {
            log.warn("Could not rename review files of {}", from, e);
        }
    }

    /**
     * Startup move from the old flat layout: every {@code reviews/review-<P>--<key>--<date>[-vN].md} goes to
     * {@code reviews/<P>/} and every {@code reviews/_archive/review-<P>--…md} to {@code reviews/<P>/_archive/}, where
     * {@code <P>} is the text between {@code review-} and the first {@code --}. Never overwrites: a clash makes the
     * moved file the next free {@code -vN} (active) or gets {@code -1}, {@code -2} (archive). Other files stay.
     */
    public void moveFlatFiles() {
        moveFlat(dir, false);
        moveFlat(dir.resolve(ARCHIVE), true);
    }

    private void moveFlat(Path from, boolean archived) {
        if (!Files.isDirectory(from)) {
            return;
        }
        try (Stream<Path> files = Files.list(from)) {
            for (Path path : files.filter(Files::isRegularFile).sorted().toList()) {
                Matcher m = FLAT.matcher(path.getFileName().toString());
                if (!m.matches()) {
                    continue;
                }
                String profile = m.group(1);
                Optional<Path> folder = folder(profile);
                if (folder.isEmpty()) {
                    log.warn("Review file {} was left as it is: its profile is not a usable folder name",
                            path.getFileName());
                    continue;
                }
                try {
                    Path targetDir = Files.createDirectories(archived ? folder.get().resolve(ARCHIVE) : folder.get());
                    Found f = new Found(path, m.group(2), m.group(3),
                            m.group(4) == null ? 1 : Integer.parseInt(m.group(4)));
                    Files.move(path, archived ? freeSuffix(targetDir, path.getFileName().toString())
                            : freeVersion(targetDir, f, profile, f.key()));
                } catch (IOException | RuntimeException e) {
                    log.warn("Could not move review file {} into its folder", path.getFileName(), e);
                }
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not sort review files into folders", e);
        }
    }

    private static void deleteIfEmpty(Path folder) {
        try (Stream<Path> s = Files.list(folder)) {
            if (s.findAny().isPresent()) {
                return;
            }
        } catch (IOException | RuntimeException e) {
            return; // not there: nothing to remove
        }
        try {
            Files.delete(folder);
        } catch (IOException | RuntimeException e) {
            // in use or gone meanwhile: leave it
        }
    }

    /**
     * One-time conversion of old names {@code review-<Profile>-ch-<position>-<date>[-vN].md} (read from the flat
     * {@code reviews/} folder) to the key format in the profile's folder, where {@code positionToKey} maps a 1-based
     * reading position to the key of the chapter there. Files whose position has no chapter are left alone and their
     * names logged.
     */
    public void migrateLegacy(String profile, Map<Integer, String> positionToKey) {
        Optional<Path> folder = folder(profile);
        if (folder.isEmpty() || !Files.isDirectory(dir)) {
            return;
        }
        Pattern legacy = Pattern.compile("^review-" + Pattern.quote(profile)
                + "-ch-([0-9]+)-([0-9]{4}-[0-9]{2}-[0-9]{2})(?:-v([0-9]+))?[.]md$");
        try (Stream<Path> files = Files.list(dir)) {
            List<Path> all = files.filter(Files::isRegularFile).sorted().toList();
            for (Path path : all) {
                Matcher m = legacy.matcher(path.getFileName().toString());
                if (!m.matches()) {
                    continue;
                }
                String key = positionToKey.get(Integer.parseInt(m.group(1)));
                if (key == null) {
                    log.warn("Review file {} matches no chapter and was left as it is", path.getFileName());
                    continue;
                }
                int version = m.group(3) == null ? 1 : Integer.parseInt(m.group(3));
                Found f = new Found(path, key, m.group(2), version);
                Files.createDirectories(folder.get());
                Files.move(path, freeVersion(folder.get(), f, profile, key));
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not convert old review file names of {}", profile, e);
        }
    }

    /** Review files of a profile in its folder, or in {@code folder/sub} when {@code sub} is given. */
    private List<Found> list(String profile, String sub) {
        Optional<Path> folder = folder(profile);
        if (folder.isEmpty()) {
            return List.of();
        }
        Path where = sub == null ? folder.get() : folder.get().resolve(sub);
        if (!Files.isDirectory(where)) {
            return List.of();
        }
        Pattern p = Pattern.compile("^review-" + Pattern.quote(profile)
                + "--([a-z0-9]+(?:-[a-z0-9]+)*)--([0-9]{4}-[0-9]{2}-[0-9]{2})(?:-v([0-9]+))?[.]md$");
        List<Found> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(where)) {
            for (Path path : (Iterable<Path>) files::iterator) {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                Matcher m = p.matcher(path.getFileName().toString());
                if (m.matches()) {
                    out.add(new Found(path, m.group(1), m.group(2),
                            m.group(3) == null ? 1 : Integer.parseInt(m.group(3))));
                }
            }
        } catch (IOException | NumberFormatException e) {
            log.warn("Could not list review files of {}", profile, e);
        }
        return out;
    }
}
