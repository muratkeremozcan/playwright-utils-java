package io.github.muratkeremozcan.playwrightutils.files;

/**
 * Where the content came from.
 *
 * @param path the path as given, {@code <bytes>} for bytes or {@code <content>} for text
 * @param name the last part of the path, or the same placeholder as {@code path}
 * @param extension the format that was read: {@code csv}, {@code xlsx}, {@code pdf} or {@code zip}
 */
public record FileDetails(String path, String name, String extension) {}
