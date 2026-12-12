package ma.ensa.stageensa.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.Role;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ChatController {
    private final RagWorker rag;
    private final ChatContext context;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final Map<String, Integer> usage = new HashMap<>();
    private long minute;

    ChatController(RagWorker rag, ChatContext context, ObjectMapper mapper, Clock clock) {
        this.rag = rag;
        this.context = context;
        this.mapper = mapper;
        this.clock = clock;
    }

    public record Question(@NotBlank @Size(max = 500) String question, boolean reset) {}
    private record History(long owner, List<String> turns) {}

    private synchronized void limit(AccountPrincipal user, String action, int ceiling) {
        long now = clock.millis() / 60000;
        if (minute != now) {
            usage.clear();
            minute = now;
        }
        if (usage.merge(action + user.id(), 1, Integer::sum) > ceiling) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "CHAT_LIMIT",
                    "Trop de demandes. Réessayez dans une minute.");
        }
    }

    @GetMapping("/health")
    public Map<String, Object> health(@AuthenticationPrincipal AccountPrincipal user) {
        limit(user, "health", 20);
        var state = rag.execute(Map.of("action", "health"), ignored -> {});
        return Map.of("ready", state.path("ready").asBoolean(), "backup", state.path("backup").asBoolean());
    }

    @PostMapping("/ingest")
    public Map<String, Integer> ingest(@AuthenticationPrincipal AccountPrincipal user) {
        if (user.role() != Role.COORDINATEUR) {
            throw BusinessException.forbidden("Réindexation réservée à la coordination.");
        }
        limit(user, "ingest", 1);
        var state = rag.execute(Map.of("action", "ingest"), ignored -> {});
        return Map.of("count", state.path("count").asInt());
    }

    @PostMapping("/chat")
    public Map<String, Object> chat(@AuthenticationPrincipal AccountPrincipal user, HttpSession session,
                                    @RequestBody @Valid Question request) {
        List<JsonNode> passages = new ArrayList<>();
        var suggestions = ask(user, session, request, passages::add);
        List<String> sources = passages.stream().filter(p -> p.has("source"))
                .map(p -> p.get("source").asText()).distinct().toList();
        return Map.of("answer", String.join("\n\n", passages.stream().map(p -> p.get("text").asText()).toList()),
                "sources", sources, "suggestions", suggestions);
    }

    @PostMapping("/chat/stream")
    public void stream(@AuthenticationPrincipal AccountPrincipal user, HttpSession session,
                       @RequestBody @Valid Question request, HttpServletResponse response) throws IOException {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-store");
        try {
            var suggestions = ask(user, session, request, data -> event(response, "passage", data));
            event(response, "done", Map.of("suggestions", suggestions));
        } catch (BusinessException ex) {
            if (!response.isCommitted()) throw ex;
            event(response, "error", Map.of("detail", ex.getMessage()));
        }
    }

    private void event(HttpServletResponse response, String name, Object data) throws IOException {
        if (!response.isCommitted()) {
            response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
            response.setCharacterEncoding("UTF-8");
        }
        response.getWriter().write("event: " + name + "\ndata: " + mapper.writeValueAsString(data) + "\n\n");
        response.flushBuffer();
    }

    private JsonNode ask(AccountPrincipal user, HttpSession session, Question request, RagWorker.Passage passage) {
        limit(user, "chat", 12);
        String key = ChatController.class.getName();
        if (request.reset()) session.removeAttribute(key);
        List<String> turns = new ArrayList<>();
        if (session.getAttribute(key) instanceof History h && h.owner() == user.id()) {
            turns.addAll(h.turns());
        }
        var result = rag.execute(Map.of("action", "ask", "question", request.question().strip(),
                "facts", context.facts(user), "history", turns), passage);
        String topic = result.path("topic").asText();
        if (!topic.isBlank()) {
            turns.add(topic);
            if (turns.size() > 2) turns.removeFirst();
            session.setAttribute(key, new History(user.id(), List.copyOf(turns)));
        }
        return result.path("suggestions");
    }
}
