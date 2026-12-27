package io.github.muratkeremozcan.playwrightutils.burnin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BurnInOptionsTest {

  private static final BurnInModule MODULE = BurnInModule.gradle(":app", Path.of("app"));

  @Test
  void hasDefaults() {
    var options = BurnInOptions.builder().module(MODULE).build();

    assertThat(options.projectRoot()).isEqualTo(Path.of(""));
    assertThat(options.baseBranch()).isEqualTo("main");
    assertThat(options.modules()).containsExactly(MODULE);
    assertThat(options.skipPatterns()).containsExactly("**/*.md", "docs/**", "config/**");
    assertThat(options.testPatterns()).containsExactly("**/*Test.java", "**/*Tests.java");
    assertThat(options.percentage()).isEqualTo(100);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "--output=/tmp/x", "-h"})
  void rejectsBranchNamesThatGitCouldReadAsOptions(String branch) {
    var builder = BurnInOptions.builder().module(MODULE).baseBranch(branch);

    assertThatIllegalArgumentException()
        .isThrownBy(builder::build)
        .withMessageContaining("'" + branch + "'");
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 101})
  void rejectsPercentagesOutsideTheirRange(int percentage) {
    var builder = BurnInOptions.builder().module(MODULE).percentage(percentage);

    assertThatIllegalArgumentException()
        .isThrownBy(builder::build)
        .withMessageContaining(String.valueOf(percentage));
  }

  @Test
  void needsModulesWithDistinctNames() {
    var none = BurnInOptions.builder();
    var twice = BurnInOptions.builder().module(MODULE).module(MODULE);

    assertThatIllegalArgumentException().isThrownBy(none::build);
    assertThatIllegalArgumentException().isThrownBy(twice::build).withMessageContaining(":app");
  }

  @Test
  void rejectsUnsupportedPatterns() {
    var builder = BurnInOptions.builder().module(MODULE).skipPatterns(List.of("*.{a,b}"));

    assertThatIllegalArgumentException().isThrownBy(builder::build);
  }
}
