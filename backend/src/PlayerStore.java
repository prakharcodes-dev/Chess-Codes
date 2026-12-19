import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class PlayerStore {
    record Player(String id, String username, String avatar, String accent) {}
    record History(String id, String opponent, String mode, String completedAt, String result, String reason) {}
    private final String url;
    private final Properties properties = new Properties();
    private final SecureRandom random = new SecureRandom();
    private final Path migrations;
    private static final Set<String> AVATARS = Set.of("knight", "queen", "rook", "bishop", "king", "fox", "owl", "wolf", "lion", "panda");
    private static final Set<String> ACCENTS = Set.of("violet", "blue", "teal", "amber", "rose", "slate");

    PlayerStore(String connection, Path migrations) throws Exception {
        this.migrations = migrations;
        if (connection.startsWith("postgres://") || connection.startsWith("postgresql://")) {
            URI uri = URI.create(connection);
            String[] credentials = uri.getRawUserInfo() == null ? new String[0] : uri.getRawUserInfo().split(":", 2);
            if (credentials.length > 0) properties.setProperty("user", java.net.URLDecoder.decode(credentials[0], StandardCharsets.UTF_8));
            if (credentials.length > 1) properties.setProperty("password", java.net.URLDecoder.decode(credentials[1], StandardCharsets.UTF_8));
            url = "jdbc:postgresql://" + uri.getRawAuthority().substring(uri.getRawAuthority().lastIndexOf('@') + 1)
                + uri.getRawPath() + (uri.getRawQuery() == null ? "?sslmode=require" : "?" + uri.getRawQuery());
        } else {
            url = connection;
            if (System.getenv("DB_USER") != null) properties.setProperty("user", System.getenv("DB_USER"));
            if (System.getenv("DB_PASSWORD") != null) properties.setProperty("password", System.getenv("DB_PASSWORD"));
        }
        migrate();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, properties);
    }

    private void migrate() throws Exception {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS schema_versions (version INTEGER PRIMARY KEY)");
            List<Path> files;
            try (var paths = Files.list(migrations)) {
                files = paths.filter(p -> p.getFileName().toString().startsWith("V") && p.getFileName().toString().endsWith(".sql"))
                    .sorted().toList();
            }
            if (files.isEmpty()) throw new IOException("No database migrations found");
            for (Path file : files) {
                int version = Integer.parseInt(file.getFileName().toString().substring(1, file.getFileName().toString().indexOf("__")));
                try (PreparedStatement query = c.prepareStatement("SELECT version FROM schema_versions WHERE version = ?")) {
                    query.setInt(1, version);
                    try (ResultSet rs = query.executeQuery()) { if (rs.next()) continue; }
                }
                c.setAutoCommit(false);
                try {
                    for (String sql : Files.readString(file).split(";")) if (!sql.isBlank()) st.execute(sql);
                    try (PreparedStatement insert = c.prepareStatement("INSERT INTO schema_versions (version) VALUES (?)")) {
                        insert.setInt(1, version);
                        insert.executeUpdate();
                    }
                    c.commit();
                } catch (SQLException e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            }
        }
    }

    private String token() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static void validate(String username, String avatar, String accent) {
        if (username == null || !username.matches("[A-Za-z0-9_ -]{3,24}") || !username.equals(username.trim())
            || !AVATARS.contains(avatar == null ? "" : avatar) || !ACCENTS.contains(accent == null ? "" : accent))
            throw new IllegalArgumentException("Use 3–24 letters, digits, spaces, hyphens or underscores and select a valid avatar and color.");
    }

    String[] create(String username, String avatar, String accent) throws SQLException {
        validate(username, avatar, accent);
        String id = UUID.randomUUID().toString(), secret = token(), now = Instant.now().toString();
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO players (id, username, username_key, avatar, accent, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, id); ps.setString(2, username); ps.setString(3, username.toLowerCase(Locale.ROOT));
                    ps.setString(4, avatar); ps.setString(5, accent); ps.setString(6, now); ps.setString(7, now); ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO guest_sessions (token_hash, player_id, expires_at) VALUES (?, ?, ?)")) {
                    ps.setString(1, hash(secret)); ps.setString(2, id);
                    ps.setString(3, Instant.now().plus(30, ChronoUnit.DAYS).toString()); ps.executeUpdate();
                }
                c.commit();
                return new String[]{id, secret};
            } catch (SQLException e) { c.rollback(); throw e; }
        }
    }

    Player authenticate(String secret) throws SQLException {
        if (secret == null || !secret.matches("[A-Za-z0-9_-]{43}")) return null;
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
            "SELECT p.id, p.username, p.avatar, p.accent, s.expires_at FROM players p JOIN guest_sessions s ON p.id = s.player_id WHERE s.token_hash = ?")) {
            ps.setString(1, hash(secret));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !Instant.parse(rs.getString(5)).isAfter(Instant.now())) return null;
                return new Player(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));
            }
        }
    }

    void update(String id, String username, String avatar, String accent) throws SQLException {
        validate(username, avatar, accent);
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
            "UPDATE players SET username = ?, username_key = ?, avatar = ?, accent = ?, updated_at = ? WHERE id = ?")) {
            ps.setString(1, username); ps.setString(2, username.toLowerCase(Locale.ROOT)); ps.setString(3, avatar);
            ps.setString(4, accent); ps.setString(5, Instant.now().toString()); ps.setString(6, id);
            if (ps.executeUpdate() != 1) throw new SQLException("Player not found");
        }
    }

    void complete(String id, String whiteId, String blackId, String whiteName, String blackName,
                  String started, String result, String reason, List<String> moves) throws SQLException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO games (id, white_player_id, black_player_id, white_name, black_name, mode, started_at, completed_at, status, result, result_reason, competitive) VALUES (?, ?, ?, ?, ?, 'online', ?, ?, 'completed', ?, ?, 0)")) {
                    ps.setString(1, id); ps.setString(2, whiteId); ps.setString(3, blackId);
                    ps.setString(4, whiteName); ps.setString(5, blackName); ps.setString(6, started);
                    ps.setString(7, Instant.now().toString()); ps.setString(8, result); ps.setString(9, reason); ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO game_moves (game_id, ply, move) VALUES (?, ?, ?)")) {
                    for (int i = 0; i < moves.size(); i++) {
                        ps.setString(1, id); ps.setInt(2, i + 1); ps.setString(3, moves.get(i)); ps.addBatch();
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException e) { c.rollback(); throw e; }
        }
    }

    List<History> history(String id) throws SQLException {
        List<History> games = new ArrayList<>();
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
            "SELECT id, white_player_id, white_name, black_name, mode, completed_at, result, result_reason FROM games WHERE status = 'completed' AND (white_player_id = ? OR black_player_id = ?) ORDER BY completed_at DESC LIMIT 100")) {
            ps.setString(1, id); ps.setString(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    boolean white = id.equals(rs.getString(2));
                    String result = rs.getString(7);
                    games.add(new History(rs.getString(1), rs.getString(white ? 4 : 3), rs.getString(5),
                        rs.getString(6), result.equals("draw") ? "draw" : result.equals(white ? "white_win" : "black_win") ? "win" : "loss", rs.getString(8)));
                }
            }
        }
        return games;
    }

    int[] statistics(String id) throws SQLException {
        int[] counts = new int[3];
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(
            "SELECT white_player_id, result FROM games WHERE status = 'completed' AND (white_player_id = ? OR black_player_id = ?)")) {
            ps.setString(1, id); ps.setString(2, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String result = rs.getString(2);
                    if ("draw".equals(result)) counts[2]++;
                    else if ((id.equals(rs.getString(1)) ? "white_win" : "black_win").equals(result)) counts[0]++;
                    else counts[1]++;
                }
            }
        }
        return counts;
    }
}
