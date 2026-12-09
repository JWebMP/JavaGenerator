package com.jwebmp.java.generator;

import com.jwebmp.java.generator.client.JavaExportResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Explicit filesystem step with containment and conflict checks before any write. */
public final class JavaExportFiles {
    public enum ExistingFiles {
        CREATE_OR_IDENTICAL,
        OVERWRITE
    }

    private JavaExportFiles() {}

/**
 * Writes the generated files below a source root, refusing to change files that already differ.
 *
 * @param result the export result
 * @param sourceRoot the directory the generated relative paths are resolved against
 * @return the written (or already identical) files
 * @throws IOException when a path escapes the root, passes through a link, or an existing file differs
 */
    public static List<Path> write(JavaExportResult result, Path sourceRoot) throws IOException {
        return write(result, sourceRoot, ExistingFiles.CREATE_OR_IDENTICAL);
    }

/**
 * Writes the generated files below a source root. Every path is checked before the first file is written.
 *
 * @param result the export result
 * @param sourceRoot the directory the generated relative paths are resolved against
 * @param policy whether differing existing files are rejected or overwritten
 * @return the written (or already identical) files
 * @throws IOException when a path escapes the root, passes through a link, or a conflict is not allowed by the policy
 */
    public static List<Path> write(JavaExportResult result, Path sourceRoot, ExistingFiles policy) throws IOException {
        Objects.requireNonNull(policy);
        Path root = sourceRoot.toAbsolutePath().normalize();
        Map<Path, String> targets = new LinkedHashMap<>();
        for (var file : result.files().entrySet()) {
            Path relative = Path.of(file.getKey());
            if (relative.isAbsolute() || relative.toString().contains(":"))
                throw new IOException("Output path must be relative: " + relative);
            Path target = root.resolve(relative).normalize();
            if (!target.startsWith(root) || target.equals(root))
                throw new IOException("Output path escapes source root: " + relative);
            rejectLinks(target);
            checkRealContainment(root, target);
            if (Files.exists(target)
                    && (Files.isDirectory(target)
                            || (policy == ExistingFiles.CREATE_OR_IDENTICAL
                                    && !Files.readString(target, StandardCharsets.UTF_8)
                                            .equals(file.getValue()))))
                throw new FileAlreadyExistsException(target.toString());
            targets.put(target, file.getValue());
        }
        List<Path> written = new ArrayList<>();
        for (var file : targets.entrySet()) {
            Path target = file.getKey();
            Files.createDirectories(target.getParent());
            rejectLinks(target);
            checkRealContainment(root, target);
            if (Files.exists(target)
                    && Files.readString(target, StandardCharsets.UTF_8).equals(file.getValue())) {
                written.add(target);
                continue;
            }
            Path temporary = Files.createTempFile(target.getParent(), ".jwebmp-java-", ".tmp");
            try {
                Files.writeString(temporary, file.getValue(), StandardCharsets.UTF_8);
                CopyOption[] replace = policy == ExistingFiles.OVERWRITE
                        ? new CopyOption[] {StandardCopyOption.REPLACE_EXISTING}
                        : new CopyOption[0];
                Files.move(temporary, target, replace);
                written.add(target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return List.copyOf(written);
    }

    private static void rejectLinks(Path target) throws IOException {
        for (Path current = target; current != null; current = current.getParent())
            if (Files.isSymbolicLink(current))
                throw new IOException("Output paths cannot traverse symbolic links: " + current);
    }

    private static void checkRealContainment(Path root, Path target) throws IOException {
        // Also covers Windows directory junctions that are not reported as symbolic links.
        Path existingRoot = root;
        while (!Files.exists(existingRoot, LinkOption.NOFOLLOW_LINKS)) existingRoot = existingRoot.getParent();
        Path realRoot =
                existingRoot.toRealPath().resolve(existingRoot.relativize(root)).normalize();
        Path existingTarget = target;
        while (!Files.exists(existingTarget, LinkOption.NOFOLLOW_LINKS)) existingTarget = existingTarget.getParent();
        Path realTarget = existingTarget
                .toRealPath()
                .resolve(existingTarget.relativize(target))
                .normalize();
        if (!realTarget.startsWith(realRoot))
            throw new IOException("Resolved output path escapes source root: " + target);
    }
}
