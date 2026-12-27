package io.github.muratkeremozcan.playwrightutils.log;

import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Turns messages and objects into log entries. */
final class LogFormat {

  private static final JsonMapper JSON =
      JsonMapper.builder()
          .enable(SerializationFeature.INDENT_OUTPUT)
          // Without this, an object that has no getters prints as "{ }" and loses its content.
          .enable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
          .build();
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("'['HH:mm:ss'] '");
  private static final Pattern ANSI_CODE = Pattern.compile("\u001B\\[[0-9;:?]*[a-zA-Z]");

  private LogFormat() {}

  static String text(Object message) {
    if (message instanceof CharSequence characters) {
      return characters.isEmpty() ? "(empty message)" : characters.toString();
    }
    var json = json(message);
    // A multi-line object starts on its own line, so its braces align.
    return json.indexOf('\n') < 0 ? json : "\n" + json;
  }

  private static String json(Object value) {
    try {
      return JSON.writeValueAsString(value);
    } catch (JacksonException e) {
      // Logging must not fail a test because an object has no JSON form.
      return String.valueOf(value);
    }
  }

  static String prefix(LogOptions options, int worker) {
    var time = options.timestamps() ? LocalTime.now(ZoneOffset.UTC).format(TIME) : "";
    return options.workerId() ? time + "[W" + worker + "] " : time;
  }

  static String withoutColors(String text) {
    return ANSI_CODE.matcher(text).replaceAll("");
  }
}
