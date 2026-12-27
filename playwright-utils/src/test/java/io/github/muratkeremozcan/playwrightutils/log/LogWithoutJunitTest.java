package io.github.muratkeremozcan.playwrightutils.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LogWithoutJunitTest {

  @Test
  void logsAndServesOtherFeaturesWhenJunitIsAbsent() throws Exception {
    // A separate loader also gives this test a Log that nothing has touched yet.
    try (var console = new ConsoleCapture();
        var loader =
            new URLClassLoader(classpathWithoutJunit(), ClassLoader.getPlatformClassLoader())) {
      assertThatThrownBy(() -> loader.loadClass("org.junit.jupiter.api.Test"))
          .isInstanceOf(ClassNotFoundException.class);

      var logClass = loader.loadClass(Log.class.getName());
      var log = logClass.getField("log").get(null);
      logClass.getMethod("success", Object.class).invoke(log, "plain use");

      var loggers = loader.loadClass("io.github.muratkeremozcan.playwrightutils.internal.Loggers");
      var logger = loggers.getMethod("get").invoke(null);
      loader
          .loadClass("io.github.muratkeremozcan.playwrightutils.internal.Logger")
          .getMethod("success", String.class)
          .invoke(logger, "from a feature");

      assertThat(console.text()).contains("✓ plain use").contains("✓ from a feature");
    }
  }

  private static URL[] classpathWithoutJunit() throws Exception {
    var entries =
        Stream.of(System.getProperty("java.class.path").split(File.pathSeparator))
            .map(Path::of)
            .filter(entry -> !entry.toString().contains("junit-"))
            .toList();
    var urls = new URL[entries.size()];
    for (int i = 0; i < urls.length; i++) {
      urls[i] = entries.get(i).toUri().toURL();
    }
    return urls;
  }
}
