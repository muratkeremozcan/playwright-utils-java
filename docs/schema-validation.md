# Schema validation

`validateSchema` checks a response body, or any other value, against an OpenAPI document or a JSON Schema. A shape adds expected values on top. A failure names every broken field, with its expected and actual value.

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import java.util.Map;

class CreateMovie {

  record Movie(int id, String name) {}

  record CreateMovieResponse(int status, Movie data) {}

  Movie create(ApiRequest apiRequest, Map<String, Object> movie) {
    var response =
        apiRequest
            .post("/movies")
            .body(movie)
            .send(CreateMovieResponse.class)
            .validateSchema("openapi.yml", at("/movies", "POST", 200).strict());

    return response.body().data();
  }
}
```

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

## Validate a response

`validateSchema` on an `ApiResponse` returns the response with the result attached, so the chain keeps its status and its typed body. `response.validationResult()` returns the result.

The check runs on what the server sent. Fields that your record lacks are still checked. A missing or unreadable body fails. An empty text body counts as an empty string.

The status in `at(...)` chooses the documented response. It does not check the status of the response, so assert `response.status()` too.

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

## Validate against an OpenAPI document

A schema with an `openapi` or `swagger` field is an OpenAPI document. Swagger 2.0 and OpenAPI 3.0, 3.1 and later 3.x versions work, as a file or as an object. `at(path, method, status)` chooses the documented response:

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;

import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import java.util.Map;

class MovieContractChecks {

  void check(Object body) {
    new SchemaValidator()
        .validateSchema(
            "openapi.yml",
            body,
            at("/movies/42", "GET", 200).strict().shape(Map.of("status", 200)));
  }
}
```

- **Path:** the documented path or a concrete one. `/movies/42` finds `/movies/{id}`. An exact path wins over a template, and the template with the most literal text wins over the others. A query string is ignored.
- **Method:** in upper or lower case.
- **Status:** the exact status is tried first, then its range such as `4XX`, then `default`.
- **Media type:** `application/json` is tried first, then other JSON types such as `application/problem+json`, then `application/*` and `*/*`.
- **References:** every `$ref` inside the document is followed at any depth, recursive schemas included. A broken one fails, even when the body does not use it. A remote one is never fetched.

### Strict mode

Use `strict()` for contract tests. The validation then fails when the document does not describe the response:

| Gap | Message |
| --- | --- |
| No path or method given | `The OpenAPI lookup needs a path and a method` |
| Unknown path | `Path "/actors" is not documented in the OpenAPI document` |
| Unknown method | `Method DELETE is not documented for path "/movies"` |
| Unknown status | `Status 500 is not documented for GET /movies 500 (documented: 200, 404)` |
| No JSON schema | `No JSON response schema is documented for POST /movies 400` |

Without `strict()`, each of these gaps logs a warning, and the body only needs a numeric `status`. The same happens when you pass an OpenAPI document without `at(...)`. A broken `$ref` in a schema that was found fails in both modes.

`at(...)` and `strict()` need an OpenAPI document and fail with any other schema.

### Version rules

- Swagger 2.0 and OpenAPI 3.0: `nullable: true` admits `null` beside a `type`, including into its `enum`, and beside `$ref`, `allOf`, `oneOf` or `anyOf`. `exclusiveMinimum` and `exclusiveMaximum` are flags.
- OpenAPI 3.1 and later: schemas follow JSON Schema 2020-12. `nullable` has no meaning there, so use `type: [string, "null"]`. `$id` and `$anchor` work inside the document. `$dynamicRef` is not supported and fails.
- `readOnly`, `writeOnly` and `discriminator` change nothing in any version.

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

`ApiRequestExtension` injects the request utility, and `SchemaValidatorExtension` injects a validator for bodies that you already hold:

```java
import static io.github.muratkeremozcan.playwrightutils.schema.ValidateSchemaOptions.at;

import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidator;
import io.github.muratkeremozcan.playwrightutils.schema.SchemaValidatorExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@ExtendWith({ApiRequestExtension.class, SchemaValidatorExtension.class})
class MovieSchemaTest {

  @Test
  void chainsTheValidation(ApiRequest apiRequest) {
    apiRequest.get("/movies").send().validateSchema("openapi.yml", at("/movies", "GET", 200).strict());
  }

  @Test
  void validatesABody(ApiRequest apiRequest, SchemaValidator validator) {
    var body = apiRequest.get("/movies").send().body();

    validator.validateSchema("openapi.yml", body, at("/movies", "GET", 200).strict());
  }
}
```

A validator has no state, so `new SchemaValidator()` in a shared field works as well, parallel tests included.

## Options

`options()` holds the defaults, and `at(...)` adds the documented response to them. Each method returns a changed copy.

| Method | Default | Meaning |
| --- | --- | --- |
| `shape(Shape)`, `shape(Map)` | Nothing expected | Values that the body must hold |
| `at(path, method, status)` | None | The response to look up in an OpenAPI document. It starts the chain |
| `strict()` | Off | A gap in the OpenAPI document fails |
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
- An OpenAPI document has a gap in strict mode, a broken reference or an unknown version.

`format` is not checked, so `"format": "email"` accepts any text. Use `pattern` or a shape condition for such fields.

## Differences from TypeScript

| TypeScript | Java |
| --- | --- |
| Zod, JSON Schema and OpenAPI | JSON Schema and OpenAPI |
| `validateSchema(data, schema, options)` as a function, `(schema, data, options)` as a fixture | `validateSchema(schema, body, options)` everywhere |
| The plain function always returns the result | `THROW` and `RETURN` modes apply everywhere |
| Functions in the shape object | `matching(name, type, condition)` |
| `name.first` paths for shapes, `/name/first` for schemas | `/name/first` for both |
| Arrays in a shape never match | Lists in a shape are compared by content |
| JSON Schema draft 7 when the schema names none | JSON Schema 2020-12 |
| `path`, `endpoint`, `method` and `status`, with 200 as the default status | `at(path, method, status)` |
| `strictOpenApi: true` | `strict()` |
| Templates, status ranges and nested references need strict mode | Both modes find them |
| The fallback also needs `data` to be an object, and a missing path or method causes no warning | The fallback needs a numeric `status` only, and always warns |
| OpenAPI options are ignored for a JSON Schema | They fail |
| `*/*` counts as no JSON schema | It counts when no JSON type is documented |
| `response.validationResult` | `response.validationResult()` |
| `null` bodies and bodies above 1 MB are rejected | The schema decides, at any size |
| `ValidationError.validationResult` | `ValidationException.result()` |
| `schemaFormat`, `validationTime`, `schema` and `uiData` in the result | Left out |
