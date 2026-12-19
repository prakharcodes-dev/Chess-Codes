ALTER TABLE players ADD COLUMN username_key TEXT;
CREATE UNIQUE INDEX players_username_key ON players (username_key);
CREATE TABLE guest_sessions (
    token_hash TEXT PRIMARY KEY,
    player_id TEXT NOT NULL REFERENCES players(id),
    expires_at TEXT NOT NULL
);
CREATE INDEX guest_sessions_player ON guest_sessions (player_id);
