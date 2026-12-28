package io.github.muratkeremozcan.playwrightutils.schema;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import tools.jackson.core.JsonPointer;
import tools.jackson.databind.JsonNode;

/** Finds what a {@code $ref} of an OpenAPI document points to. It never leaves the document. */
final class OpenApiReferences {

  /** Stands for the document itself. A relative file name must never resolve to it by accident. */
  private static final URI DOCUMENT = URI.create("https://openapi.invalid/this/document/");

  private static final String ID = "$id";

  private final JsonNode document;
  private final boolean identifiersCount;
  private final Map<URI, JsonPointer> resources = new HashMap<>();
  private final Map<Anchor, JsonPointer> anchors = new HashMap<>();

  /**
   * Collects the names that references can use.
   *
   * @param identifiersCount whether {@code $id} and {@code $anchor} have a meaning, which OpenAPI
   *     3.1 introduced
   */
  OpenApiReferences(JsonNode document, boolean identifiersCount) {
    this.document = document;
    this.identifiersCount = identifiersCount;
    resources.put(DOCUMENT, JsonPointer.empty());
    if (identifiersCount) {
      index(document, JsonPointer.empty(), DOCUMENT, false);
    }
  }

  /** Returns the base that references have right outside the given place. */
  URI baseAround(JsonPointer place) {
    var base = DOCUMENT;
    var node = document;
    for (var rest = place; !rest.matches(); rest = rest.tail()) {
      base = baseInside(node, base);
      node =
          node.isArray()
              ? node.path(rest.getMatchingIndex())
              : node.path(rest.getMatchingProperty());
    }
    return base;
  }

  /** Returns the base that references have inside a schema, which its {@code $id} can change. */
  URI baseInside(JsonNode schema, URI around) {
    var id = schema.path(ID);
    if (!identifiersCount || !id.isString()) {
      return around;
    }
    try {
      return withoutFragment(around.resolve(id.asString()));
    } catch (IllegalArgumentException e) {
      // An $id that is no address starts no scope of its own.
      return around;
    }
  }

  /**
   * Returns the place that a reference names.
   *
   * @throws OpenApiGapException if the place is outside the document or does not exist
   */
  JsonPointer resolve(String reference, URI base) {
    var parts = reference.split("#", 2);
    var fragment = parts.length == 1 ? "" : decode(parts[1], reference);
    var resource = parts[0].isEmpty() ? base : target(parts[0], base, reference);
    var start = resources.get(resource);
    if (start == null) {
      throw unsupported(reference, null);
    }
    var place = start;
    if (fragment.startsWith("/")) {
      place = start.append(JsonPointer.compile(fragment));
    } else if (!fragment.isEmpty()) {
      place = anchors.get(new Anchor(resource, fragment));
    }
    if (place == null || document.at(place).isMissingNode()) {
      throw new OpenApiGapException("Unresolved $ref \"" + reference + "\"");
    }
    return place;
  }

  private void index(JsonNode node, JsonPointer place, URI around, boolean nameMap) {
    if (node.isArray()) {
      for (var position = 0; position < node.size(); position++) {
        index(node.get(position), place.appendIndex(position), around, false);
      }
      return;
    }
    var base = nameMap ? around : baseInside(node, around);
    if (!nameMap) {
      resources.putIfAbsent(base, place);
      if (node.path("$anchor").isString()) {
        anchors.putIfAbsent(new Anchor(base, node.path("$anchor").asString()), place);
      }
    }
    for (var property : node.properties()) {
      var name = property.getKey();
      if (nameMap || !SchemaKeywords.holdsData(name)) {
        index(
            property.getValue(),
            place.appendProperty(name),
            base,
            !nameMap && SchemaKeywords.holdsNamedSchemas(name));
      }
    }
  }

  private static URI target(String address, URI base, String reference) {
    try {
      return base.resolve(address);
    } catch (IllegalArgumentException e) {
      throw unsupported(reference, e);
    }
  }

  private static OpenApiGapException unsupported(String reference, Throwable cause) {
    return new OpenApiGapException(
        "Unsupported $ref \"" + reference + "\": it must stay inside the document", cause);
  }

  private static URI withoutFragment(URI address) {
    return URI.create(address.toString().split("#", 2)[0]);
  }

  private static String decode(String fragment, String reference) {
    try {
      // A plus sign means a space only in form data.
      return URLDecoder.decode(fragment.replace("+", "%2B"), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      throw new OpenApiGapException(
          "Invalid $ref \"" + reference + "\": malformed percent-encoding", e);
    }
  }

  private record Anchor(URI resource, String name) {}
}
