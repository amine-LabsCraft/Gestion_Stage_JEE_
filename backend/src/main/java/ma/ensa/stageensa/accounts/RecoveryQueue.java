package ma.ensa.stageensa.accounts;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** La réponse HTTP ne dépend ni de la présence du compte ni du coût de génération du lien. */
@Component
public class RecoveryQueue {
    private static final Logger LOG = LoggerFactory.getLogger(RecoveryQueue.class);
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256), Thread.ofPlatform().name("recovery-", 1).factory());
    private final PasswordService passwords;

    public RecoveryQueue(PasswordService passwords) {
        this.passwords = passwords;
        workers.prestartAllCoreThreads();
    }

    public void submit(String email) {
        try {
            workers.execute(() -> {
                try {
                    passwords.forgot(email);
                } catch (RuntimeException ex) {
                    LOG.error("Traitement de récupération impossible ({})", ex.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException ex) {
            LOG.warn("File de récupération saturée.");
        }
    }

    @PreDestroy
    void stop() {
        workers.shutdown();
    }
}
