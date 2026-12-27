package io.github.muratkeremozcan.playwrightutils.schema;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;

class MissingLibraryTest {

  private static final String JSON_FILE = "src/test/resources/schema/movie.json";
  private static final String YAML_FILE = "src/test/resources/schema/movie.yaml";
  private static final String[] YAML_LIBRARY = {"tools.jackson.dataformat.yaml.", "org.snakeyaml."};

  @Test
  void namesTheSchemaLibraryToAdd() throws Exception {
    assertThat(validateWithout(JsonFileProbe.class, "com.networknt."))
        .contains("com.networknt:json-schema-validator");
  }

  @Test
  void namesTheYamlLibraryToAdd() throws Exception {
    assertThat(validateWithout(YamlFileProbe.class, YAML_LIBRARY))
        .contains("tools.jackson.dataformat:jackson-dataformat-yaml");
  }

  @Test
  void validatesAgainstJsonWithoutTheYamlLibrary() throws Exception {
    assertThat(validateWithout(JsonFileProbe.class, YAML_LIBRARY)).contains("/status");
  }

  @Test
  void validatesAgainstYamlWhenBothLibrariesArePresent() throws Exception {
    assertThat(validateWithout(YamlFileProbe.class)).contains("/status");
  }

  private static String validateWithout(Class<?> probe, String... hiddenPackages) throws Exception {
    try (var loader = new HidingClassLoader(List.of(hiddenPackages))) {
      var type = loader.loadClass(probe.getName());
      assertThat(type).isNotSameAs(probe);
      return (String) ((Callable<?>) type.getDeclaredConstructor().newInstance()).call();
    }
  }

  private static String failure(String schema) {
    try {
      new SchemaValidator().validateSchema(schema, Map.of("status", "wrong"));
      return "no failure";
    } catch (ValidationException e) {
      return e.getMessage();
    }
  }

  public static class JsonFileProbe implements Callable<String> {
    @Override
    public String call() {
      return failure(JSON_FILE);
    }
  }

  public static class YamlFileProbe implements Callable<String> {
    @Override
    public String call() {
      return failure(YAML_FILE);
    }
  }

  /** Loads the test classpath again, without the packages that belong to a missing library. */
  private static final class HidingClassLoader extends URLClassLoader {

    private final List<String> hiddenPackages;

    HidingClassLoader(List<String> hiddenPackages) throws IOException {
      super(classpath(), getPlatformClassLoader());
      this.hiddenPackages = hiddenPackages;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
      if (hiddenPackages.stream().anyMatch(name::startsWith)) {
        throw new ClassNotFoundException(name);
      }
      return super.loadClass(name, resolve);
    }

    private static URL[] classpath() throws MalformedURLException {
      var entries =
          Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
              .map(entry -> new File(entry).toURI())
              .toArray(URI[]::new);
      var urls = new URL[entries.length];
      for (var index = 0; index < entries.length; index++) {
        urls[index] = entries[index].toURL();
      }
      return urls;
    }
  }
}
