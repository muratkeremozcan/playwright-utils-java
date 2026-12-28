package com.example.consumer;

import static io.github.muratkeremozcan.playwrightutils.log.Log.log;
import static io.github.muratkeremozcan.playwrightutils.recurse.Recurse.recurse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.Playwright;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.api.ApiResponse;
import io.github.muratkeremozcan.playwrightutils.auth.AuthOptions;
import io.github.muratkeremozcan.playwrightutils.auth.AuthProvider;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSession;
import io.github.muratkeremozcan.playwrightutils.auth.LoginContext;
import io.github.muratkeremozcan.playwrightutils.auth.StorageState;
import io.github.muratkeremozcan.playwrightutils.files.CsvException;
import io.github.muratkeremozcan.playwrightutils.files.CsvReader;
import io.github.muratkeremozcan.playwrightutils.files.PdfException;
import io.github.muratkeremozcan.playwrightutils.files.PdfReader;
import io.github.muratkeremozcan.playwrightutils.files.XlsxException;
import io.github.muratkeremozcan.playwrightutils.files.XlsxReader;
import io.github.muratkeremozcan.playwrightutils.files.ZipReader;
import io.github.muratkeremozcan.playwrightutils.log.LogExtension;
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;

@ExtendWith({LogExtension.class, ApiRequestExtension.class})
class ReadmeConsumerTest {

  record NewMovie(String name, int year) {}

  record Movie(int id, String name, int year) {}

  private static HttpServer server;
  private static String baseUrl;
  private static final AtomicInteger getCalls = new AtomicInteger();

  @BeforeAll
  static void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/movies",
        exchange -> {
          String method = exchange.getRequestMethod();
          String path = exchange.getRequestURI().getPath();
          if ("POST".equals(method) && "/movies".equals(path)) {
            writeJson(exchange, 201, "{\"id\":1,\"name\":\"Inception\",\"year\":2010}");
          } else if ("GET".equals(method) && "/movies/1".equals(path)) {
            int attempt = getCalls.incrementAndGet();
            if (attempt == 1) {
              writeJson(exchange, 404, "{\"error\":\"not ready\"}");
            } else {
              writeJson(exchange, 200, "{\"id\":1,\"name\":\"Inception\",\"year\":2010}");
            }
          } else {
            writeJson(exchange, 404, "{\"error\":\"not found\"}");
          }
        });
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterAll
  static void stopServer() {
    if (server != null) {
      server.stop(0);
    }
  }

  @Test
  void runsJunitReadmeExample(ApiRequest apiRequest) {
    getCalls.set(0);

    ApiResponse<Movie> created =
        log.step(
            "Create a movie",
            () ->
                apiRequest
                    .post("/movies")
                    .baseUrl(baseUrl)
                    .body(new NewMovie("Inception", 2010))
                    .send(Movie.class));

    assertEquals(201, created.status());
    assertEquals("Inception", created.body().name());

    ApiResponse<Movie> fetched =
        recurse(
            () -> apiRequest.get("/movies/" + created.body().id()).baseUrl(baseUrl).send(Movie.class),
            response -> response.status() == 200);

    assertEquals(2010, fetched.body().year());
  }

  @Test
  void runsPlainJavaReadmeExample() {
    getCalls.set(1);

    try (Playwright playwright = Playwright.create()) {
      APIRequestContext context = playwright.request().newContext();
      ApiRequest apiRequest = new ApiRequest(context, baseUrl);

      ApiResponse<Movie> response = apiRequest.get("/movies/1").send(Movie.class);
      assertEquals(200, response.status());
      assertEquals("Inception", response.body().name());

      // Exercises transitive compile-scoped Jackson Databind (JsonNode) from the POM.
      ApiResponse<JsonNode> raw = apiRequest.get("/movies/1").send();
      assertEquals("Inception", raw.body().get("name").stringValue());

      ValidationException chained =
          assertThrows(
              ValidationException.class, () -> raw.validateSchema(Map.of("type", "object")));
      assertTrue(
          chained.getMessage().contains("com.networknt:json-schema-validator"),
          chained.getMessage());
    }
  }

  @Test
  void coreFeaturesWorkWithoutOptionalLibraries(@TempDir Path tempDir) throws IOException {
    // AuthSession works without optional libraries.
    AuthSession session =
        AuthSession.builder(
                new AuthProvider() {
                  @Override
                  public StorageState login(LoginContext context) {
                    return StorageState.ofCookie("app-jwt", "consumer-token", "127.0.0.1");
                  }

                  @Override
                  public Optional<String> extractToken(StorageState storageState) {
                    return storageState.cookie("app-jwt");
                  }

                  @Override
                  public boolean isExpired(String token) {
                    return false;
                  }
                })
            .storageDir(tempDir.resolve("auth"))
            .build();
    assertEquals("consumer-token", session.token(AuthOptions.forUser("reader")));

    // ZipReader needs no optional library.
    byte[] zipBytes = createZip("hello.txt", "from-consumer");
    assertEquals(List.of("hello.txt"), ZipReader.read(zipBytes).entries());
    assertEquals(
        "from-consumer",
        new String(ZipReader.extract(zipBytes, "hello.txt"), StandardCharsets.UTF_8));
  }

  @Test
  void doesNotPullOptionalLibrariesOntoClasspath() {
    List<String> optionalClasses =
        List.of(
            "com.networknt.schema.SchemaRegistry",
            "tools.jackson.dataformat.yaml.YAMLMapper",
            "org.snakeyaml.engine.v2.api.Load",
            "org.apache.poi.xssf.usermodel.XSSFWorkbook",
            "org.apache.pdfbox.Loader",
            "org.apache.commons.csv.CSVFormat");

    for (String className : optionalClasses) {
      assertFalse(isPresent(className), "Optional class should not be transitive: " + className);
    }
  }

  @Test
  void namesMissingOptionalLibraryWhenFeatureIsCalled(@TempDir Path tempDir) throws IOException {
    Path yamlSchema = tempDir.resolve("movie.yaml");
    Files.writeString(yamlSchema, "type: object\n");

    XlsxException xlsx =
        assertThrows(XlsxException.class, () -> XlsxReader.read(new byte[] {1, 2, 3}));
    assertTrue(xlsx.getMessage().contains("org.apache.poi:poi-ooxml"), xlsx.getMessage());

    CsvException csv =
        assertThrows(CsvException.class, () -> CsvReader.readContent("name,year\nDune,2021"));
    assertTrue(csv.getMessage().contains("org.apache.commons:commons-csv"), csv.getMessage());

    PdfException pdf = assertThrows(PdfException.class, () -> PdfReader.read(new byte[] {1, 2, 3}));
    assertTrue(pdf.getMessage().contains("org.apache.pdfbox:pdfbox"), pdf.getMessage());

    ValidationException jsonSchema =
        assertThrows(
            ValidationException.class,
            () ->
                new SchemaValidator()
                    .validateSchema(Map.of("type", "object"), Map.of("id", 1)));
    assertTrue(
        jsonSchema.getMessage().contains("com.networknt:json-schema-validator"),
        jsonSchema.getMessage());

    ValidationException yaml =
        assertThrows(
            ValidationException.class,
            () -> new SchemaValidator().validateSchema(yamlSchema, Map.of("id", 1)));
    assertTrue(
        yaml.getMessage().contains("tools.jackson.dataformat:jackson-dataformat-yaml"),
        yaml.getMessage());
  }

  private static boolean isPresent(String className) {
    try {
      Class.forName(className, false, ReadmeConsumerTest.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException e) {
      return false;
    }
  }

  private static byte[] createZip(String entryName, String content) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry(entryName));
      zip.write(content.getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    return out.toByteArray();
  }

  private static void writeJson(HttpExchange exchange, int status, String body)
      throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }
}
