import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.*;

final class PlayerApi {
    private final PlayerStore store;
    private final boolean secure;

    PlayerApi(PlayerStore store, boolean secure) {
        this.store = store;
        this.secure = secure;
    }

    static String quote(String value) {
        if (value == null) return "null";
        StringBuilder out = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 32) out.append(String.format("\\u%04x", (int)c));
            else out.append(c);
        }
        return out.append('"').toString();
    }

    static void respond(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(status, bytes.length);
        try (var stream = ex.getResponseBody()) { stream.write(bytes); }
    }

    private void cookie(HttpExchange ex, String token) {
        ex.getResponseHeaders().add("Set-Cookie", "chess_guest=" + token
            + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=2592000" + (secure ? "; Secure" : ""));
    }

    PlayerStore.Player current(HttpExchange ex) throws SQLException {
        String cookies = ex.getRequestHeaders().getFirst("Cookie");
        if (cookies == null) return null;
        for (String part : cookies.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2 && pair[0].equals("chess_guest")) return store.authenticate(pair[1]);
        }
        return null;
    }

    private Map<String, String> form(HttpExchange ex) throws IOException {
        byte[] body = ex.getRequestBody().readNBytes(4097);
        if (body.length > 4096) throw new IllegalArgumentException("Request too large");
        Map<String, String> fields = new HashMap<>();
        for (String part : new String(body, StandardCharsets.UTF_8).split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) fields.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        return fields;
    }

    private String playerJson(PlayerStore.Player p) {
        return "{\"id\":" + quote(p.id()) + ",\"username\":" + quote(p.username()) + ",\"avatar\":"
            + quote(p.avatar()) + ",\"accent\":" + quote(p.accent()) + "}";
    }

    void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath(), method = ex.getRequestMethod();
        try {
            boolean write = path.equals("/api/guest") && (method.equals("POST") || method.equals("PUT"));
            if (write && !"1".equals(ex.getRequestHeaders().getFirst("X-ChessCodes"))) {
                respond(ex, 403, "{\"error\":\"Request header required\"}"); return;
            }
            if (!write && !method.equals("GET")) {
                respond(ex, 405, "{\"error\":\"Method not allowed\"}"); return;
            }
            PlayerStore.Player player = current(ex);
            if (path.equals("/api/guest")) {
                if (method.equals("GET")) {
                    if (player == null) respond(ex, 200, "{\"player\":null}");
                    else respond(ex, 200, "{\"player\":" + playerJson(player) + "}");
                    return;
                }
                Map<String, String> fields = form(ex);
                String name = fields.get("username"), avatar = fields.get("avatar"), accent = fields.get("accent");
                if (method.equals("POST")) {
                    if (player != null && !"true".equals(fields.get("newProfile"))) {
                        respond(ex, 409, "{\"error\":\"A guest profile is already active\"}"); return;
                    }
                    String[] created = store.create(name, avatar, accent);
                    cookie(ex, created[1]);
                    player = store.authenticate(created[1]);
                } else {
                    if (player == null) { respond(ex, 401, "{\"error\":\"Sign in as a guest first\"}"); return; }
                    store.update(player.id(), name, avatar, accent);
                    player = new PlayerStore.Player(player.id(), name, avatar, accent);
                }
                respond(ex, 200, "{\"player\":" + playerJson(player) + "}");
            } else if (path.equals("/api/history") || path.equals("/api/stats")) {
                if (player == null) { respond(ex, 401, "{\"error\":\"Guest session required\"}"); return; }
                if (path.equals("/api/stats")) {
                    int[] counts = store.statistics(player.id());
                    respond(ex, 200, "{\"wins\":" + counts[0] + ",\"losses\":" + counts[1] + ",\"draws\":" + counts[2] + "}");
                } else {
                    List<String> entries = new ArrayList<>();
                    for (PlayerStore.History h : store.history(player.id())) entries.add("{\"id\":" + quote(h.id())
                        + ",\"opponent\":" + quote(h.opponent()) + ",\"mode\":" + quote(h.mode())
                        + ",\"completedAt\":" + quote(h.completedAt()) + ",\"result\":" + quote(h.result())
                        + ",\"reason\":" + quote(h.reason()) + "}");
                    respond(ex, 200, "{\"games\":[" + String.join(",", entries) + "]}");
                }
            } else respond(ex, 404, "{\"error\":\"Not found\"}");
        } catch (IllegalArgumentException e) {
            respond(ex, 400, "{\"error\":" + quote(e.getMessage()) + "}");
        } catch (SQLException e) {
            if ("23505".equals(e.getSQLState())) respond(ex, 409, "{\"error\":\"That username is already in use\"}");
            else respond(ex, 503, "{\"error\":\"Storage is temporarily unavailable\"}");
        }
    }
}
