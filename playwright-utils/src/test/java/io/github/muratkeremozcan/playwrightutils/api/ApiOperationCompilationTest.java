package io.github.muratkeremozcan.playwrightutils.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Compiles calls that differ only in their inputs, so an error can come only from the input. */
class ApiOperationCompilationTest {

  private static final String SOURCE =
      """
      import io.github.muratkeremozcan.playwrightutils.api.ApiOperation;
      import io.github.muratkeremozcan.playwrightutils.api.ApiRequest;
      import java.util.HashMap;

      class Snippet {
        record NewMovie(String name) {}
        record Movie(int id, String name) {}
        record MovieQuery(int page) {}

        static ApiOperation<Movie, NewMovie, MovieQuery> createMovie() {
          return new ApiOperation<>("POST", "/movies", Movie.class);
        }

        static ApiOperation<Movie, Void, Void> getMovie() {
          return new ApiOperation<>("GET", "/movies/1", Movie.class);
        }

        static void call(ApiRequest apiRequest) {
          CALL;
        }
      }
      """;

  @TempDir private Path classes;

  @ParameterizedTest
  @ValueSource(
      strings = {
        "apiRequest.operation(createMovie()).body(new NewMovie(\"a\")).query(new MovieQuery(1))",
        "Movie movie = apiRequest.operation(createMovie()).send().body()",
        "Movie movie = apiRequest.operation(getMovie()).header(\"a\", \"b\").send().body()"
      })
  void acceptsTheTypesOfTheOperation(String call) {
    assertThat(errorsOf(call)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "apiRequest.operation(createMovie()).body(new MovieQuery(1))",
        "apiRequest.operation(createMovie()).body(\"{}\")",
        "apiRequest.operation(createMovie()).query(new NewMovie(\"a\"))",
        "apiRequest.operation(createMovie()).query(new HashMap<String, Integer>())",
        "apiRequest.operation(getMovie()).body(new NewMovie(\"a\"))",
        "apiRequest.operation(getMovie()).query(new MovieQuery(1))"
      })
  void rejectsInputsOfAnotherType(String call) {
    assertThat(errorsOf(call))
        .singleElement()
        .satisfies(error -> {
          assertThat(error.getCode()).isEqualTo("compiler.err.prob.found.req");
          assertThat(error.getMessage(Locale.ROOT)).contains("cannot be converted to");
        });
  }

  @Test
  void rejectsAnotherResponseType() {
    assertThat(errorsOf("String body = apiRequest.operation(getMovie()).send().body()"))
        .singleElement()
        .satisfies(error -> assertThat(error.getCode()).isEqualTo("compiler.err.prob.found.req"));
  }

  private List<Diagnostic<? extends JavaFileObject>> errorsOf(String call) {
    var source =
        new SimpleJavaFileObject(URI.create("string:///Snippet.java"), JavaFileObject.Kind.SOURCE) {
          @Override
          public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return SOURCE.replace("CALL", call);
          }
        };
    var diagnostics = new DiagnosticCollector<JavaFileObject>();
    var options =
        List.of(
            "-classpath",
            System.getProperty("java.class.path"),
            "-d",
            classes.toString(),
            "-proc:none");
    var compiled =
        ToolProvider.getSystemJavaCompiler()
            .getTask(null, null, diagnostics, options, null, List.of(source))
            .call();
    var errors =
        diagnostics.getDiagnostics().stream()
            .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
            .toList();
    assertThat(compiled).isEqualTo(errors.isEmpty());
    return errors;
  }
}
