package io.github.muratkeremozcan.playwrightutils.schema;

import static io.github.muratkeremozcan.playwrightutils.schema.Specs.errorPaths;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.gap;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.get;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.json;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.response;
import static io.github.muratkeremozcan.playwrightutils.schema.Specs.spec;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

class OpenApiStrictTest {

  private static final String V30 = "3.0.3";
  private static final String V31 = "3.1.0";
  private static final String ROOT = "root";

  private static final JsonNode MOVIES =
      spec(
          V30,
          get("/movies", "{'$ref': '#/components/schemas/MovieList'}")
              + ","
              + get("/movies/{id}", "{'$ref': '#/components/schemas/Composed'}"),
          """
          'schemas': {
            'Movie': {
              'type': 'object',
              'required': ['id', 'genre'],
              'properties': {
                'id': {'type': 'integer'}, 'genre': {'$ref': '#/components/schemas/Genre'}}},
            'Genre': {'type': 'string', 'enum': ['drama', 'comedy']},
            'MovieList': {
              'type': 'object',
              'properties': {
                'data': {'type': 'array', 'items': {'$ref': '#/components/schemas/Movie'}}}},
            'Composed': {'allOf': [
              {'$ref': '#/components/schemas/Movie'},
              {'type': 'object', 'properties': {
                'extra': {'oneOf': [{'$ref': '#/components/schemas/Genre'}, {'type': 'integer'}]},
                'alt': {'anyOf': [{'$ref': '#/components/schemas/Genre'}, {'type': 'null'}]}}}]}}
          """);

  @Test
  void validatesReferencesInArrayItems() {
    assertThat(errorPaths(MOVIES, "/movies", "{'data': [{'id': 1, 'genre': 'drama'}]}")).isEmpty();
    assertThat(errorPaths(MOVIES, "/movies", "{'data': [{'id': 1, 'genre': 'horror'}]}"))
        .containsExactly("/data/0/genre");
  }

  @Test
  void validatesReferencesInsideCompositions() {
    var path = "/movies/{id}";

    assertThat(errorPaths(MOVIES, path, "{'id': 1, 'genre': 'comedy', 'extra': 3, 'alt': null}"))
        .isEmpty();
    assertThat(errorPaths(MOVIES, path, "{'id': 1, 'genre': 'x'}")).containsExactly("/genre");
    assertThat(errorPaths(MOVIES, path, "{'id': 1, 'genre': 'drama', 'extra': 'x'}"))
        .containsExactly("/extra");
    assertThat(errorPaths(MOVIES, path, "{'id': 1, 'genre': 'drama', 'alt': 'x'}"))
        .containsExactly("/alt");
  }

  @ParameterizedTest
  @ValueSource(strings = {"/movies/42", "/movies/42?expand=true", "/movies/42#top"})
  void matchesConcretePathsToTheirTemplate(String path) {
    assertThat(errorPaths(MOVIES, path, "{'id': 1, 'genre': 'drama'}")).isEmpty();
    assertThat(errorPaths(MOVIES, path, "{'genre': 'drama'}")).containsExactly("/id");
  }

  @Test
  void followsRecursiveSchemasAtAnyDepth() {
    var tree =
        spec(
            V30,
            get("/tree", "{'$ref': '#/components/schemas/Node'}"),
            """
            'schemas': {'Node': {'type': 'object', 'required': ['name'], 'properties': {
              'name': {'type': 'string'},
              'children': {'type': 'array', 'items': {'$ref': '#/components/schemas/Node'}}}}}
            """);
    var body = "{'name': 'a', 'children': [{'name': 'b', 'children': [{'name': %s}]}]}";

    assertThat(errorPaths(tree, "/tree", body.formatted("'c'"))).isEmpty();
    assertThat(errorPaths(tree, "/tree", body.formatted("1")))
        .containsExactly("/children/0/children/0/name");
  }

  @Test
  void decodesEscapesInReferences() {
    var escaped =
        spec(
            V30,
            get(
                "/escaped",
                """
                {'type': 'object', 'properties': {
                  'slash': {'$ref': '#/components/schemas/a~1b'},
                  'tilde': {'$ref': '#/components/schemas/c~0d'},
                  'percent': {'$ref': '#/components/schemas/e%20f'},
                  'plus': {'$ref': '#/components/schemas/g+h'}}}
                """),
            """
            'schemas': {'a/b': {'type': 'string'}, 'c~d': {'type': 'integer'},
              'e f': {'type': 'boolean'}, 'g+h': {'type': 'integer'}}
            """);

    assertThat(
            errorPaths(
                escaped, "/escaped", "{'slash': 's', 'tilde': 1, 'percent': true, 'plus': 1}"))
        .isEmpty();
    assertThat(
            errorPaths(
                escaped, "/escaped", "{'slash': 1, 'tilde': 's', 'percent': 's', 'plus': 's'}"))
        .containsExactlyInAnyOrder("/slash", "/tilde", "/percent", "/plus");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "#/components/schemas/Foo%2Fproperties%2Fname",
        "#%2Fcomponents%2Fschemas%2FFoo%2Fproperties%2Fname"
      })
  void decodesTheWholeFragmentBeforeItSplitsIt(String reference) {
    for (var version : List.of(V30, V31)) {
      var encoded =
          spec(
              version,
              get("/r", "{'$ref': '%s'}".formatted(reference)),
              "'schemas': {'Foo': {'properties': {'name': {'type': 'string'}}}}");

      assertThat(errorPaths(encoded, "/r", "'x'")).isEmpty();
      assertThat(errorPaths(encoded, "/r", "1")).containsExactly(ROOT);
    }
  }

  @Test
  void triesTheExactStatusThenItsRangeThenTheDefault() {
    var responses =
        spec(
            V30,
            """
            '/r': {'get': {'responses': { \
              '200': {'$ref': '#/components/responses/Ok'}, \
              '404': %s, '4XX': %s, '5xx': %s, 'default': %s}}} \
            """
                .formatted(
                    response("{'required': ['missing']}"),
                    response("{'required': ['error']}"),
                    response("{'required': ['crash']}"),
                    response("{'required': ['fault']}")),
            "'responses': {'Ok': %s}".formatted(response("{'type': 'string'}")));

    assertThat(errorPaths(responses, "/r", 200, "'ok'")).isEmpty();
    assertThat(errorPaths(responses, "/r", 200, "1")).containsExactly(ROOT);
    assertThat(errorPaths(responses, "/r", 404, "{}")).containsExactly("/missing");
    assertThat(errorPaths(responses, "/r", 409, "{}")).containsExactly("/error");
    assertThat(errorPaths(responses, "/r", 503, "{}")).containsExactly("/crash");
    assertThat(errorPaths(responses, "/r", 302, "{}")).containsExactly("/fault");
  }

  @Test
  void followsReferencesFromPathItems() {
    var shared =
        json(
            """
            {'openapi': '3.0.3', \
             'paths': {'/a/{id}': {'$ref': '#/x-items/first'}}, \
             'x-items': {'first': {'$ref': '#/x-items/second'}, \
               'second': {'get': {'responses': {'200': %s}}}}} \
            """
                .formatted(response("{'type': 'string'}")));

    assertThat(errorPaths(shared, "/a/1", "'x'")).isEmpty();
    assertThat(errorPaths(shared, "/a/1", "1")).containsExactly(ROOT);
  }

  @ParameterizedTest
  @CsvSource({
    "application/problem+json",
    "application/json; charset=utf-8",
    "Application/JSON",
    "application/vnd.movies.v1+json;version=1",
    "application/*",
    "*/*",
  })
  void acceptsMediaTypesThatDescribeJson(String mediaType) {
    var problem = withContent("'text/plain': %s, '%s': %s", mediaType);

    assertThat(errorPaths(problem, "/p", "'x'")).isEmpty();
    assertThat(errorPaths(problem, "/p", "1")).containsExactly(ROOT);
  }

  @Test
  void prefersTheExactJsonMediaType() {
    var both = withContent("'application/problem+json': %s, '%s': %s", "application/json");

    assertThat(errorPaths(both, "/p", "'x'")).isEmpty();
    assertThat(errorPaths(both, "/p", "1")).containsExactly(ROOT);
  }

  @ParameterizedTest
  @ValueSource(strings = {"text/html", "application/jsonp", "application/json-seq", "text/*"})
  void rejectsMediaTypesThatDescribeNoJson(String mediaType) {
    assertThat(gap(withContent("'text/plain': %s, '%s': %s", mediaType), "/p", "GET", 200))
        .isEqualTo("No JSON response schema is documented for GET /p 200");
  }

  @Test
  void supportsSwagger2() {
    var swagger =
        json(
            """
            {'swagger': '2.0',
             'paths': {'/s': {'get': {'responses': {
               '200': {'schema': {'$ref': '#/definitions/Thing'}},
               '204': {'description': 'empty'}}}}},
             'definitions': {'Thing': {'type': 'object', 'required': ['id']}}}
            """);

    assertThat(errorPaths(swagger, "/s", "{'id': 1}")).isEmpty();
    assertThat(errorPaths(swagger, "/s", "{}")).containsExactly("/id");
    assertThat(gap(swagger, "/s", "GET", 204)).contains("No JSON response schema");
  }

  @Test
  void ignoresValuesThatLookLikeReferences() {
    var examples =
        spec(
            V30,
            get(
                "/e",
                """
                {'type': 'object', 'example': {'$ref': '#/nowhere'},
                 'x-note': {'$ref': '#/nowhere'},
                 'properties': {
                   'example': {'type': 'string'},
                   'kind': {'enum': [{'$ref': '#/nowhere'}]}}}
                """),
            "");

    assertThat(errorPaths(examples, "/e", "{'example': 'x'}")).isEmpty();
    assertThat(errorPaths(examples, "/e", "{'example': 1, 'kind': 1}"))
        .containsExactlyInAnyOrder("/example", "/kind");
  }

  @Test
  void rejectsArrayPositionsWithLeadingZeros() {
    var schemas =
        """
        'schemas': {'Union': {'anyOf': [{'type': 'string'}, {'type': 'integer'}]},
          'Codes': {'01': {'type': 'boolean'}}}
        """;
    var positions =
        spec(
            V30,
            get("/zero", "{'$ref': '#/components/schemas/Union/anyOf/01'}")
                + ","
                + get("/canonical", "{'$ref': '#/components/schemas/Union/anyOf/1'}")
                + ","
                + get("/key", "{'$ref': '#/components/schemas/Codes/01'}"),
            schemas);

    assertThat(gap(positions, "/zero", "GET", 200)).contains("Unresolved $ref");
    assertThat(errorPaths(positions, "/canonical", "2")).isEmpty();
    assertThat(errorPaths(positions, "/canonical", "'x'")).containsExactly(ROOT);
    assertThat(errorPaths(positions, "/key", "true")).isEmpty();
    assertThat(errorPaths(positions, "/key", "1")).containsExactly(ROOT);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "GET    | /nope   | 200 | Path \"/nope\" is not documented in the OpenAPI document",
        "PATCH  | /movies | 200 | Method PATCH is not documented for path \"/movies\"",
        "GET | /movies | 500 | Status 500 is not documented for GET /movies 500 (documented: 200,"
            + " 204)",
        "GET    | /movies | 204 | No JSON response schema is documented for GET /movies 204",
        "GET    | /empty  | 200 | No responses are documented for GET /empty 200",
        "GET    |         | 200 | The OpenAPI lookup needs a path",
        "GET    | ' '     | 200 | The OpenAPI lookup needs a path",
        "       | /movies | 200 | The OpenAPI lookup needs a method",
        "       |         | 200 | The OpenAPI lookup needs a path and a method",
      })
  void describesEachGap(String method, String path, int status, String message) {
    var gaps =
        spec(
            V30,
            """
            '/movies': {'get': {'responses': {'200': %s, '204': {'description': 'empty'}}}}, \
            '/empty': {'get': {}} \
            """
                .formatted(response("{'type': 'object'}")),
            "");

    assertThat(gap(gaps, path, method, status)).isEqualTo(message);
  }

  @Test
  void rejectsDocumentsWithoutPaths() {
    assertThat(gap(json("{'openapi': '3.0.0'}"), "/a", "GET", 200))
        .isEqualTo("The OpenAPI document has no \"paths\" object");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      value = {
        "#/components/schemas/Missing | Unresolved $ref \"#/components/schemas/Missing\"",
        "https://example.com/schema.json | Unsupported $ref \"https://example.com/schema.json\"",
        "other.yaml#/Movie | Unsupported $ref \"other.yaml#/Movie\"",
        "#Movie | Unresolved $ref \"#Movie\"",
        "#/%zz | Invalid $ref \"#/%zz\": malformed percent-encoding",
      })
  void namesReferencesThatLeadNowhere(String reference, String problem) {
    for (var version : List.of(V30, V31)) {
      var broken =
          spec(
              version,
              get(
                  "/b",
                  "{'properties': {'deep': {'type': 'array', 'items': {'$ref': '%s'}}}}"
                      .formatted(reference)),
              "");

      assertThat(gap(broken, "/b", "GET", 200))
          .startsWith("The response schema for GET /b 200 has invalid references: " + problem);
    }
  }

  @Test
  void namesEveryBrokenReference() {
    var broken =
        spec(
            V30,
            get("/b", "{'allOf': [{'$ref': '#/components/schemas/A'}, {'$ref': 'b.json'}]}"),
            "'schemas': {'A': {'items': {'$ref': '#/c'}}}");

    assertThat(gap(broken, "/b", "GET", 200)).contains("\"b.json\"", "\"#/c\"");
  }

  @Test
  void explainsBrokenResponseReferences() {
    var responses =
        """
        'responses': {'A': {'$ref': '#/components/responses/B'},
          'B': {'$ref': '#/components/responses/A'}}
        """;
    var paths = "'/b': {'get': {'responses': {'200': {'$ref': '#/components/responses/%s'}}}}";

    assertThat(gap(spec(V30, paths.formatted("Gone"), responses), "/b", "GET", 200))
        .isEqualTo("Unresolved $ref \"#/components/responses/Gone\" while resolving GET /b 200");
    assertThat(gap(spec(V30, paths.formatted("A"), responses), "/b", "GET", 200))
        .isEqualTo("Circular $ref \"#/components/responses/A\" while resolving GET /b 200");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{'$ref': '#/components/schemas/A'}",
        "{'allOf': [{'$ref': '#/components/schemas/A'}]}"
      })
  void rejectsSchemasThatOnlyReferToThemselves(String schema) {
    var loop =
        spec(
            V30,
            get("/b", "{'$ref': '#/components/schemas/A'}"),
            "'schemas': {'A': %s}".formatted(schema));

    assertThat(gap(loop, "/b", "GET", 200)).contains("a $ref leads back to itself");
  }

  @Test
  void rejectsSchemasThatAreNotValid() {
    var misspelled =
        spec(
            V30,
            get("/b", "{'properties': {'m': {'$ref': '#/components/schemas/Movie'}}}"),
            "'schemas': {'Movie': {'type': 'strng'}}");

    assertThat(gap(misspelled, "/b", "GET", 200)).contains("Movie/type");
    assertThat(gap(spec(V30, get("/b", "'text'"), ""), "/b", "GET", 200))
        .isEqualTo("The response schema for GET /b 200 is not a schema");
  }

  /** The other media type asks for a number, the given one for text. */
  private static JsonNode withContent(String content, String mediaType) {
    return spec(
        V30,
        "'/p': {'get': {'responses': {'200': {'content': {%s}}}}}"
            .formatted(
                content.formatted(
                    "{'schema': {'type': 'integer'}}",
                    mediaType,
                    "{'schema': {'type': 'string'}}")),
        "");
  }
}
