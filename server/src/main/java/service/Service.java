package service;

import chess.ChessGame;
import chess.ChessMove;
import chess.InvalidMoveException;
import dataaccess.DataAccess;
import dataaccess.DataAccessException;
import model.AuthData;
import model.GameData;
import model.UserData;
import org.mindrot.jbcrypt.BCrypt;

import java.util.Collection;

public class Service {

    private final DataAccess dataAccess;

    public Service(DataAccess dataAccess) {
        this.dataAccess = dataAccess;
    }

    public void clear() throws DataAccessException {
        dataAccess.clearData();
    }

    public AuthData register(UserData inputData) throws DataAccessException {
        if (inputData.username() == null ||
                inputData.password() == null ||
                inputData.email() == null) {
            throw new DataAccessException("Error: bad request");
        }
        String hashedPassword = BCrypt.hashpw(inputData.password(), BCrypt.gensalt());
        UserData hashedData = new UserData(inputData.username(), hashedPassword, inputData.email());
        return dataAccess.addUserData(hashedData);
    }

    public AuthData login(String username, String password) throws DataAccessException {
        if (username == null || password == null) {
            throw new DataAccessException("Error: bad request");
        }
        UserData userData = dataAccess.getUserData(username);
        if (BCrypt.checkpw(password, userData.password())) {
            return dataAccess.createAuthData(username);
        } else {
            throw new DataAccessException("Error: unauthorized");
        }
    }

    public void logout(String authToken) throws DataAccessException {
        dataAccess.removeAuthData(authToken);
    }

    public int createGame(String authToken, String gameName) throws DataAccessException {
        if (!dataAccess.hasAuthToken(authToken)) {
            throw new DataAccessException("Error: unauthorized");
        }
        if (gameName == null) {
            throw new DataAccessException("Error: bad request");
        }
        return dataAccess.createGame(gameName);
    }

    public Collection<GameData> getListGames(String authToken) throws DataAccessException {
        if (!dataAccess.hasAuthToken(authToken)) {
            throw new DataAccessException("Error: unauthorized");
        }
        return dataAccess.getListGames();
    }

    public void joinGame(String authToken, String playerColor, int gameID) throws DataAccessException {
        if (!dataAccess.hasAuthToken(authToken)) {
            throw new DataAccessException("Error: unauthorized");
        }
        String username = dataAccess.getUsername(authToken);
        if (playerColor != null &&
                (playerColor.equals("WHITE") || playerColor.equals("BLACK")) &&
                (gameID > 0)) {
            GameData game = dataAccess.getGame(String.format("%04d",gameID));
            if ((playerColor.equals("WHITE") && game.whiteUsername() != null) ||
                    (playerColor.equals("BLACK") && game.blackUsername() != null)) {
                throw new DataAccessException("Error: already taken");
            }
            GameData updatedGame;
            if (playerColor.equals("WHITE")) {
                updatedGame = new GameData(gameID, username, game.blackUsername(), game.gameName(), game.game());
            } else {
                updatedGame = new GameData(gameID, game.whiteUsername(), username, game.gameName(), game.game());
            }
            dataAccess.updateGame(String.format("%04d",gameID), updatedGame);
        } else {
            throw new DataAccessException("Error: bad request");
        }
    }

    //Websocket functions that I guess these other things can use too if they wanted
    public String getUsername(String authToken) throws DataAccessException {
        if (!dataAccess.hasAuthToken(authToken)) {
            throw new DataAccessException("Error: unauthorized");
        }
        return dataAccess.getUsername(authToken);
    }

    public GameData getGame(String authToken, int gameID) throws DataAccessException {
        if (!dataAccess.hasAuthToken(authToken)) {
            throw new DataAccessException("Error: unauthorized");
        }
        GameData game = dataAccess.getGame(String.format("%04d", gameID));
        if (game == null) {
            throw new DataAccessException("Error: bad request");
        }
        return game;
    }

    public GameData makeMove(String authToken, int gameID, ChessMove move) throws DataAccessException {
        String username = getUsername(authToken);
        GameData gameData = getGame(authToken, gameID);
        ChessGame game = gameData.game();
        ChessGame.TeamColor playerColor;
        if (game.isGameOver()) {
            throw new DataAccessException("Error: the game is over");
        }
        if (username.equals(gameData.whiteUsername())) {
            playerColor = ChessGame.TeamColor.WHITE;
        } else if (username.equals(gameData.blackUsername())) {
            playerColor = ChessGame.TeamColor.BLACK;
        } else {
            throw new DataAccessException("Error: observers can't make moves");
        }
        if (game.getTeamTurn() != playerColor) {
            throw new DataAccessException("Error: it's not your turn");
        }
        try {
            game.makeMove(move);
            ChessGame.TeamColor next = game.getTeamTurn();
            if (game.isInCheckmate(next) || game.isInStalemate(next)) {
                game.setGameOver(true);
            }
        } catch (InvalidMoveException e) {
            throw new DataAccessException("Error: invalid move");
        }
        GameData updatedGame = new GameData(gameData.gameID(), gameData.whiteUsername(),
                gameData.blackUsername(), gameData.gameName(), game);
        dataAccess.updateGame(String.format("%04d", gameID), updatedGame);
        return updatedGame;
    }

    public void leaveGame(String authToken, int gameID) throws DataAccessException {
        String username = getUsername(authToken);
        GameData game = getGame(authToken, gameID);
        GameData updatedGame;
        if (username.equals(game.whiteUsername())) {
            updatedGame = new GameData(game.gameID(), null, game.blackUsername(), game.gameName(), game.game());
        } else if (username.equals(game.blackUsername())) {
            updatedGame = new GameData(game.gameID(), game.whiteUsername(), null, game.gameName(), game.game());
        } else {
            return;
        }
        dataAccess.updateGame(String.format("%04d", gameID), updatedGame);
    }

    public void resignGame(String authToken, int gameID) throws DataAccessException {
        String username = getUsername(authToken);
        GameData gameData = getGame(authToken, gameID);
        boolean isWhite = username.equals(gameData.whiteUsername());
        boolean isBlack = username.equals(gameData.blackUsername());
        if (!isWhite && !isBlack) {
            throw new DataAccessException("Error: observers can't resign");
        }
        ChessGame game = gameData.game();
        if (game.isGameOver()) {
            throw new DataAccessException("Error: the game is over");
        }
        game.setGameOver(true);
        GameData updatedGame = new GameData(gameData.gameID(), gameData.whiteUsername(),
                gameData.blackUsername(), gameData.gameName(), game);
        dataAccess.updateGame(String.format("%04d", gameID), updatedGame);
    }
}
