import sqlite3
import unittest
from pathlib import Path


class GameSchemaTest(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys = ON")
        migration = Path("backend/migrations/V001__players_and_games.sql").read_text(encoding="utf-8")
        self.db.executescript(migration)

    def tearDown(self):
        self.db.close()

    def test_completed_game_and_moves(self):
        with self.db:
            self.db.execute("INSERT INTO players VALUES (?, ?, ?, ?, ?, ?)",
                            ("p1", "Player", "knight", "violet", "2026-01-01", "2026-01-01"))
            self.db.execute("INSERT INTO games VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            ("g1", "p1", None, "Player", "Computer", "computer",
                             "2026-01-01", "2026-01-02", "completed", "white_win", "checkmate", 0))
            self.db.execute("INSERT INTO game_moves VALUES (?, ?, ?)", ("g1", 1, "6,4,4,4"))
        self.assertEqual(self.db.execute("SELECT move FROM game_moves").fetchone()[0], "6,4,4,4")

    def test_abandoned_game_cannot_have_result(self):
        with self.assertRaises(sqlite3.IntegrityError), self.db:
            self.db.execute("INSERT INTO games VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            ("g1", None, None, "White", "Black", "local",
                             "2026-01-01", None, "abandoned", "white_win", None, 0))

    def test_duplicate_ply_rolls_back(self):
        with self.assertRaises(sqlite3.IntegrityError), self.db:
            self.db.execute("INSERT INTO games VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            ("g1", None, None, "White", "Black", "local",
                             "2026-01-01", "2026-01-02", "completed", "draw", "stalemate", 0))
            self.db.execute("INSERT INTO game_moves VALUES (?, ?, ?)", ("g1", 1, "6,4,4,4"))
            self.db.execute("INSERT INTO game_moves VALUES (?, ?, ?)", ("g1", 1, "6,3,4,3"))
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM games").fetchone()[0], 0)

    def test_local_game_cannot_be_competitive(self):
        with self.assertRaises(sqlite3.IntegrityError), self.db:
            self.db.execute("INSERT INTO games VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            ("g1", None, None, "White", "Black", "local",
                             "2026-01-01", "2026-01-02", "completed", "draw", None, 1))


if __name__ == "__main__":
    unittest.main()
