package io.github.muratkeremozcan.playwrightutils.recurse;

import java.time.Duration;

/**
 * What a callback learns about one attempt.
 *
 * @param <T> the type of the command's value
 * @param value the value the command returned, possibly null
 * @param iteration the number of the attempt, starting at 1
 * @param elapsed the time since polling started
 * @param timeout the configured timeout
 * @param successful whether the value satisfied the condition
 */
public record RecurseAttempt<T>(
    T value, int iteration, Duration elapsed, Duration timeout, boolean successful) {}
