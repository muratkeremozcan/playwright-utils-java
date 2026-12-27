package io.github.muratkeremozcan.playwrightutils.burnin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/** What {@link BurnInAnalyzer} compares and how it selects tests. */
public final class BurnInOptions {

  /** Skip patterns that apply when none are set. */
  public static final List<String> DEFAULT_SKIP_PATTERNS =
      List.of("**/*.md", "docs/**", "config/**");

  /** Test patterns that apply when none are set. */
  public static final List<String> DEFAULT_TEST_PATTERNS =
      List.of("**/*Test.java", "**/*Tests.java");

  static final int ALL = 100;

  private final Path projectRoot;
  private final String baseBranch;
  private final List<BurnInModule> modules;
  private final PathPatterns skipPatterns;
  private final PathPatterns testPatterns;
  private final int percentage;

  private BurnInOptions(Builder builder) {
    projectRoot = builder.projectRoot;
    baseBranch = builder.baseBranch;
    modules = List.copyOf(builder.modules);
    skipPatterns = new PathPatterns(builder.skipPatterns);
    testPatterns = new PathPatterns(builder.testPatterns);
    percentage = builder.percentage;
  }

  /** Starts with the default options. */
  public static Builder builder() {
    return new Builder();
  }

  /** Returns the folder that patterns and relative module folders start at. */
  public Path projectRoot() {
    return projectRoot;
  }

  /** Returns the branch that changes are compared against. */
  public String baseBranch() {
    return baseBranch;
  }

  /** Returns the modules to analyze. */
  public List<BurnInModule> modules() {
    return modules;
  }

  /** Returns the patterns of files that never trigger or join burn-in. */
  public List<String> skipPatterns() {
    return skipPatterns.patterns();
  }

  /** Returns the patterns that tell test classes from their helpers. */
  public List<String> testPatterns() {
    return testPatterns.patterns();
  }

  /** Returns the percentage of affected tests to select. */
  public int percentage() {
    return percentage;
  }

  boolean isSkipped(String file) {
    return skipPatterns.matches(file);
  }

  boolean isTest(String file) {
    return testPatterns.matches(file);
  }

  /** Builds {@link BurnInOptions}. */
  public static final class Builder {

    private Path projectRoot = Path.of("");
    private String baseBranch = "main";
    private final List<BurnInModule> modules = new ArrayList<>();
    private List<String> skipPatterns = DEFAULT_SKIP_PATTERNS;
    private List<String> testPatterns = DEFAULT_TEST_PATTERNS;
    private int percentage = ALL;

    private Builder() {}

    /** Sets the project root. The default is the working directory. */
    public Builder projectRoot(Path folder) {
      projectRoot = Objects.requireNonNull(folder, "projectRoot");
      return this;
    }

    /** Sets the branch, tag or commit to compare against. The default is {@code main}. */
    public Builder baseBranch(String branch) {
      baseBranch = Objects.requireNonNull(branch, "baseBranch");
      return this;
    }

    /** Adds a module. At least one is required. */
    public Builder module(BurnInModule module) {
      modules.add(Objects.requireNonNull(module, "module"));
      return this;
    }

    /** Replaces the default skip patterns. */
    public Builder skipPatterns(List<String> patterns) {
      skipPatterns = List.copyOf(patterns);
      return this;
    }

    /** Replaces the default test patterns. */
    public Builder testPatterns(List<String> patterns) {
      testPatterns = List.copyOf(patterns);
      return this;
    }

    /** Sets how much of the affected tests to select, from 1 to 100. The default is 100. */
    public Builder percentage(int value) {
      percentage = value;
      return this;
    }

    /**
     * Builds the options.
     *
     * @throws IllegalArgumentException if a value is invalid
     */
    public BurnInOptions build() {
      if (baseBranch.isBlank() || baseBranch.startsWith("-")) {
        throw new IllegalArgumentException(
            "Invalid base branch '%s': it must not be blank or start with a hyphen"
                .formatted(baseBranch));
      }
      if (percentage < 1 || percentage > ALL) {
        throw new IllegalArgumentException(
            "Invalid percentage %d: it must be from 1 to 100".formatted(percentage));
      }
      if (modules.isEmpty()) {
        throw new IllegalArgumentException("Add at least one module");
      }
      var names = new HashSet<String>();
      for (var module : modules) {
        if (!names.add(module.name())) {
          throw new IllegalArgumentException("Duplicate module '%s'".formatted(module.name()));
        }
      }
      return new BurnInOptions(this);
    }
  }
}
