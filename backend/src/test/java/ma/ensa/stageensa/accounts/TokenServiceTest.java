package ma.ensa.stageensa.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.time.SchoolTime;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class TokenServiceTest {
    @Test
    void secretsIndependantsEtCondensatStable() {
        String first = TokenService.secret();
        assertThat(first.matches("[A-Za-z0-9_-]{43}")).isTrue();
        assertThat(TokenService.digest(first)).hasSize(64).isEqualTo(TokenService.digest(first))
                .isNotEqualTo(TokenService.digest(TokenService.secret()));
    }

    @Test
    void entreeMalformeeRefuseeAvantLeSql() {
        var jdbc = mock(JdbcTemplate.class);
        var time = mock(SchoolTime.class);
        org.mockito.Mockito.when(time.now()).thenReturn(java.time.Instant.EPOCH);
        var service = new TokenService(jdbc, time);
        assertThatThrownBy(() -> service.consume(null, TokenService.Purpose.RESET))
                .isInstanceOfSatisfying(BusinessException.class, ex -> assertThat(ex.code()).isEqualTo("TOKEN_INVALID"));
        verifyNoInteractions(jdbc);
    }
}
