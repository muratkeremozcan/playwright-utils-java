package io.github.muratkeremozcan.playwrightutils.auth;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The folder that holds one user's storage state in one environment. Read, write and delete only
 * inside {@link #whileLocked}.
 */
final class TokenFolder {

  private static final String SAFE_CHARACTERS = "._@+-";

  private final Path folder;
  private final Path file;
  private final Path temporary;

  private TokenFolder(Path folder) {
    this.folder = folder;
    this.file = folder.resolve("storage-state.json");
    // One fixed name is enough under the lock, and the next write removes what a crash left behind.
    this.temporary = folder.resolve("session.tmp");
  }

  /** Opens the folder, and creates it when it is missing. */
  static TokenFolder create(Path root, String environment, String user) {
    var folder = locate(root, environment, user);
    try {
      Files.createDirectories(root);
      Files.createDirectories(folder, ownerOnly(folder, "rwx------"));
      return open(root, folder);
    } catch (IOException e) {
      throw new AuthSessionException("Could not create the folder " + folder, e);
    }
  }

  /** Opens the folder if it exists. */
  static Optional<TokenFolder> find(Path root, String environment, String user) {
    var folder = locate(root, environment, user);
    if (!Files.isDirectory(folder)) {
      return Optional.empty();
    }
    try {
      return Optional.of(open(root, folder));
    } catch (IOException e) {
      throw new AuthSessionException("Could not open the folder " + folder, e);
    }
  }

  <T> T whileLocked(Supplier<T> action) {
    return new FolderLock(folder, ownerOnly(folder, "rw-------")).whileHeld(action);
  }

  /** Returns the stored state, or empty when there is none that can be read. */
  Optional<StorageState> read() {
    try {
      return Optional.of(StorageState.parse(Files.readString(file)));
    } catch (NoSuchFileException e) {
      return Optional.empty();
    } catch (IOException | AuthSessionException e) {
      Loggers.get().warning("Ignoring the unreadable file " + file);
      return Optional.empty();
    }
  }

  /** Replaces the file in one step, so a crash or a reader without the lock never sees a part. */
  void write(StorageState state) {
    try {
      Files.deleteIfExists(temporary);
      try {
        writeTemporary(state.json());
        Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
      } finally {
        Files.deleteIfExists(temporary);
      }
    } catch (IOException e) {
      throw new AuthSessionException("Could not write " + file, e);
    }
  }

  /** Deletes the stored state and tells whether there was one. */
  boolean delete() {
    try {
      Files.deleteIfExists(temporary);
      return Files.deleteIfExists(file);
    } catch (IOException e) {
      throw new AuthSessionException("Could not delete " + file, e);
    }
  }

  private void writeTemporary(String json) throws IOException {
    try (var channel =
        FileChannel.open(
            temporary,
            Set.of(StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE),
            ownerOnly(folder, "rw-------"))) {
      var content = ByteBuffer.wrap(json.getBytes(StandardCharsets.UTF_8));
      while (content.hasRemaining()) {
        channel.write(content);
      }
      // Without this, a power loss after the rename could leave an empty file.
      channel.force(true);
    }
  }

  private static TokenFolder open(Path root, Path folder) throws IOException {
    var requested = root.toRealPath().resolve(root.relativize(folder)).toString();
    var real = folder.toRealPath();
    // Where the file system ignores case, `Admin` would otherwise get the token of `admin`.
    if (!requested.equals(real.toString()) && requested.equalsIgnoreCase(real.toString())) {
      throw new AuthSessionException(
          "%s and the existing %s differ only in case, and this file system treats them as one"
              .formatted(requested, real));
    }
    return new TokenFolder(real);
  }

  private static Path locate(Path root, String environment, String user) {
    return root.resolve(segment("environment", environment)).resolve(segment("user", user));
  }

  /**
   * Turns a name into exactly one path segment. Two names never share a segment, because the escape
   * character is itself escaped.
   */
  private static String segment(String kind, String name) {
    if (name == null || name.isBlank()) {
      throw new AuthSessionException("The auth provider returned a blank " + kind);
    }
    var segment = new StringBuilder();
    var bytes = name.getBytes(StandardCharsets.UTF_8);
    for (int i = 0; i < bytes.length; i++) {
      var character = (char) (bytes[i] & 0xFF);
      // A final dot covers `.` and `..`, and Windows would drop it.
      var finalDot = character == '.' && i == bytes.length - 1;
      if (isSafe(character) && !finalDot) {
        segment.append(character);
      } else {
        segment.append("%%%02X".formatted((int) character));
      }
    }
    return segment.toString();
  }

  private static boolean isSafe(char character) {
    return character >= 'a' && character <= 'z'
        || character >= 'A' && character <= 'Z'
        || character >= '0' && character <= '9'
        || SAFE_CHARACTERS.indexOf(character) >= 0;
  }

  private static FileAttribute<?>[] ownerOnly(Path path, String permissions) {
    if (!path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      return new FileAttribute<?>[0];
    }
    return new FileAttribute<?>[] {
      PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(permissions))
    };
  }
}
