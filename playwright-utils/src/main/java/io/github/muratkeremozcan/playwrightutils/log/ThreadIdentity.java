package io.github.muratkeremozcan.playwrightutils.log;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Knows which test each thread is running, and its worker id.
 *
 * <p>Threads that a test starts have no test. A pool can hand such a thread to the next test, so an
 * inherited identity would put entries in the wrong file.
 */
final class ThreadIdentity {

  // A stack, because a JUnit worker that waits inside one test can run another test meanwhile.
  // An empty element stands for code that runs for a class, such as @BeforeAll.
  private static final ThreadLocal<Deque<Optional<LoggedTest>>> RUNNING =
      ThreadLocal.withInitial(ArrayDeque::new);

  private static final AtomicInteger NEXT_WORKER = new AtomicInteger();
  private static final ThreadLocal<Integer> WORKER =
      ThreadLocal.withInitial(NEXT_WORKER::getAndIncrement);

  private ThreadIdentity() {}

  static void enter(Optional<LoggedTest> test) {
    RUNNING.get().push(test);
  }

  /** Does nothing when the test was never entered, as when an earlier extension failed. */
  static void leave(Optional<LoggedTest> test) {
    RUNNING.get().removeFirstOccurrence(test);
  }

  static Optional<LoggedTest> get() {
    var running = RUNNING.get();
    return running.isEmpty() ? Optional.empty() : running.peek();
  }

  /** Returns the id of the current thread, assigned when it is first asked for. */
  static int threadWorker() {
    return WORKER.get();
  }
}
