package server;

import com.google.gson.Gson;
import dataaccess.DataAccessException;
import dataaccess.sql.MySQLDataAccess;
import io.javalin.*;
import io.javalin.http.Context;
import model.*;
import service.Service;

import java.util.Collection;
import java.util.Map;

public class Server {

    private final Javalin javalin;
    private Service service;
    private WebSocketHandler wsHandler;

    public Server() {
        try {
            this.service = new Service(new MySQLDataAccess());
            this.wsHandler = new WebSocketHandler(service);
        } catch (DataAccessException e) {
            throw new RuntimeException(e);
//            this.service = new Service(new MemoryDataAccess());
        }

        javalin = Javalin.create(config -> config.staticFiles.add("web"))
                .post("/user", this::register)
                .delete("/db", this::clear)
                .post("/session", this::login)
                .delete("/session", this::logout)
                .post("/game", this::createGame)
                .get("/game", this::listGames)
                .put("/game", this::joinGame)
                .ws("/ws", ws -> {
                    ws.onConnect(ctx -> ctx.enableAutomaticPings());
                    ws.onMessage(wsHandler::onMessage);
                    ws.onClose(wsHandler::onClose);
                })
                .exception(Exception.class, this::exceptionHandler);


        // Register your endpoints and exception handlers here.

    }
    public void register(Context ctx) throws DataAccessException {
        UserData inputData = new Gson().fromJson(ctx.body(), UserData.class);
        AuthData authData = service.register(inputData);
        ctx.status(200);
        ctx.result(new Gson().toJson(authData));
    }

    public void clear(Context ctx) throws DataAccessException {
        service.clear();
        ctx.status(200);
        ctx.result("{}");
    }

    public void login(Context ctx) throws DataAccessException {
        LoginRequest request = new Gson().fromJson(ctx.body(), LoginRequest.class);
        AuthData authData = service.login(request.username(), request.password());
        ctx.status(200);
        ctx.result(new Gson().toJson(authData));
    }

    public void logout(Context ctx) throws DataAccessException {
        String authToken = ctx.header("authorization");
        service.logout(authToken);
        ctx.status(200);
        ctx.result("{}");
    }

    public void createGame(Context ctx) throws DataAccessException {
        String authToken = ctx.header("authorization");
        CreateGameRequest request = new Gson().fromJson(ctx.body(), CreateGameRequest.class);
        int id = service.createGame(authToken, request.gameName());
        ctx.status(200);
        ctx.result(new Gson().toJson(Map.of("gameID", String.format("%04d",id))));
    }

    public void listGames(Context ctx) throws DataAccessException {
        String authToken = ctx.header("authorization");
        Collection<GameData> games = service.getListGames(authToken);
        ctx.status(200);
        ctx.result(new Gson().toJson(Map.of("games", games)));
    }

    public void joinGame(Context ctx) throws DataAccessException {
        String authToken = ctx.header("authorization");
        JoinGameRequest request = new Gson().fromJson(ctx.body(), JoinGameRequest.class);
        service.joinGame(authToken, request.playerColor(), request.gameID());
        ctx.status(200);
        ctx.result("{}");
    }

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }

    private void exceptionHandler(Exception e, Context ctx) {
        int status;
        String errorMessage = e.getMessage();
        if (!errorMessage.startsWith("Error: ")) {
            errorMessage = "Error: " + errorMessage;
        }
        switch (errorMessage) {
            case "Error: bad request" -> status = 400;
            case "Error: unauthorized" -> status = 401;
            case "Error: already taken" -> status = 403;
            case null, default -> status = 500;
        }
        ctx.status(status);
        ctx.result(String.format("{\"message\":\"%s\"}", errorMessage));
    }
}


