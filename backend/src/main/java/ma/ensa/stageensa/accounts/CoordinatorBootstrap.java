package ma.ensa.stageensa.accounts;

import ma.ensa.stageensa.shared.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Crée le premier coordinateur à partir de variables d'environnement (aucun secret dans le code). */
@Component
@Order(1)
public class CoordinatorBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CoordinatorBootstrap.class);

    private final AccountService accounts;
    private final AppProperties properties;

    public CoordinatorBootstrap(AccountService accounts, AppProperties properties) {
        this.accounts = accounts;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        AppProperties.Bootstrap b = properties.bootstrap();
        if (b == null || b.coordinatorEmail() == null || b.coordinatorEmail().isBlank()
                || b.coordinatorPassword() == null || b.coordinatorPassword().isBlank()) {
            return;
        }
        if (accounts.bootstrapCoordinator(b.coordinatorEmail(), b.coordinatorPassword(), b.coordinatorName())) {
            log.info("Compte coordinateur initial créé pour toutes les filières.");
        }
    }
}
