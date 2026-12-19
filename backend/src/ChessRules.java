import java.util.ArrayList;
import java.util.List;

final class ChessRules {
    private final boolean[][] castle = {{true, true}, {true, true}};
    private int epRow = -1;
    private int epCol = -1;

    void reset() {
        for (boolean[] sides : castle) {
            sides[0] = true;
            sides[1] = true;
        }
        epRow = -1;
        epCol = -1;
    }

    private static boolean inside(int r, int c) {
        return r >= 0 && r < 8 && c >= 0 && c < 8;
    }

    private static boolean empty(String p) {
        return p == null || p.isEmpty();
    }

    private static int color(String p) {
        return p.charAt(0) == 'w' ? 0 : 1;
    }

    private static String[][] copy(String[][] board) {
        String[][] result = new String[8][];
        for (int r = 0; r < 8; r++) result[r] = board[r].clone();
        return result;
    }

    private static boolean clearPath(String[][] board, int r, int c, int tr, int tc) {
        int dr = Integer.signum(tr - r), dc = Integer.signum(tc - c);
        for (int i = r + dr, j = c + dc; i != tr || j != tc; i += dr, j += dc) {
            if (!empty(board[i][j])) return false;
        }
        return true;
    }

    private static boolean attacks(String[][] board, int r, int c, int tr, int tc) {
        String p = board[r][c];
        int dr = tr - r, dc = tc - c;
        int ar = Math.abs(dr), ac = Math.abs(dc);
        if (ar == 0 && ac == 0) return false;
        switch (p.substring(1)) {
            case "pawn": return dr == (color(p) == 0 ? -1 : 1) && ac == 1;
            case "knight": return ar * ac == 2;
            case "king": return ar <= 1 && ac <= 1;
            case "rook": return (dr == 0 || dc == 0) && clearPath(board, r, c, tr, tc);
            case "bishop": return ar == ac && clearPath(board, r, c, tr, tc);
            case "queen": return (dr == 0 || dc == 0 || ar == ac) && clearPath(board, r, c, tr, tc);
            default: return false;
        }
    }

    private static boolean attacked(String[][] board, int r, int c, int by) {
        for (int i = 0; i < 8; i++) for (int j = 0; j < 8; j++) {
            String p = board[i][j];
            if (!empty(p) && color(p) == by && attacks(board, i, j, r, c)) return true;
        }
        return false;
    }

    private static boolean inCheck(String[][] board, int side) {
        String king = side == 0 ? "wking" : "bking";
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            if (king.equals(board[r][c])) return attacked(board, r, c, 1 - side);
        }
        return true;
    }

    private static void moveBoard(String[][] board, int r, int c, int tr, int tc, String promotion) {
        String p = board[r][c];
        if (p.endsWith("pawn") && c != tc && empty(board[tr][tc])) board[r][tc] = "";
        if (p.endsWith("king") && Math.abs(tc - c) == 2) {
            int rook = tc > c ? 7 : 0;
            board[r][tc > c ? tc - 1 : tc + 1] = board[r][rook];
            board[r][rook] = "";
        }
        board[tr][tc] = p.endsWith("pawn") && (tr == 0 || tr == 7)
            ? p.substring(0, 1) + promotion : p;
        board[r][c] = "";
    }

    boolean legal(String[][] board, int r, int c, int tr, int tc) {
        if (!inside(r, c) || !inside(tr, tc) || r == tr && c == tc) return false;
        String p = board[r][c], target = board[tr][tc];
        if (empty(p)) return false;
        int side = color(p);
        if (!empty(target) && (color(target) == side || target.endsWith("king"))) return false;
        boolean possible;
        if (p.endsWith("pawn")) {
            int dir = side == 0 ? -1 : 1;
            possible = c == tc && empty(target) && (tr == r + dir ||
                tr == r + 2 * dir && r == (side == 0 ? 6 : 1) && empty(board[r + dir][c]));
            if (Math.abs(tc - c) == 1 && tr == r + dir) {
                possible = !empty(target) || tr == epRow && tc == epCol &&
                    (side == 0 ? "bpawn" : "wpawn").equals(board[r][tc]);
            }
        } else if (p.endsWith("king") && r == tr && Math.abs(tc - c) == 2) {
            int home = side == 0 ? 7 : 0, direction = tc > c ? 1 : -1;
            int rook = direction == 1 ? 7 : 0;
            possible = r == home && c == 4 && castle[side][direction == 1 ? 0 : 1] &&
                (side == 0 ? "wrook" : "brook").equals(board[r][rook]) && !inCheck(board, side);
            for (int i = c + direction; possible && i != rook; i += direction) {
                if (!empty(board[r][i])) possible = false;
            }
            if (possible) {
                String[][] transit = copy(board);
                moveBoard(transit, r, c, r, c + direction, "queen");
                possible = !inCheck(transit, side);
            }
        } else {
            possible = attacks(board, r, c, tr, tc);
        }
        if (!possible) return false;
        String[][] next = copy(board);
        moveBoard(next, r, c, tr, tc, "queen");
        return !inCheck(next, side);
    }

    private void revoke(String p, int r, int c) {
        if (empty(p)) return;
        int side = color(p), home = side == 0 ? 7 : 0;
        if (p.endsWith("king")) {
            castle[side][0] = false;
            castle[side][1] = false;
        } else if (p.endsWith("rook") && r == home) {
            if (c == 7) castle[side][0] = false;
            if (c == 0) castle[side][1] = false;
        }
    }

    void apply(String[][] board, int r, int c, int tr, int tc, String promotion) {
        if (!legal(board, r, c, tr, tc)) throw new IllegalArgumentException("Illegal chess move");
        if (!List.of("queen", "rook", "bishop", "knight").contains(promotion))
            throw new IllegalArgumentException("Invalid promotion");
        String p = board[r][c];
        revoke(p, r, c);
        revoke(board[tr][tc], tr, tc);
        epRow = p.endsWith("pawn") && Math.abs(tr - r) == 2 ? (r + tr) / 2 : -1;
        epCol = epRow >= 0 ? c : -1;
        moveBoard(board, r, c, tr, tc, promotion);
    }

    boolean hasMove(String[][] board, int side) {
        List<int[]> pieces = new ArrayList<>();
        for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            if (!empty(board[r][c]) && color(board[r][c]) == side) pieces.add(new int[]{r, c});
        }
        for (int[] p : pieces) for (int r = 0; r < 8; r++) for (int c = 0; c < 8; c++) {
            if (legal(board, p[0], p[1], r, c)) return true;
        }
        return false;
    }

    boolean check(String[][] board, int side) {
        return inCheck(board, side);
    }
}
