package client;

import chess.ChessMove;
import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;

import java.io.IOException;
import java.net.URI;

public class WebSocketFacade extends Endpoint {

    private final Session session;
    private final Gson gson = new Gson();

    public WebSocketFacade(String serverUrl, ServerMessageHandler handler, ClientState state) throws ServerException {
        try {
            URI uri = new URI(serverUrl.replaceFirst("^http", "ws") + "/ws");
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, uri);
            this.session.addMessageHandler(new MessageHandler.Whole<String>() {
                @Override
                public void onMessage(String message) {
                    handler.handleServerMessage(state, message);   // <- this line changed
                }
            });
        } catch (Exception e) {
            throw new ServerException(e.getMessage(), 500);
        }
    }

    public void connect(String authToken, int gameID) throws ServerException {
        send(new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, gameID));
    }

    public void makeMove(String authToken, int gameID, ChessMove move) throws ServerException {
        send(new MakeMoveCommand(authToken, gameID, move));
    }

    public void leave(String authToken, int gameID) throws ServerException {
        try {
            send(new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, gameID));
        } finally {
            closeConnection();
        }
    }

    public void resign(String authToken, int gameID) throws ServerException {
        send(new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, gameID));
    }

    private void closeConnection() {
        try {
            session.close();
        } catch (IOException e) {
            //yummy exception just eat it
        }
    }

    private void send(UserGameCommand command) throws ServerException {
        try {
            session.getBasicRemote().sendText(gson.toJson(command));
        } catch (IOException e) {
            throw new ServerException("Error: Could not send to server", 500);
        }
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {}
}
