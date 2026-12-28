package io.github.muratkeremozcan.playwrightutils.burnin;

import java.util.Optional;

/**
 * The command line of {@link BurnIn}.
 *
 * @param config the config file, relative to the project root
 * @param base the branch, tag or commit to compare against
 * @param shard the part of the tests to run, or empty for all of them
 * @param repeat how often to run each test, or empty for the value of the config file
 * @param list whether to stop after naming the tests
 * @param requireServer whether a module whose server is down fails burn-in
 */
record BurnInArguments(
    String config,
    String base,
    Optional<Shard> shard,
    Optional<Integer> repeat,
    boolean list,
    boolean requireServer) {

  private static final String USAGE =
      "Expected any of --base=<branch>, --shard=<i/n>, --repeat=<count>, --config=<file>, --list"
          + " and --require-server.";

  static BurnInArguments parse(String... arguments) {
    var config = "config/burn-in.json";
    var base = "main";
    var shard = Optional.<Shard>empty();
    var repeat = Optional.<Integer>empty();
    var list = false;
    var requireServer = false;
    for (var argument : arguments) {
      var parts = argument.split("=", 2);
      var value = parts.length > 1 ? parts[1] : null;
      switch (value == null ? argument : parts[0] + "=") {
        case "--config=" -> config = value;
        case "--base=" -> base = value;
        case "--shard=" -> shard = Optional.of(Shard.parse(value));
        case "--repeat=" -> repeat = Optional.of(repeatCount(value));
        case "--list" -> list = true;
        case "--require-server" -> requireServer = true;
        default ->
            throw new BurnInException("Unknown argument '%s'. %s".formatted(argument, USAGE));
      }
    }
    return new BurnInArguments(config, base, shard, repeat, list, requireServer);
  }

  private static int repeatCount(String value) {
    try {
      return BurnInConfig.checkRepeat(Integer.parseInt(value));
    } catch (NumberFormatException e) {
      throw new BurnInException(
          "Invalid repeat count '%s': it must be a whole number of at least 1".formatted(value), e);
    }
  }
}
