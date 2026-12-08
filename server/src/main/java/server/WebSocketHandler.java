package server;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPosition;
import com.google.gson.Gson;
import dataaccess.DataAccessException;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsMessageContext;
import model.GameData;
import service.Service;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

public class WebSocketHandler {

    private final Service service;
    private final ConnectionManager connectionManager = new ConnectionManager();
    private final Gson gson = new Gson();

    public WebSocketHandler(Service service) {
        this.service = service;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);
            switch (command.getCommandType()) {
                case CONNECT -> connect(ctx, command);
                case MAKE_MOVE -> makeMove(ctx, command);
                case LEAVE -> leave(ctx, command);
                case RESIGN -> resign(ctx, command);
            }
        } catch (Exception e) {
            sendError(ctx, errorText(e));
        }
    }

    public void onClose(WsCloseContext ctx) {
        connectionManager.remove(ctx);
    }

    private void connect(WsContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null) {
            throw new DataAccessException("bad request");
        }
        String authToken = command.getAuthToken();
        int gameID = command.getGameID();
        String username = service.getUsername(authToken);
        GameData gameData = service.getGame(authToken, gameID);
        connectionManager.add(gameID, ctx); //let the connection Manager know we are connected
        ctx.send(gson.toJson(new LoadGameMessage(gameData.game()))); //tells us to load the new board
        String color;
        if (username.equals(gameData.whiteUsername())) {
            color = "white";
        } else if (username.equals(gameData.blackUsername())) {
            color = "black";
        } else {
            color = null;
        }
        String text;
        if (color == null) {
            text = username + " is observing the game";
        } else {
            text = username + " joined the game as " + color;
        }
        connectionManager.broadcast(gameID, ctx, gson.toJson(new NotificationMessage(text)));
    }

    private void makeMove(WsMessageContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null) {
            throw new DataAccessException("Error: bad request");
        }
        MakeMoveCommand moveCommand = gson.fromJson(ctx.message(), MakeMoveCommand.class);
        ChessMove move = moveCommand.getMove();
        if (move == null) {
            throw new DataAccessException("Error: bad request");
        }
        int gameID = command.getGameID();
        String username = service.getUsername(command.getAuthToken());
        GameData updated = service.makeMove(command.getAuthToken(), gameID, move);
        ChessGame game = updated.game();
        //update board
        connectionManager.broadcast(gameID, null, gson.toJson(new LoadGameMessage(game)));
        //announce move
        String moveText = username + " moved " + describe(move.getStartPosition())
                + " to " + describe(move.getEndPosition());
        connectionManager.broadcast(gameID, ctx, gson.toJson(new NotificationMessage(moveText)));
        //mate messages
        ChessGame.TeamColor next = game.getTeamTurn();
        String nextName;
        if (next == ChessGame.TeamColor.WHITE) {
            nextName = updated.whiteUsername();
        } else {
            nextName = updated.blackUsername();
        }
        String status = null;
        if (game.isInCheckmate(next)) {
            status = nextName + " is in checkmate!\n" + username + " wins!\n" + "GAME OVER" ;
        } else if (game.isInStalemate(next)) {
            status = "The game is in stalemate\nGAME OVER";
        } else if (game.isInCheck(next)) {
            status = nextName + " is in check";
        }
        if (status != null) {
            connectionManager.broadcast(gameID, null, gson.toJson(new NotificationMessage(status)));
        }
    }

    private String describe(ChessPosition position) {
        char file = (char) ('a' + position.getColumn() - 1);
        return "" + file + position.getRow();
    }

    private void leave(WsContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null) {
            throw new DataAccessException("Error: bad request");
        }
        int gameID = command.getGameID();
        String username = service.getUsername(command.getAuthToken());
        service.leaveGame(command.getAuthToken(), gameID);
        connectionManager.remove(ctx);
        connectionManager.broadcast(gameID, null,
                gson.toJson(new NotificationMessage(username + " left the game")));
    }

    private void resign(WsContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null) {
            throw new DataAccessException("Error: bad request");
        }
        int gameID = command.getGameID();
        String username = service.getUsername(command.getAuthToken());
        service.resignGame(command.getAuthToken(), gameID);
        connectionManager.broadcast(gameID, null,
                gson.toJson(new NotificationMessage(username + " resigned. The game is over.")));
    }

    private void sendError(WsContext ctx, String message) {
        ctx.send(gson.toJson(new ErrorMessage(message)));
    }

    private String errorText(Exception e) {
        String message = e.getMessage();
        if (message == null) {
            message = "something went wrong";
        }
        if (message.startsWith("Error: ")) {
            return message;
        }
        return "Error: " + message;
    }
}