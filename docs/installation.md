# Installation

Requires **JDK 21**. The library covers API tests only and needs no browser binary.

## Gradle (Groovy DSL)

```groovy
repositories {
  mavenCentral()
}

dependencies {
  testImplementation 'io.github.muratkeremozcan:playwright-utils:0.1.0'
  testImplementation 'org.junit.jupiter:junit-jupiter:6.1.3'
  testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}

tasks.named('test') {
  useJUnitPlatform()
  // API tests need no browser binary.
  environment 'PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD', '1'
}
```

## Gradle (Kotlin DSL)

```kotlin
repositories {
  mavenCentral()
}

dependencies {
  testImplementation("io.github.muratkeremozcan:playwright-utils:0.1.0")
  testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
  useJUnitPlatform()
  environment("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")
}
```

## Maven

```xml
<dependency>
  <groupId>io.github.muratkeremozcan</groupId>
  <artifactId>playwright-utils</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

## GitHub Packages

Artifacts are also published to GitHub Packages:

```groovy
repositories {
  maven {
    url = uri('https://maven.pkg.github.com/muratkeremozcan/playwright-utils-java')
    credentials {
      username = System.getenv('GITHUB_ACTOR')
      password = System.getenv('GITHUB_TOKEN')
    }
  }
  mavenCentral()
}
```

## Optional dependencies

Playwright Java and Jackson Databind come transitively. Schema validation and file readers use optional dependencies so projects that do not call them stay lean. Add only what you use:

| Feature | Maven coordinate |
| --- | --- |
| JSON Schema and OpenAPI validation | `com.networknt:json-schema-validator:3.0.9` |
| YAML schema and OpenAPI files | `tools.jackson.dataformat:jackson-dataformat-yaml:3.3.1` |
| CSV files | `org.apache.commons:commons-csv:1.14.1` |
| Excel (`.xlsx`) files | `org.apache.poi:poi-ooxml:6.0.1` |
| PDF files | `org.apache.pdfbox:pdfbox:3.0.8` |

ZIP archives need no extra library. Calling a feature whose optional library is absent throws an unchecked exception naming the coordinate to add.

## Composing JUnit extensions

Each utility ships its own JUnit 6 extension. Compose the ones your suite needs into a single meta-annotation (the Java counterpart of `mergeTests` in TypeScript):

```java
import io.github.muratkeremozcan.playwrightutils.api.ApiRequestExtension;
import io.github.muratkeremozcan.playwrightutils.auth.AuthSessionExtension;
import io.github.muratkeremozcan.playwrightutils.log.LogExtension;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith({LogExtension.class, ApiRequestExtension.class, AuthSessionExtension.class})
@interface SuiteApiTest {}
```

Put `LogExtension` first so log entries from the other utilities land in the test's own log file.

## Base URL configuration

`ApiRequestExtension` and `AuthSessionExtension` read the base URL in order:

1. JUnit configuration parameter `playwright-utils.base-url`
2. Environment variable `BASE_URL`

## Testing a local checkout

From a clone of this repository:

```bash
make publish-local
```

Then add `mavenLocal()` to your project and depend on `io.github.muratkeremozcan:playwright-utils:0.1.0-SNAPSHOT`.
