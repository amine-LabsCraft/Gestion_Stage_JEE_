package ma.ensa.stageensa.shared.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Horloge injectée (instants UTC) et fuseau civil de l'école. */
@Configuration
public class TimeConfig {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public ZoneId schoolZone(AppProperties properties) {
        return ZoneId.of(properties.zoneId() == null ? "Africa/Casablanca" : properties.zoneId());
    }
}
