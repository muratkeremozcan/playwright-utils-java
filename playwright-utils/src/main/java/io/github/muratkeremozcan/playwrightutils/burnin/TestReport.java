package io.github.muratkeremozcan.playwrightutils.burnin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * What the JUnit XML files of one Gradle run say about each top-level test class.
 *
 * @param results the results by test class
 */
record TestReport(Map<AffectedTest, Result> results) {

  private static final Result NONE = new Result(0, 0, 0);

  TestReport {
    results = Map.copyOf(results);
  }

  /** Reads the files below a folder for each module. */
  static TestReport read(Map<String, Path> foldersByModule) {
    var results = new HashMap<AffectedTest, Result>();
    foldersByModule.forEach((module, folder) -> readFolder(module, folder, results));
    return new TestReport(results);
  }

  /** Returns the results of a class, which are all zero when the run did not report it. */
  Result of(AffectedTest test) {
    return results.getOrDefault(test, NONE);
  }

  private static void readFolder(String module, Path folder, Map<AffectedTest, Result> results) {
    if (!Files.isDirectory(folder)) {
      return;
    }
    try (Stream<Path> files = Files.list(folder)) {
      for (var file : files.filter(path -> path.toString().endsWith(".xml")).toList()) {
        readFile(module, file, results);
      }
    } catch (IOException | XMLStreamException e) {
      throw new BurnInException("Could not read the test reports in %s".formatted(folder), e);
    }
  }

  private static void readFile(String module, Path file, Map<AffectedTest, Result> results)
      throws IOException, XMLStreamException {
    var factory = XMLInputFactory.newFactory();
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    try (var input = Files.newInputStream(file)) {
      var reader = factory.createXMLStreamReader(input);
      while (reader.hasNext()) {
        if (reader.next() == XMLStreamReader.START_ELEMENT
            && "testcase".equals(reader.getLocalName())) {
          var className = reader.getAttributeValue(null, "classname");
          // Tests of a nested class are reported as Outer$Inner.
          var test = new AffectedTest(module, className.split("\\$", 2)[0]);
          results.merge(test, readTestCase(reader), Result::plus);
        }
      }
    }
  }

  private static Result readTestCase(XMLStreamReader reader) throws XMLStreamException {
    var skipped = 0;
    var failed = 0;
    for (var event = reader.next();
        event != XMLStreamReader.END_ELEMENT || !"testcase".equals(reader.getLocalName());
        event = reader.next()) {
      if (event == XMLStreamReader.START_ELEMENT) {
        switch (reader.getLocalName()) {
          case "skipped" -> skipped = 1;
          case "failure", "error" -> failed = 1;
          default -> {
            // Output and other details do not change the result.
          }
        }
      }
    }
    return new Result(1, skipped, failed);
  }

  /** How many tests of a class were reported, and how many of those were skipped or failed. */
  record Result(int tests, int skipped, int failed) {

    int executed() {
      return tests - skipped;
    }

    Result plus(Result other) {
      return new Result(tests + other.tests, skipped + other.skipped, failed + other.failed);
    }
  }
}
