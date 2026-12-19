package ma.ensa.stageensa.shared.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "stageensa")
public record AppProperties(String zoneId, Mail mail, Jobs jobs, Bootstrap bootstrap, Demo demo) {

    public record Mail(String from, String appUrl, int maxAttempts, int batchSize, String key) {
        @Override
        public String toString() {
            return "Mail[configuration privée]";
        }
    }

    public record Jobs(boolean enabled, long mailDelayMs, String businessCron) {
    }

    public record Bootstrap(String coordinatorEmail, String coordinatorPassword, String coordinatorName) {
    }

    public record Demo(String password, boolean seed) {
    }
}
