package ma.ensa.stageensa;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class StageEnsaApplication {

    public static void main(String[] args) {
        SpringApplication.run(StageEnsaApplication.class, args);
    }
}
