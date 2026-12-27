package io.github.muratkeremozcan.playwrightutils.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ApiRetryConfigTest {

  @Test
  void doublesTheDelayUpToTheMaximum() {
    var config = ApiRetryConfig.builder().jitter(false).build();

    assertThat(IntStream.rangeClosed(1, 8).mapToObj(config::delayAfter))
        .extracting(Duration::toMillis)
        .containsExactly(100L, 200L, 400L, 800L, 1600L, 3200L, 5000L, 5000L);
  }

  @Test
  void followsCustomDelays() {
    var config =
        ApiRetryConfig.builder()
            .initialDelay(Duration.ofMillis(10))
            .backoffMultiplier(3)
            .maxDelay(Duration.ofMillis(50))
            .jitter(false)
            .build();

    assertThat(IntStream.rangeClosed(1, 3).mapToObj(config::delayAfter))
        .extracting(Duration::toMillis)
        .containsExactly(10L, 30L, 50L);
  }

  @Test
  void variesTheDelayByQuarterAtMost() {
    var delays =
        IntStream.range(0, 200)
            .mapToObj(run -> ApiRetryConfig.defaults().delayAfter(1).toNanos())
            .toList();

    assertThat(delays).allSatisfy(delay -> assertThat(delay).isBetween(75_000_000L, 125_000_000L));
    assertThat(delays.stream().distinct().count()).isGreaterThan(1);
  }

  @Test
  void rejectsValuesThatCannotWork() {
    var builder = ApiRetryConfig.builder();
    var negative = Duration.ofMillis(-1);

    assertThatIllegalArgumentException().isThrownBy(() -> builder.maxRetries(-1));
    assertThatIllegalArgumentException().isThrownBy(() -> builder.initialDelay(negative));
    assertThatIllegalArgumentException().isThrownBy(() -> builder.maxDelay(negative));
    assertThatIllegalArgumentException().isThrownBy(() -> builder.backoffMultiplier(0.5));
    assertThatIllegalArgumentException().isThrownBy(() -> builder.backoffMultiplier(Double.NaN));
  }
}
