package com.bookhub.mcp.infrastructure;

import com.bookhub.mcp.application.BookHubException;
import com.bookhub.mcp.config.BookHubApiProperties;
import java.time.Duration;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Keeps the account signed in: one access token in memory, renewed before it expires. */
@Component
public class BookHubSession {

  private static final Duration RENEWAL_MARGIN = Duration.ofSeconds(30);

  private final RestClient bookHubRestClient;
  private final BookHubApiProperties properties;

  private String accessToken;
  private Instant renewAt = Instant.MIN;

  public BookHubSession(final RestClient bookHubRestClient, final BookHubApiProperties properties) {
    this.bookHubRestClient = bookHubRestClient;
    this.properties = properties;
  }

  public synchronized String accessToken() {
    if (accessToken == null || !Instant.now().isBefore(renewAt)) {
      signIn();
    }
    return accessToken;
  }

  /** Ignores a token that another call has already replaced. */
  public synchronized void invalidate(final String refusedToken) {
    if (refusedToken.equals(accessToken)) {
      accessToken = null;
    }
  }

  private void signIn() {
    final LoginResponse login = requestLogin();
    if (login == null || login.accessToken() == null) {
      throw new BookHubException("BookHub gave an unexpected answer when signing in.");
    }
    accessToken = login.accessToken();
    renewAt = Instant.now().plusSeconds(login.expiresIn()).minus(RENEWAL_MARGIN);
  }

  private LoginResponse requestLogin() {
    try {
      return bookHubRestClient
          .post()
          .uri("/api/v1/auth/login")
          .contentType(MediaType.APPLICATION_JSON)
          .body(new LoginRequest(properties.email(), properties.password()))
          .retrieve()
          .body(LoginResponse.class);
    } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.BadRequest refused) {
      throw new BookHubException(
          "BookHub rejected the configured account. The person who runs this server must check it.");
    }
  }

  /** Spring logs request and response bodies with toString when debug logging is on. */
  private record LoginRequest(String email, String password) {

    @Override
    public String toString() {
      return "LoginRequest[***]";
    }
  }

  private record LoginResponse(String accessToken, long expiresIn) {

    @Override
    public String toString() {
      return "LoginResponse[***]";
    }
  }
}
