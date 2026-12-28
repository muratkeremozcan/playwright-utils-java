package io.github.muratkeremozcan.playwrightutils.burnin;

import com.fasterxml.jackson.annotation.Nulls;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

/** The config file of {@link BurnIn}. Values that the file leaves out get their default. */
record BurnInConfig(
    List<Module> modules,
    List<String> skipPatterns,
    List<String> testPatterns,
    Integer percentage,
    Integer repeat) {

  private static final int DEFAULT_REPEAT = 3;

  // A misspelled name or a value of the wrong type must not fall back to a default unnoticed.
  private static final JsonMapper MAPPER =
      JsonMapper.builder()
          .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
          .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
          .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
          .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
          .changeDefaultNullHandling(nulls -> nulls.withContentNulls(Nulls.FAIL))
          .build();

  BurnInConfig {
    modules = Objects.requireNonNullElse(modules, List.of());
    skipPatterns = Objects.requireNonNullElse(skipPatterns, BurnInOptions.DEFAULT_SKIP_PATTERNS);
    testPatterns = Objects.requireNonNullElse(testPatterns, BurnInOptions.DEFAULT_TEST_PATTERNS);
    percentage = Objects.requireNonNullElse(percentage, BurnInOptions.ALL);
    repeat = Objects.requireNonNullElse(repeat, DEFAULT_REPEAT);
  }

  static BurnInConfig read(Path file) {
    if (!Files.isRegularFile(file)) {
      throw new BurnInException("The config file %s does not exist".formatted(file));
    }
    try {
      var config = MAPPER.readValue(file, BurnInConfig.class);
      if (config == null) {
        throw new BurnInException("The config file %s holds no object".formatted(file));
      }
      checkRepeat(config.repeat());
      return config;
    } catch (JacksonException e) {
      throw new BurnInException(
          "The config file %s is invalid: %s".formatted(file, e.getOriginalMessage()), e);
    }
  }

  static int checkRepeat(int repeat) {
    if (repeat <= 0) {
      throw new BurnInException(
          "Invalid repeat count '%d': it must be a whole number of at least 1".formatted(repeat));
    }
    return repeat;
  }

  /** Returns what the analyzer needs. */
  BurnInOptions options(Path projectRoot, String baseBranch) {
    try {
      var options =
          BurnInOptions.builder()
              .projectRoot(projectRoot)
              .baseBranch(baseBranch)
              .skipPatterns(skipPatterns)
              .testPatterns(testPatterns)
              .percentage(percentage);
      modules.forEach(
          module -> options.module(BurnInModule.gradle(module.name(), Path.of(module.folder()))));
      return options.build();
    } catch (IllegalArgumentException e) {
      throw new BurnInException(e.getMessage(), e);
    }
  }

  /** Returns the names of the modules whose tests call a running server. */
  Set<String> modulesWithServer() {
    return modules.stream()
        .filter(Module::needsServer)
        .map(Module::name)
        .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * A Gradle module.
   *
   * @param name its Gradle path, such as {@code :playwright-tests}
   * @param folder its folder, relative to the project root
   * @param needsServer whether its tests call the server at {@code BASE_URL}
   */
  record Module(String name, String folder, Boolean needsServer) {

    Module {
      if (name == null || folder == null || !name.startsWith(":")) {
        throw new BurnInException(
            "Each module of the config file needs a folder and a name that starts with a colon");
      }
      needsServer = Objects.requireNonNullElse(needsServer, Boolean.FALSE);
    }
  }
}
