package ma.ensa.stageensa.demo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("demo")
public class DemoConfig {

    @Bean
    @Primary
    public DemoClock demoClock() {
        return new DemoClock();
    }
}
