CREATE TABLE players (
    id TEXT PRIMARY KEY,
    username TEXT NOT NULL,
    avatar TEXT NOT NULL,
    accent TEXT NOT NULL,
    created_at TEXT NOT NULL,
    updated_at TEXT NOT NULL
);

CREATE TABLE games (
    id TEXT PRIMARY KEY,
    white_player_id TEXT REFERENCES players(id),
    black_player_id TEXT REFERENCES players(id),
    white_name TEXT NOT NULL,
    black_name TEXT NOT NULL,
    mode TEXT NOT NULL CHECK (mode IN ('online', 'local', 'computer')),
    started_at TEXT NOT NULL,
    completed_at TEXT,
    status TEXT NOT NULL CHECK (status IN ('active', 'completed', 'abandoned')),
    result TEXT CHECK (result IN ('white_win', 'black_win', 'draw')),
    result_reason TEXT,
    competitive INTEGER NOT NULL DEFAULT 0 CHECK (competitive IN (0, 1)),
    CHECK ((status = 'completed' AND result IS NOT NULL AND completed_at IS NOT NULL)
        OR (status <> 'completed' AND result IS NULL AND completed_at IS NULL)),
    CHECK (competitive = 0 OR (mode = 'online' AND status = 'completed'))
);

CREATE TABLE game_moves (
    game_id TEXT NOT NULL REFERENCES games(id),
    ply INTEGER NOT NULL CHECK (ply > 0),
    move TEXT NOT NULL,
    PRIMARY KEY (game_id, ply)
);

CREATE INDEX games_white_player ON games (white_player_id, completed_at);
CREATE INDEX games_black_player ON games (black_player_id, completed_at);
