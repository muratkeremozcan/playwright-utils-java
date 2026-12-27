# Schema validation

`SchemaValidator` checks a response body, or any other value, against a JSON Schema. A shape adds expected values on top. A failure names every broken field, with its expected and actual value.

## Add the libraries

The validation libraries are optional, so add the ones you need to your test dependencies:

```groovy
dependencies {
  // Every schema validation
  testImplementation 'com.networknt:json-schema-validator:3.0.9'
  // Schemas in YAML files
  testImplementation 'tools.jackson.dataformat:jackson-dataformat-yaml:3.3.1'
}
```

The first library normally brings the second one with it. When a library is absent, the failure names the one to add.

## Validate a body

```java
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import java.util.Map;

class MovieChecks {

  private final SchemaValidator validator = new SchemaValidator();

  void check(Object body) {
    validator.validateSchema("src/test/resources/schemas/movie.json", body);
  }
}
```

The first argument is the schema:

| Form | Example |
| --- | --- |
| File path, as `String`, `Path` or `File` | `"schemas/movie.json"`, `"schemas/movie.yaml"`, `"schemas/movie.yml"` |
| Schema object | A `Map`, a Jackson `JsonNode`, or any object that Jackson writes as a JSON object |

A relative path starts at the working directory of the test run. With Gradle, that is the module's folder.

The second argument is the body: a `Map`, a `JsonNode`, a record or any other value that Jackson can write. A `String` counts as a JSON string, so parse raw JSON text first.

A schema without `$schema` follows JSON Schema 2020-12. Name another draft in `$schema` to use it: draft 4, 6, 7 or 2019-09.

## Expect values with a shape

A schema describes types and limits. A shape states what this one response must hold. It lists only the fields that matter, and the others are ignored.

```java
import static io.github.muratkeremozcan.playwrightutils.schema.Shape.shape;
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;

import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;

class MovieShapeChecks {

  void check(Object body) {
    new SchemaValidator()
        .validateSchema(
            "schemas/movie.json",
            body,
            options()
                .shape(
                    shape()
                        .field("status", 200)
                        .field(
                            "data",
                            shape()
                                .field("name", "Inception")
                                .matching("year", Integer.class, year -> year >= 1900))));
  }
}
```

- `field(name, value)` compares the value. A nested `Shape`, a `Map` or a record compares each field it lists. A `null` component of a record expects `null`. Lists must be equal as a whole. Numbers are equal when their values are, so `8` equals `8.0`.
- `matching(name, type, condition)` converts the value to the type and applies the condition. A value of another JSON type fails, so the text `"1994"` is no `Integer`. A missing field reaches the condition as `null`. A condition that throws counts as a failure.
- `options().shape(Map.of("status", 200))` works for plain values.

## Read the result without an exception

A failure throws `ValidationException` by default. In return mode the validator returns the failed result:

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;

import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import io.github.muratkeremozcan.playwrightutils.schema.ValidationMode;

class MovieResultChecks {

  void print(Object body) {
    var result =
        new SchemaValidator()
            .validateSchema("schemas/movie.json", body, options().mode(ValidationMode.RETURN));

    if (!result.success()) {
      result.errors().forEach(error -> System.out.println(error.path() + ": " + error.message()));
    }
  }
}
```

## Use it in a JUnit test

A validator has no state, so one field serves every test of a class, parallel ones included.

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.options;

import com.microsoft.playwright.Playwright;
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MovieSchemaTest {

  private static final SchemaValidator VALIDATOR = new SchemaValidator();

  @Test
  void returnsMovies() {
    try (var playwright = Playwright.create()) {
      var response = playwright.request().newContext().get("http://localhost:3001/movies");
      var body = new JsonMapper().readTree(response.body());

      VALIDATOR.validateSchema(
          "schemas/movies.json", body, options().shape(Map.of("status", 200)));
    }
  }
}
```

## Options

`options()` holds the defaults. Each method returns a changed copy.

| Method | Default | Meaning |
| --- | --- | --- |
| `shape(Shape)`, `shape(Map)` | Nothing expected | Values that the body must hold |
| `mode(ValidationMode)` | `THROW` | `THROW` throws on failure, `RETURN` returns the failed result |

## Errors

The message of `ValidationException` lists every broken rule:

```text
Schema validation failed with 2 errors:
  /data/name: integer found, string expected (expected: "string", actual: 7)
  /data/year: string found, integer expected (expected: "integer", actual: "1994")
```

`exception.result()` returns the same `ValidationResult` that return mode gives. Each entry of `result.errors()` has these parts:

| Part | Content |
| --- | --- |
| `path` | JSON Pointer to the field, `root` for the whole body, or `schema` when the validation could not run |
| `message` | What is wrong |
| `expected` | The keyword's value from the schema, or the value from the shape |
| `actual` | The value in the body, or `missing` for an absent field |

The message shortens values above 200 characters. The result keeps them whole.

A schema that cannot be used fails in the same way, under the path `schema`:

- The file does not exist. The message holds its absolute path.
- The file does not end in `.json`, `.yaml` or `.yml`, or its content cannot be parsed.
- The schema breaks the rules of JSON Schema, for example with a misspelled `type`.
- A `$ref` leads nowhere or leaves the document. The validator never fetches a reference.
- An optional library is absent.

`format` is not checked, so `"format": "email"` accepts any text. Use `pattern` or a shape condition for such fields.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| Zod, JSON Schema and OpenAPI | JSON Schema |
| `validateSchema(data, schema, options)` as a function, `(schema, data, options)` as a fixture | `validateSchema(schema, body, options)` everywhere |
| The plain function always returns the result | `THROW` and `RETURN` modes apply everywhere |
| Functions in the shape object | `matching(name, type, condition)` |
| `name.first` paths for shapes, `/name/first` for schemas | `/name/first` for both |
| Arrays in a shape never match | Lists in a shape are compared by content |
| JSON Schema draft 7 when the schema names none | JSON Schema 2020-12 |
| `null` bodies and bodies above 1 MB are rejected | The schema decides, at any size |
| `ValidationError.validationResult` | `ValidationException.result()` |
| `schemaFormat`, `validationTime`, `schema` and `uiData` in the result | Left out |
