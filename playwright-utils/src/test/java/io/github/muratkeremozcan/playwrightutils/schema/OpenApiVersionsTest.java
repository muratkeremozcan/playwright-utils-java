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

class OpenApiVersionsTest {

  private static final String V30 = "3.0.3";
  private static final String V31 = "3.1.0";
  private static final String ROOT = "root";

  @Test
  void admitsNullBesideTypesInOpenApi30() {
    var nullable =
        spec(
            V30,
            get(
                "/n",
                """
                {'type': 'object', 'properties': {
                  'owner': {'$ref': '#/components/schemas/Owner'},
                  'name': {'type': 'string', 'nullable': true},
                  'year': {'type': 'integer', 'nullable': false}}}
                """),
            "'schemas': {'Owner': {'type': 'object', 'nullable': true, 'required': ['id']}}");

    assertThat(errorPaths(nullable, "/n", "{'owner': null, 'name': null}")).isEmpty();
    assertThat(errorPaths(nullable, "/n", "{'owner': {'id': 1}}")).isEmpty();
    assertThat(errorPaths(nullable, "/n", "{'owner': {}, 'name': 1, 'year': null}"))
        .containsExactlyInAnyOrder("/owner/id", "/name", "/year");
  }

  @Test
  void followsTheNullRulesOfEachVersion() {
    var old = "{'properties': {'a': {'type': 'string', 'nullable': true}}}";
    var current = "{'properties': {'a': {'type': ['string', 'null']}}}";
    var body = "{'a': null}";

    assertThat(errorPaths(spec(V30, get("/n", old), ""), "/n", body)).isEmpty();
    assertThat(errorPaths(spec(V31, get("/n", current), ""), "/n", body)).isEmpty();
    assertThat(errorPaths(spec(V31, get("/n", old), ""), "/n", body)).containsExactly("/a");
  }

  @Test
  void admitsNullIntoNullableEnumsWithType() {
    var unit =
        spec(V30, get("/e", "{'type': 'string', 'enum': ['DAY', 'WEEK'], 'nullable': true}"), "");

    assertThat(errorPaths(unit, "/e", "null")).isEmpty();
    assertThat(errorPaths(unit, "/e", "'DAY'")).isEmpty();
    assertThat(errorPaths(unit, "/e", "'MONTH'")).containsExactly(ROOT);
  }

  @Test
  void keepsNullableEnumsWithoutTypeClosed() {
    var closed = spec(V30, get("/u", "{'enum': ['x'], 'nullable': true}"), "");

    assertThat(errorPaths(closed, "/u", "'x'")).isEmpty();
    assertThat(errorPaths(closed, "/u", "null")).containsExactly(ROOT);
    assertThat(errorPaths(closed, "/u", "1")).containsExactly(ROOT);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{'allOf': [{'type': 'string'}], 'nullable': true}",
        "{'oneOf': [{'type': 'string'}], 'nullable': true}",
        "{'allOf': [{'$ref': '#/components/schemas/Text'}], 'nullable': true}",
        "{'$ref': '#/components/schemas/Text', 'nullable': true}"
      })
  void admitsNullIntoNullableCompositions(String schema) {
    var union = spec(V30, get("/u", schema), "'schemas': {'Text': {'type': 'string'}}");

    assertThat(errorPaths(union, "/u", "null")).isEmpty();
    assertThat(errorPaths(union, "/u", "'x'")).isEmpty();
    assertThat(errorPaths(union, "/u", "1")).containsExactly(ROOT);
  }

  @Test
  void readsExclusiveLimitsAsFlagsBeforeOpenApi31() {
    var bounded =
        """
        {'type': 'object', 'properties': {
          'low': {'type': 'number', 'minimum': 0, 'exclusiveMinimum': true},
          'high': {'type': 'number', 'maximum': 10, 'exclusiveMaximum': false}}}
        """;
    var swagger =
        json(
            "{'swagger': '2.0', 'paths': {'/b': {'get': {'responses': {'200': {'schema': %s}}}}}}"
                .formatted(bounded));

    for (var document : List.of(spec(V30, get("/b", bounded), ""), swagger)) {
      assertThat(errorPaths(document, "/b", "{'low': 1, 'high': 10}")).isEmpty();
      assertThat(errorPaths(document, "/b", "{'low': 0}")).containsExactly("/low");
      assertThat(errorPaths(document, "/b", "{'low': -1}")).containsExactly("/low");
      assertThat(errorPaths(document, "/b", "{'high': 11}")).containsExactly("/high");
    }
  }

  @Test
  void readsExclusiveLimitsAsNumbersInOpenApi31() {
    var bounded = spec(V31, get("/b", "{'exclusiveMinimum': 0}"), "");

    assertThat(errorPaths(bounded, "/b", "1")).isEmpty();
    assertThat(errorPaths(bounded, "/b", "0")).containsExactly(ROOT);
  }

  @Test
  void followsReferencesIntoAndOutOfNullableSchemas() {
    var nested =
        json(
            """
            {'openapi': '3.0.3', 'paths': {%s, %s, %s, \
               '/x': {'get': {'responses': {'200': {'$ref': '#/components/schemas/Foo/x-response'}}}}}, \
             'components': {'schemas': { \
               'Foo': {'nullable': true, 'allOf': [{'type': 'object'}], \
                 'properties': {'id': {'type': 'integer'}}, 'x-response': %s}, \
               'Union': {'nullable': true, 'anyOf': [{'type': 'integer'}, {'type': 'string'}]}}}, \
             'x-definitions': { \
               'Foo': {'type': 'string', 'nullable': true}, \
               'Alias': {'$ref': '#/components/schemas/Union/anyOf/0'}}} \
            """
                .formatted(
                    get("/d", "{'$ref': '#/components/schemas/Foo/properties/id'}"),
                    get("/ext", "{'$ref': '#/x-definitions/Foo'}"),
                    get("/alias", "{'$ref': '#/x-definitions/Alias'}"),
                    response("{'type': 'string'}")));

    assertThat(errorPaths(nested, "/d", "1")).isEmpty();
    assertThat(errorPaths(nested, "/d", "'x'")).containsExactly(ROOT);
    assertThat(errorPaths(nested, "/ext", "'ok'")).isEmpty();
    assertThat(errorPaths(nested, "/ext", "null")).isEmpty();
    assertThat(errorPaths(nested, "/ext", "1")).containsExactly(ROOT);
    assertThat(errorPaths(nested, "/alias", "1")).isEmpty();
    assertThat(errorPaths(nested, "/alias", "'x'")).containsExactly(ROOT);
    assertThat(errorPaths(nested, "/x", "'ok'")).isEmpty();
    assertThat(errorPaths(nested, "/x", "1")).containsExactly(ROOT);
  }

  @Test
  void appliesNullableInDefaultResponsesAndComponentsNamedLikeKeywords() {
    var value = "{'type': 'object', 'properties': {'value': {'type': 'string', 'nullable': true}}}";
    var named =
        spec(
            V30,
            "'/default': {'get': {'responses': {'default': %s}}}, %s"
                .formatted(response(value), get("/named", "{'$ref': '#/components/schemas/enum'}")),
            "'schemas': {'enum': %s}".formatted(value));

    assertThat(errorPaths(named, "/default", 500, "{'value': null}")).isEmpty();
    assertThat(errorPaths(named, "/default", 500, "{'value': 1}")).containsExactly("/value");
    assertThat(errorPaths(named, "/named", "{'value': null}")).isEmpty();
    assertThat(errorPaths(named, "/named", "{'value': 1}")).containsExactly("/value");
  }

  @Test
  void keepsPropertiesNamedLikeKeywords() {
    var names =
        spec(
            V30,
            get(
                "/k",
                """
                {'required': ['title'], 'properties': {
                  'title': {'type': 'string'}, 'nullable': {'type': 'boolean'},
                  'default': {'type': 'integer'}, '$ref': {'type': 'string'},
                  'x-rate': {'type': 'integer'}}}
                """),
            "");

    assertThat(
            errorPaths(
                names,
                "/k",
                "{'title': 1, 'nullable': 1, 'default': 'x', '$ref': 1, 'x-rate': 'x'}"))
        .containsExactlyInAnyOrder("/title", "/nullable", "/default", "/$ref", "/x-rate");
  }

  @ParameterizedTest
  @ValueSource(strings = {"3.1.0", "3.2.0"})
  void appliesJsonSchema2020FromOpenApi31(String version) {
    var tuple =
        spec(
            version,
            get(
                "/t",
                """
                {'type': 'array', 'prefixItems': [{'type': 'string'}, {'type': 'integer'}],
                 'items': false}
                """),
            "");

    assertThat(errorPaths(tuple, "/t", "['a', 1]")).isEmpty();
    assertThat(errorPaths(tuple, "/t", "[1, 'a']")).containsExactlyInAnyOrder("/0", "/1");
    assertThat(errorPaths(tuple, "/t", "['a', 1, 2]")).isNotEmpty();
  }

  @Test
  void acceptsBooleanSchemasInOpenApi31Only() {
    assertThat(errorPaths(spec(V31, get("/b", "true"), ""), "/b", "{'any': 1}")).isEmpty();
    assertThat(errorPaths(spec(V31, get("/b", "false"), ""), "/b", "{'any': 1}")).isNotEmpty();
    assertThat(gap(spec(V30, get("/b", "true"), ""), "/b", "GET", 200)).contains("is not a schema");
  }

  @Test
  void validatesSchemasWithAnIdInAnyOrder() {
    var ids =
        spec(
            V31,
            get("/parent", "{'$ref': '#/components/schemas/Foo'}")
                + ","
                + get("/child", "{'$ref': '#/components/schemas/Foo/$defs/Bar'}"),
            """
            'schemas': {'Foo': {'type': 'object',
              '$defs': {'Bar': {'$id': 'https://example.org/Bar', 'type': 'string'}},
              'properties': {'b': {'$ref': '#/components/schemas/Foo/$defs/Bar'}}}}
            """);

    assertThat(errorPaths(ids, "/parent", "{'b': 'x'}")).isEmpty();
    assertThat(errorPaths(ids, "/child", "'x'")).isEmpty();
    assertThat(errorPaths(ids, "/child", "1")).containsExactly(ROOT);
    assertThat(errorPaths(ids, "/parent", "{'b': 1}")).containsExactly("/b");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      value = {
        "https://example.com/foo | #/$defs/Inner",
        "https://example.com/foo | #inner",
        "https://example.com/foo | foo#/$defs/Inner",
        "https://example.com/foo | other",
        "https://example.com/foo | https://example.com/other",
        "relative/foo | #/$defs/Inner",
        "urn:example:foo | #/$defs/Inner",
      })
  void resolvesReferencesAgainstTheEnclosingId(String id, String reference) {
    var resource =
        """
        {'$id': '%s', 'type': 'object', \
         '$defs': {'Inner': {'$anchor': 'inner', 'type': 'integer'}}, \
         'properties': {'v': {'$ref': '%s'}}} \
        """
            .formatted(id, reference);
    // A name that is a keyword elsewhere must not hide the schema.
    var other = "'default': {'$id': 'https://example.com/other', 'type': 'integer'}";
    var decoy = "'Inner': {'type': 'string'}";
    var inline = spec(V31, get("/r", resource), "'schemas': {%s, %s}".formatted(other, decoy));
    var referenced =
        spec(
            V31,
            get("/r", "{'$ref': '#/components/schemas/Foo'}"),
            "'schemas': {'Foo': %s, %s, %s}".formatted(resource, other, decoy));

    for (var document : List.of(inline, referenced)) {
      assertThat(errorPaths(document, "/r", "{'v': 1}")).isEmpty();
      assertThat(errorPaths(document, "/r", "{'v': 'bad'}")).containsExactly("/v");
    }
  }

  @Test
  void ignoresIdsInOpenApi30() {
    var ids =
        spec(
            V30,
            get(
                "/r",
                """
                {'$id': 'https://example.com/foo',
                 'properties': {'v': {'$ref': '#/components/schemas/Text'}}}
                """),
            "'schemas': {'Text': {'type': 'string'}}");

    assertThat(errorPaths(ids, "/r", "{'v': 1}")).containsExactly("/v");
  }

  @Test
  void rejectsDynamicReferences() {
    assertThat(gap(spec(V31, get("/r", "{'$dynamicRef': '#node'}"), ""), "/r", "GET", 200))
        .contains("Unsupported $dynamicRef \"#node\"");
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '`',
      value = {
        "{'openapi': '4.0.0', 'paths': {}} | The openapi version \"4.0.0\" is not supported",
        "{'openapi': '', 'paths': {}}      | The openapi version \"\" is not supported",
        "{'openapi': null, 'paths': {}}    | The openapi version \"\" is not supported",
        "{'swagger': '1.2', 'paths': {}}   | The swagger version \"1.2\" is not supported",
      })
  void rejectsUnknownVersions(String document, String message) {
    assertThat(gap(json(document), "/r", "GET", 200)).startsWith(message);
  }
}
