package chess;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;

/**
 * A class that can manage a chess game, making moves on a board
 * <p>
 * Note: You can add to this class, but you may not alter
 * signature of the existing methods.
 */
public class ChessGame {

    boolean isWhiteTurn;
    ChessBoard board;
    boolean gameOver;

    public ChessGame() {
        isWhiteTurn = true;
        board = new ChessBoard();
        board.resetBoard();
    }

    /**
     * @return Which team's turn it is
     */
    public TeamColor getTeamTurn() {
        if (isWhiteTurn) {
            return TeamColor.WHITE;
        }
        return TeamColor.BLACK;
    }

    /**
     * Sets which teams turn it is
     *
     * @param team the team whose turn it is
     */
    public void setTeamTurn(TeamColor team) {
        isWhiteTurn = (team == TeamColor.WHITE);
    }

    /**
     * Enum identifying the 2 possible teams in a chess game
     */
    public enum TeamColor {
        WHITE,
        BLACK
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public void setGameOver(boolean gameOver) {
        this.gameOver = gameOver;
    }

    public Collection<ChessMove> getTheoreticalMoves(ChessBoard board, TeamColor color) {
        Collection<ChessMove> output = new HashSet<ChessMove>();
        for (int i = 1; i < 9; i++) {
            for (int j = 1; j < 9; j++) {
                ChessPiece piece = board.getPiece(new ChessPosition(i,j));
                if (piece != null && piece.getTeamColor() == color) {
                    output.addAll(piece.pieceMoves(board, new ChessPosition(i,j)));
                }
            }
        }
        return output;
    }

    public Collection<ChessMove> filterSafeMoves(Collection<ChessMove> moves, TeamColor color) {
        Collection<ChessMove> safeMoves = new HashSet<ChessMove>();
        for (ChessMove move : moves) {
            //move is unsafe if making it results in check
            ChessBoard testBoard = new ChessBoard(board);
            testBoard.makeMove(move);
            if (!isBoardInCheck(testBoard, color)) {
                safeMoves.add(move);
            }
        }
        return safeMoves;
    }

    /**
     * Gets all valid moves for a piece at the given location
     *
     * @param startPosition the piece to get valid moves for
     * @return Set of valid moves for requested piece, or null if no piece at
     * startPosition
     */
    public Collection<ChessMove> validMoves(ChessPosition startPosition) {
        ChessPiece piece = board.getPiece(startPosition);
        if (piece == null) {
            return null;
        }
        Collection<ChessMove> potentialMoves = piece.pieceMoves(board, startPosition);
        return filterSafeMoves(potentialMoves, piece.getTeamColor());
    }

    public boolean isPieceTurn(ChessPiece piece) {
        if (isWhiteTurn) {
            return (piece.getTeamColor() == TeamColor.WHITE);
        }
        return  (piece.getTeamColor() == TeamColor.BLACK);
    }

    /**
     * Makes a move in the chess game
     *
     * @param move chess move to perform
     * @throws InvalidMoveException if move is invalid
     */
    public void makeMove(ChessMove move) throws InvalidMoveException {
        ChessPosition start = move.getStartPosition();
        ChessPiece piece = board.getPiece(start);
        if (piece != null && isPieceTurn(piece)) {
            Collection<ChessMove> validMoves = validMoves(start);
            if (validMoves.contains(move)) {
                board.makeMove(move);
                isWhiteTurn = !isWhiteTurn;
                return;
            }
        }
        throw new InvalidMoveException();
    }

    public boolean isPositionEnemyKing(ChessBoard board, ChessPosition position, TeamColor color) {
        ChessPiece piece = board.getPiece(position);
        if ((piece != null)
                && (piece.getPieceType() == ChessPiece.PieceType.KING)
                && (piece.getTeamColor() != color)) {
            return true;
        }
        return false;
    }

    public TeamColor getOppositeColor(TeamColor color) {
        if (color == TeamColor.WHITE) {
            return TeamColor.BLACK;
        }
        return TeamColor.WHITE;
    }

    public boolean isBoardInCheck(ChessBoard board, TeamColor color) {
        Collection<ChessMove> potentialMoves = getTheoreticalMoves(board, getOppositeColor(color));
        for (ChessMove chessMove : potentialMoves) {
            ChessPosition end = chessMove.getEndPosition();
            if (isPositionEnemyKing(board, end, getOppositeColor(color))) {
                return true;
            }
        };
        return false;
    }

    /**
     * Determines if the given team is in check
     *
     * @param teamColor which team to check for check
     * @return True if the specified team is in check
     */
    public boolean isInCheck(TeamColor teamColor) {
        return isBoardInCheck(this.board, teamColor);
    }

    /**
     * Determines if the given team is in checkmate
     *
     * @param teamColor which team to check for checkmate
     * @return True if the specified team is in checkmate
     */
    public boolean isInCheckmate(TeamColor teamColor) {
        Collection<ChessMove> moves = getTheoreticalMoves(board, teamColor);
        moves = filterSafeMoves(moves, teamColor);
        return (isInCheck(teamColor) && moves.isEmpty());
    }

    /**
     * Determines if the given team is in stalemate, which here is defined as having
     * no valid moves while not in check.
     *
     * @param teamColor which team to check for stalemate
     * @return True if the specified team is in stalemate, otherwise false
     */
    public boolean isInStalemate(TeamColor teamColor) {
        Collection<ChessMove> moves = getTheoreticalMoves(board, teamColor);
        moves = filterSafeMoves(moves, teamColor);
        return (!isInCheck(teamColor) && moves.isEmpty());
    }

    /**
     * Sets this game's chessboard to a given board
     *
     * @param board the new board to use
     */
    public void setBoard(ChessBoard board) {
        this.board = board;
    }

    /**
     * Gets the current chessboard
     *
     * @return the chessboard
     */
    public ChessBoard getBoard() {
        return board;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ChessGame chessGame = (ChessGame) o;
        return isWhiteTurn == chessGame.isWhiteTurn && Objects.equals(board, chessGame.board);
    }

    @Override
    public int hashCode() {
        return Objects.hash(isWhiteTurn, board);
    }
}
