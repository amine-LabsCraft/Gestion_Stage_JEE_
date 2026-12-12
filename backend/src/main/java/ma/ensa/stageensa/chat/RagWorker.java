package ma.ensa.stageensa.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import ma.ensa.stageensa.shared.error.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Canal privé vers Chroma. Une seule conversation à la fois sur ce canal, sans port réseau. */
@Component
public class RagWorker {
    private final ObjectMapper mapper;
    private final Path script;
    private final String python;
    private final ReentrantLock lock = new ReentrantLock(true);
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private volatile Process process;
    private BufferedWriter input;
    private BufferedReader output;

    public RagWorker(ObjectMapper mapper, @Value("${STAGEENSA_RAG_PYTHON:python}") String python,
                     @Value("${STAGEENSA_RAG_DIR:}") String directory) {
        this.mapper = mapper;
        this.python = python;
        Path base = directory.isBlank() ? Path.of(Files.isDirectory(Path.of("backend/rag")) ? "backend/rag" : "rag")
                : Path.of(directory);
        this.script = base.resolve("assistant.py").toAbsolutePath();
    }

    private void start() throws IOException {
        ProcessBuilder builder = new ProcessBuilder(python, "-X", "utf8", "-u", script.toString());
        builder.directory(script.getParent().toFile());
        builder.environment().keySet().removeIf(k -> k.startsWith("STAGEENSA_") || k.startsWith("SPRING_")
                || k.startsWith("MYSQL_"));
        builder.redirectError(ProcessBuilder.Redirect.INHERIT);
        process = builder.start();
        input = process.outputWriter(StandardCharsets.UTF_8);
        output = process.inputReader(StandardCharsets.UTF_8);
    }

    interface Passage {
        void send(JsonNode data) throws IOException;
    }

    JsonNode execute(Map<String, ?> request, Passage passage) {
        try {
            if (!lock.tryLock(3, TimeUnit.SECONDS)) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_BUSY",
                        "L’assistant traite une autre demande. Réessayez dans un instant.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
        try {
            if (process == null || !process.isAlive()) {
                start();
            }
            Process current = process;
            int timeout = "ingest".equals(request.get("action")) ? 240 : 75;
            var deadline = timer.schedule(() -> { current.destroyForcibly(); }, timeout, TimeUnit.SECONDS);
            try {
                input.write(mapper.writeValueAsString(request));
                input.newLine();
                input.flush();
                String line;
                while ((line = output.readLine()) != null) {
                    JsonNode data = mapper.readTree(line);
                    switch (data.path("event").asText()) {
                        case "passage" -> passage.send(data);
                        case "done" -> { return data; }
                        default -> throw unavailable();
                    }
                }
                throw unavailable();
            } finally {
                deadline.cancel(false);
            }
        } catch (IOException ex) {
            // Une rupture SSE peut laisser des passages non lus. Ne jamais les réutiliser.
            if (process != null) process.destroyForcibly();
            throw unavailable();
        } finally {
            lock.unlock();
        }
    }

    private BusinessException unavailable() {
        return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "RAG_UNAVAILABLE",
                "L’assistant est momentanément indisponible. Réessayez plus tard.");
    }

    @PreDestroy
    public void shutdown() {
        timer.shutdownNow();
        if (process != null) process.destroy();
    }
}
