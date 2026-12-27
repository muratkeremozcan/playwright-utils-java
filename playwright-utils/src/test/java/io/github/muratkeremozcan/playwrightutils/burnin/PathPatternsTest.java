package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PathPatternsTest {

  @ParameterizedTest
  @CsvSource({
    "**/*.md, README.md, true",
    "**/*.md, docs/deep/log.md, true",
    "**/*.md, ../outside.md, true",
    "**/*.md, docs/log.mdx, false",
    "docs/**, docs/a/b.txt, true",
    "docs/**, module/docs/a.txt, false",
    "*.md, docs/log.md, false",
    "a/**/b.java, a/b.java, true",
    "a/**/b.java, a/x/y/b.java, true",
    "**/config/**, config/pmd/rules.xml, true",
    "**/config/**, src/myconfig/A.java, false",
    "**/*Test.java, src/MovieTest.java, true",
    "**/*Test.java, src/MovieTestXjava, false",
    "File?.java, File1.java, true",
    "File?.java, File12.java, false",
    "specific-file.txt, specific-file.txt, true"
  })
  void matchesWholePaths(String pattern, String path, boolean expected) {
    assertThat(new PathPatterns(List.of(pattern)).matches(path)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "**/*.{md,txt}", "[ab].md", "!(a).md", "docs\\log.md"})
  void rejectsSyntaxItDoesNotSupport(String pattern) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new PathPatterns(List.of(pattern)))
        .withMessageContaining("'" + pattern + "'");
  }
}
