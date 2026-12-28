package io.github.muratkeremozcan.playwrightutils.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muratkeremozcan.playwrightutils.schema.ValidationException;
import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ApiResponseWithoutSchemaLibraryTest {

  @Test
  void worksUntilValidationNeedsTheLibrary() throws Exception {
    try (var loader = new LoaderWithoutSchemaLibrary()) {
      var probe = loader.loadClass(Probe.class.getName());
      assertThat(probe).isNotSameAs(Probe.class);

      var outcome = ((Callable<?>) probe.getDeclaredConstructor().newInstance()).call();

      assertThat(outcome)
          .asString()
          .startsWith("200 body ")
          .contains("com.networknt:json-schema-validator");
    }
  }

  public static class Probe implements Callable<String> {
    @Override
    public String call() {
      // Reflection on the methods resolves every type that the class mentions.
      assertThat(ApiResponse.class.getDeclaredMethods()).isNotEmpty();
      var response = new ApiResponse<>(200, "body", new JsonMapper().readTree("{}"));
      var usable = response.status() + " " + response.body() + " ";
      try {
        response.validateSchema(Map.of("type", "object"));
        return usable + "no failure";
      } catch (ValidationException e) {
        return usable + e.getMessage();
      }
    }
  }

  /** Loads the test classpath again, without the optional schema library. */
  private static final class LoaderWithoutSchemaLibrary extends URLClassLoader {

    LoaderWithoutSchemaLibrary() throws IOException {
      super(classpath(), getPlatformClassLoader());
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (name.startsWith("com.networknt.")) {
        throw new ClassNotFoundException(name);
      }
      return super.loadClass(name, resolve);
    }

    private static URL[] classpath() throws MalformedURLException {
      var entries = System.getProperty("java.class.path").split(File.pathSeparator);
      var urls = new URL[entries.length];
      for (var index = 0; index < entries.length; index++) {
        urls[index] = new File(entries[index]).toURI().toURL();
      }
      return urls;
    }
  }
}
