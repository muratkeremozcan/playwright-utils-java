package io.github.muratkeremozcan.playwrightutils.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class StorageStateTest {

  private static final String STATE =
      """
      {
        "cookies": [
          {"name": "theme", "value": "dark"},
          {"name": "app-jwt", "value": "from-cookie", "domain": "localhost"}
        ],
        "origins": [
          {"origin": "http://a", "localStorage": []},
          {"origin": "http://b", "localStorage": [{"name": "app-jwt", "value": "from-storage"}]}
        ],
        "_authConfig": {"debug": true}
      }
      """;

  @Test
  void findsValuesByName() {
    var state = StorageState.parse(STATE);

    assertThat(state.cookie("app-jwt")).contains("from-cookie");
    assertThat(state.localStorage("app-jwt")).contains("from-storage");
    assertThat(state.cookie("other")).isEmpty();
    assertThat(state.localStorage("other")).isEmpty();
  }

  @Test
  void keepsFieldsItDoesNotKnow() {
    var mapper = JsonMapper.shared();

    assertThat(mapper.readTree(StorageState.parse(STATE).json())).isEqualTo(mapper.readTree(STATE));
  }

  @Test
  void isEmptyWhenTheStateHasAnotherShape() {
    var state = StorageState.parse("{\"cookies\": \"none\", \"origins\": [1, {}]}");

    assertThat(state.cookie("app-jwt")).isEmpty();
    assertThat(state.localStorage("app-jwt")).isEmpty();
  }

  @Test
  void wrapsTokenInCookie() {
    var expected =
        """
        {"cookies": [{"name": "auth-token", "value": "abc", "domain": "localhost", "path": "/",
          "expires": -1, "httpOnly": true, "secure": true, "sameSite": "Lax"}], "origins": []}
        """;
    var mapper = JsonMapper.shared();

    var state = StorageState.ofCookie("auth-token", "abc", "localhost");

    assertThat(mapper.readTree(state.json())).isEqualTo(mapper.readTree(expected));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "secret-token", "{\"cookies\": secret-token", "[]", "\"secret\""})
  void rejectsWhatIsNoJsonObjectWithoutQuotingIt(String json) {
    assertThatThrownBy(() -> StorageState.parse(json))
        .isInstanceOf(AuthSessionException.class)
        .hasMessageNotContaining("secret")
        .hasNoCause();
  }

  @Test
  void hidesItsContentWhenPrinted() {
    assertThat(StorageState.parse(STATE).toString()).doesNotContain("from-cookie", "from-storage");
  }
}
