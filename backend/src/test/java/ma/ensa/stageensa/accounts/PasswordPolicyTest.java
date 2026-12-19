package ma.ensa.stageensa.accounts;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.support.IntegrationTest;
import me.gosimple.nbvcxz.Nbvcxz;
import me.gosimple.nbvcxz.scoring.Result;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {
    @Test
    void appliqueLesBornesUnicodeEtLeScore() {
        var estimator = mock(Nbvcxz.class);
        var score = mock(Result.class);
        var policy = new PasswordPolicy(estimator);
        String value = IntegrationTest.fixtureSecret();
        String email = "compte@stageensa.example";
        String name = "Personne Fictive";
        when(estimator.estimate(value)).thenReturn(score);
        when(score.getBasicScore()).thenReturn(2, 3);
        for (String code : new String[]{"PASSWORD_TOO_SHORT", "PASSWORD_TOO_LONG", "PASSWORD_PERSONAL", "PASSWORD_TOO_WEAK"}) {
            String candidate = switch (code) {
                case "PASSWORD_TOO_SHORT" -> value.substring(0, 11);
                case "PASSWORD_TOO_LONG" -> "é".repeat(37);
                case "PASSWORD_PERSONAL" -> name;
                default -> value;
            };
            assertThatThrownBy(() -> policy.validate(candidate, email, name))
                    .isInstanceOfSatisfying(BusinessException.class, ex ->
                            org.assertj.core.api.Assertions.assertThat(ex.code()).isEqualTo(code));
        }
        assertThatThrownBy(() -> policy.validate(email, email, name)).isInstanceOf(BusinessException.class);
        assertThatCode(() -> policy.validate(value, email, name)).doesNotThrowAnyException();
        String limit = "é".repeat(36);
        when(estimator.estimate(limit)).thenReturn(score);
        assertThatCode(() -> policy.validate(limit, email, name)).doesNotThrowAnyException();
    }
}
