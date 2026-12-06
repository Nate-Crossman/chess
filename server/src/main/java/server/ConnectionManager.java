package server;

import io.javalin.websocket.WsContext;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

//CONNECTION MANAGER REMEBERS WHICH WEBSOCKETS GO WITH WHICH GAMES
//if game 5 has something happen, everyone in game 5 needs to know about it. This keeps track of it so we can tell them.
class ConnectionManager {
    // gameID -> (sessionId -> connection)
    private final Map<Integer, Map<String, WsContext>> games = new ConcurrentHashMap<>();

    void add(int gameID, WsContext ctx) {
        games.computeIfAbsent(gameID, id -> new ConcurrentHashMap<>()).put(ctx.sessionId(), ctx);
    }

    void remove(WsContext ctx) {
        for (Map<String, WsContext> connections : games.values()) {
            connections.remove(ctx.sessionId());
        }
    }

    void broadcast(int gameID, WsContext exclude, String json) {
        Map<String, WsContext> connections = games.get(gameID);
        if (connections == null) {
            return;
        }
        for (WsContext connection : connections.values()) {
            if (exclude != null && connection.sessionId().equals(exclude.sessionId())) {
                continue;
            }
            try {
                connection.send(json);
            } catch (RuntimeException ignored) {
                // that client probably disconnected; onClose will clean it up
            }
        }
    }
}