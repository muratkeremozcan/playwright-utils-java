package io.github.muratkeremozcan.playwrightutils.auth;

import io.github.muratkeremozcan.playwrightutils.internal.Loggers;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileAttribute;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Lets one thread of one process at a time work in a folder. A file lock belongs to the whole
 * process, so threads first queue on a lock in memory.
 */
final class FolderLock {

  private static final Map<Path, ReentrantLock> THREAD_LOCKS = new ConcurrentHashMap<>();
  private static final long POLL_MILLIS = 20;

  private final Path folder;
  private final Path file;
  private final FileAttribute<?>[] attributes;

  /**
   * Creates the lock of a folder.
   *
   * @param folder the folder's real path, so that every route to it shares one lock
   * @param attributes the permissions of a new lock file
   */
  FolderLock(Path folder, FileAttribute<?>... attributes) {
    this.folder = folder;
    // The TypeScript library reads the mere presence of `storage-state.json.lock` as a held lock.
    this.file = folder.resolve("session.lock");
    this.attributes = attributes.clone();
  }

  <T> T whileHeld(Supplier<T> action) {
    var threadLock = THREAD_LOCKS.computeIfAbsent(folder, key -> new ReentrantLock());
    if (threadLock.isHeldByCurrentThread()) {
      throw new AuthSessionException(
          "The login for " + folder + " asked for the token it is meant to create");
    }
    try {
      threadLock.lockInterruptibly();
    } catch (InterruptedException e) {
      throw interrupted(e);
    }
    try {
      return whileFileHeld(action);
    } finally {
      threadLock.unlock();
    }
  }

  private <T> T whileFileHeld(Supplier<T> action) {
    // Closing the channel releases the lock. The file stays: deleting it would let two processes
    // hold locks on two different files of the same name.
    try (var channel =
        FileChannel.open(
            file, Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE), attributes)) {
      awaitLock(channel);
      return action.get();
    } catch (IOException e) {
      throw new AuthSessionException("Could not lock " + file, e);
    } catch (InterruptedException e) {
      throw interrupted(e);
    }
  }

  // A blocking lock() can fail with a false deadlock: the system tracks waiting per process, so two
  // processes that each hold one user's lock and wait for the other's look stuck.
  private void awaitLock(FileChannel channel) throws IOException, InterruptedException {
    if (tryLock(channel)) {
      return;
    }
    Loggers.get().info("Waiting for another process to finish with " + folder);
    while (!tryLock(channel)) {
      Thread.sleep(POLL_MILLIS);
    }
  }

  private static boolean tryLock(FileChannel channel) throws IOException {
    try {
      return channel.tryLock() != null;
    } catch (OverlappingFileLockException e) {
      // Another class loader of this process holds it, with its own copy of the thread locks.
      return false;
    }
  }

  private AuthSessionException interrupted(InterruptedException cause) {
    Thread.currentThread().interrupt();
    return new AuthSessionException("Interrupted while waiting for the lock of " + folder, cause);
  }
}
