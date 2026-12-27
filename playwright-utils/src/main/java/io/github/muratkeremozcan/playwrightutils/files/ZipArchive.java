package io.github.muratkeremozcan.playwrightutils.files;

import java.util.List;

/**
 * The content list of a ZIP file.
 *
 * @param file where the content came from
 * @param entries the full name of every entry, folders included, in the order of the archive
 */
public record ZipArchive(FileDetails file, List<String> entries) {}
