package server;

import com.google.gson.Gson;
import dataaccess.DataAccessException;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsMessageContext;
import model.GameData;
import service.Service;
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

    private void makeMove(WsContext ctx, UserGameCommand command) {

    }

    private void leave(WsContext ctx, UserGameCommand command) {

    }

    private void resign(WsContext ctx, UserGameCommand command) {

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