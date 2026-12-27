package io.github.muratkeremozcan.playwrightutils.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OptionalLibrariesTest {

  private static final String POI = "org.apache.poi.";
  private static final String PDFBOX = "org.apache.pdfbox.";
  private static final String COMMONS_CSV = "org.apache.commons.csv.";

  @ParameterizedTest
  @CsvSource({
    "CsvReader, export_alerts.csv, org.apache.commons.csv., org.apache.commons:commons-csv",
    "XlsxReader, transactions_export.xlsx, org.apache.poi., org.apache.poi:poi-ooxml",
    "PdfReader, simple.pdf, org.apache.pdfbox., org.apache.pdfbox:pdfbox"
  })
  void namesTheLibraryThatIsMissing(
      String reader, String sample, String hiddenPackage, String coordinate) throws IOException {
    try (var loader = new HidingClassLoader(hiddenPackage)) {
      assertThatThrownBy(() -> read(loader, reader, sample))
          .isInstanceOf(InvocationTargetException.class)
          .cause()
          .hasMessageContaining(coordinate)
          .hasMessageContaining(Samples.path(sample).toString())
          .hasCauseInstanceOf(NoClassDefFoundError.class)
          .extracting(e -> e.getClass().getSimpleName())
          .isEqualTo(reader.replace("Reader", "Exception"));
    }
  }

  @Test
  void readsEachFormatWithoutTheLibrariesOfTheOthers() throws Exception {
    try (var loader = new HidingClassLoader(POI, PDFBOX)) {
      assertThat(read(loader, "CsvReader", "export_alerts.csv")).isNotNull();
    }
    try (var loader = new HidingClassLoader(POI, COMMONS_CSV)) {
      assertThat(read(loader, "PdfReader", "simple.pdf")).isNotNull();
    }
    try (var loader = new HidingClassLoader(PDFBOX, COMMONS_CSV)) {
      assertThat(read(loader, "XlsxReader", "transactions_export.xlsx")).isNotNull();
    }
    try (var loader = new HidingClassLoader("org.apache.")) {
      assertThat(read(loader, "ZipReader", "cases_export.zip")).isNotNull();
    }
  }

  @Test
  void exposesNoLibraryTypeInThePublicApi() throws Exception {
    var publicTypes = publicTypes();

    assertThat(publicTypes).contains(CsvReader.class, XlsxFile.class, PdfFile.class);
    assertThat(publicTypes)
        .flatExtracting(OptionalLibrariesTest::signatures)
        .isNotEmpty()
        .noneMatch(signature -> signature.contains("org.apache."));
  }

  private static List<String> signatures(Class<?> type) {
    return Stream.of(
            Stream.of(type.toGenericString(), String.valueOf(type.getGenericSuperclass())),
            Arrays.stream(type.getMethods()).map(Object::toString),
            Arrays.stream(type.getConstructors()).map(Object::toString),
            Arrays.stream(type.getFields()).map(Object::toString))
        .flatMap(signature -> signature)
        .toList();
  }

  private static List<Class<?>> publicTypes() throws Exception {
    var name = CsvReader.class.getPackageName();
    var classes =
        Path.of(CsvReader.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    try (var files = Files.list(classes.resolve(name.replace('.', '/')))) {
      return files
          .map(file -> file.toFile().getName())
          .filter(file -> file.endsWith(".class") && !"package-info.class".equals(file))
          .<Class<?>>map(file -> load(name + "." + file.replace(".class", "")))
          .filter(type -> Modifier.isPublic(type.getModifiers()))
          .toList();
    }
  }

  private static Class<?> load(String name) {
    try {
      return Class.forName(name);
    } catch (ClassNotFoundException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Object read(ClassLoader loader, String reader, String sample) throws Exception {
    var type = loader.loadClass(CsvReader.class.getPackageName() + "." + reader);
    assertThat(type.getClassLoader()).isSameAs(loader);
    return type.getMethod("read", Path.class).invoke(null, Samples.path(sample));
  }

  /** Loads the test classpath afresh, as if the given packages were not on it. */
  private static final class HidingClassLoader extends URLClassLoader {

    private final List<String> hidden;

    HidingClassLoader(String... hiddenPackages) {
      super(classpath(), getPlatformClassLoader());
      hidden = List.of(hiddenPackages);
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      if (hidden.stream().anyMatch(name::startsWith)) {
        throw new ClassNotFoundException(name);
      }
      return super.findClass(name);
    }

    private static URL[] classpath() {
      return Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
          .map(HidingClassLoader::url)
          .toArray(URL[]::new);
    }

    private static URL url(String entry) {
      try {
        return Path.of(entry).toUri().toURL();
      } catch (MalformedURLException e) {
        throw new IllegalStateException(e);
      }
    }
  }
}
