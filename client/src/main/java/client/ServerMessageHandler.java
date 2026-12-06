package client;

public interface ServerMessageHandler {
    void handleServerMessage(ClientState state, String json);
}
