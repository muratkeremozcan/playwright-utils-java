package io.github.muratkeremozcan.playwrightutils.files;

import java.util.List;

/**
 * The content of an Excel file.
 *
 * @param file where the content came from
 * @param sheets every sheet in order
 * @param activeSheet the sheet named in the options, or the first sheet when none has that name
 */
public record XlsxFile(FileDetails file, List<XlsxSheet> sheets, XlsxSheet activeSheet) {}
