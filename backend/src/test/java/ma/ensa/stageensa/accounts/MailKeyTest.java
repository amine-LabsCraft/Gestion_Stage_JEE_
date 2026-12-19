package ma.ensa.stageensa.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.security.SecureRandom;
import java.util.Base64;
import ma.ensa.stageensa.shared.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MailKeyTest {
    @Test
    void demarrageRefuseSansCleOuAvecCleCourteSansImprimerSaValeur() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        String shortKey = Base64.getEncoder().encodeToString(bytes);
        for (String key : new String[]{"", shortKey}) {
            new ApplicationContextRunner().withBean(PasswordService.class, () -> new PasswordService(
                    mock(TokenService.class), mock(PasswordPolicy.class), null, null, null, null,
                    new AppProperties(null, new AppProperties.Mail(null, null, 0, 0, key), null, null, null), null))
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure()).hasRootCauseMessage(
                                "STAGEENSA_MAIL_KEY doit contenir 32 octets en Base64.");
                        assertThat(context.getStartupFailure().toString().contains(shortKey)).isFalse();
                    });
        }
    }
}
