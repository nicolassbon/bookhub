package com.bookhub.identity.infrastructure.mail;

import com.bookhub.identity.config.PasswordResetProperties;
import com.bookhub.identity.domain.auth.MailSenderPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Logs password reset links instead of mailing them. A reset link is a credential, so this adapter
 * must never be active outside the demo profile.
 */
@Slf4j
@Component
@Profile("demo")
@RequiredArgsConstructor
public class LoggingMailSenderAdapter implements MailSenderPort {

  private final PasswordResetProperties passwordResetProperties;

  @Override
  public void sendPasswordResetEmail(final String to, final String token) {
    log.info(
        "[DEMO] Password reset link for {}: {}{}",
        to,
        passwordResetProperties.resetUrlBase(),
        token);
  }
}
