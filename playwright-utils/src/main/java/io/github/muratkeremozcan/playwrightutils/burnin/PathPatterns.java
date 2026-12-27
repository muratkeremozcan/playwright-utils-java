package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Glob patterns for paths with forward slashes. The JDK's own globs do not match {@code README.md}
 * with a leading {@code **}{@code /}, and they depend on the operating system's separator.
 */
record PathPatterns(List<String> patterns, List<Pattern> expressions) {

  private static final Pattern UNSUPPORTED = Pattern.compile("[\\[\\]{}()!\\\\]");
  private static final Pattern WILDCARD = Pattern.compile("\\*\\*/|\\*\\*|\\*|\\?");

  PathPatterns(List<String> patterns) {
    this(List.copyOf(patterns), patterns.stream().map(PathPatterns::compile).toList());
  }

  boolean matches(String path) {
    return expressions.stream().anyMatch(expression -> expression.matcher(path).matches());
  }

  private static Pattern compile(String pattern) {
    if (pattern.isBlank() || UNSUPPORTED.matcher(pattern).find()) {
      throw new IllegalArgumentException(
          "Invalid pattern '%s': use a path with the wildcards *, ** and ?".formatted(pattern));
    }
    var expression = new StringBuilder();
    var wildcard = WILDCARD.matcher(pattern);
    var end = 0;
    while (wildcard.find()) {
      expression
          .append(Pattern.quote(pattern.substring(end, wildcard.start())))
          .append(translate(wildcard.group()));
      end = wildcard.end();
    }
    expression.append(Pattern.quote(pattern.substring(end)));
    return Pattern.compile(expression.toString(), Pattern.DOTALL);
  }

  private static String translate(String wildcard) {
    return switch (wildcard) {
      case "**/" -> "(?:.*/)?";
      case "**" -> ".*";
      case "*" -> "[^/]*";
      default -> "[^/]";
    };
  }
}
