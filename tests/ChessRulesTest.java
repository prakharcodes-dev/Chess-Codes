import java.util.Arrays;
import java.util.Map;

public class ChessRulesTest {
    static String[][] board(String fen) {
        String[][] board = new String[8][8];
        Map<Character, String> names = Map.of('p', "pawn", 'n', "knight", 'b', "bishop",
            'r', "rook", 'q', "queen", 'k', "king");
        String[] ranks = fen.split(" ")[0].split("/");
        for (int r = 0; r < 8; r++) {
            Arrays.fill(board[r], "");
            int col = 0;
            for (char ch : ranks[r].toCharArray()) {
                if (Character.isDigit(ch)) col += ch - '0';
                else board[r][col++] = (Character.isUpperCase(ch) ? "w" : "b") + names.get(Character.toLowerCase(ch));
            }
        }
        return board;
    }

    static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    static void move(ChessRules rules, String[][] board, int r, int c, int tr, int tc) {
        check(rules.legal(board, r, c, tr, tc));
        rules.apply(board, r, c, tr, tc, "queen");
    }

    public static void main(String[] args) {
        ChessRules rules = new ChessRules();
        String[][] kingSide = board("4k3/8/8/8/8/8/8/R3K2R");
        move(rules, kingSide, 7, 4, 7, 6);
        check("wrook".equals(kingSide[7][5]));
        rules.reset();
        String[][] queenSide = board("4k3/8/8/8/8/8/8/R3K2R");
        move(rules, queenSide, 7, 4, 7, 2);
        check("wrook".equals(queenSide[7][3]));
        rules.reset();
        check(!rules.legal(board("k3r3/8/8/8/8/8/8/4K2R"), 7, 4, 7, 6));
        check(!rules.legal(board("k4r2/8/8/8/8/8/8/4K2R"), 7, 4, 7, 6));
        String[][] rook = board("4k3/8/8/8/8/8/8/R3K2R");
        move(rules, rook, 7, 7, 6, 7);
        move(rules, rook, 6, 7, 7, 7);
        check(!rules.legal(rook, 7, 4, 7, 6));
        rules.reset();
        String[][] king = board("4k3/8/8/8/8/8/8/R3K2R");
        move(rules, king, 7, 4, 6, 4);
        move(rules, king, 6, 4, 7, 4);
        check(!rules.legal(king, 7, 4, 7, 2));
        rules.reset();
        String[][] ep = board("4k3/3p4/8/4P3/8/8/8/4K3");
        move(rules, ep, 1, 3, 3, 3);
        check(rules.legal(ep, 3, 4, 2, 3));
        move(rules, ep, 3, 4, 2, 3);
        check(ep[3][3].isEmpty());
        rules.reset();
        ep = board("4k3/3p4/8/4P3/8/8/8/4K3");
        move(rules, ep, 1, 3, 3, 3);
        move(rules, ep, 7, 4, 6, 4);
        check(!rules.legal(ep, 3, 4, 2, 3));
        rules.reset();
        String[][] pinned = board("4k3/5p2/8/r5PK/8/8/8/8");
        move(rules, pinned, 1, 5, 3, 5);
        check(!rules.legal(pinned, 3, 6, 2, 5));
        rules.reset();
        String[][] promotion = board("4k3/P7/8/8/8/8/8/4K3");
        rules.apply(promotion, 1, 0, 0, 0, "knight");
        check("wknight".equals(promotion[0][0]));
        String[][] mate = board("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR");
        check(rules.check(mate, 0) && !rules.hasMove(mate, 0));
        String[][] stale = board("7k/5Q2/6K1/8/8/8/8/8");
        check(!rules.check(stale, 1) && !rules.hasMove(stale, 1));
        System.out.println("Java chess rules tests passed");
    }
}
