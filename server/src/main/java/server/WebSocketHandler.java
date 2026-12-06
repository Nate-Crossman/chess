package server;

import com.google.gson.Gson;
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
    private final ConnectionManager connections = new ConnectionManager();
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
        connections.remove(ctx);
    }

    private void connect(WsContext ctx, UserGameCommand command) {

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