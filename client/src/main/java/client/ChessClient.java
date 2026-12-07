package client;

import chess.*;
import com.google.gson.Gson;
import model.*;
import ui.DrawChessBoard;
import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import java.util.*;


public class ChessClient implements ServerMessageHandler {

    private static final String HELP_LOGGED_OUT_MESSAGE = """
            Available commands:
            register <Username> <Password> <Email> -- creates a new account
            login <Username> <Password> -- login to an existing account
            quit -- exit the application
            help -- display available commands
            """;

    private static final String HELP_LOGGED_IN_MESSAGE = """
            Available commands:
            create <game name> -- create a new chess game
            list -- list all available games
            join <ID> [WHITE|BLACK] -- join the game as the provided color
            observe <ID> -- spectate a game
            logout -- sign out of current user
            quit -- signs out and exits the application
            """;

    private static final String HELP_IN_GAME_MESSAGE = """
            Available commands:
            draw -- redraws the current game board
            leave -- exit the game
            move <start> <end> -- attempt to move the piece at start to the end
            move <start> <end> <promotion> -- alternative move syntax for promoting a pawn
            resign -- forfeit the game
            highlight <position> --  highlight all possible moves for a given piece
            """;

    private final String url;
    private final ServerFacade serverFacade;
    private final DrawChessBoard drawChessBoard;
    private final Gson gson = new Gson();
    private WebSocketFacade ws;
    private final Scanner input = new Scanner(System.in);

    public ChessClient(String url) {
        this.url = url;
        serverFacade = new ServerFacade(url);
        drawChessBoard = new DrawChessBoard();
    }

    public void run() {
        ClientState state = new ClientState();
        while (state.running) {
            printPrompt(state);
            String response = input.nextLine();
            handle(response, state);
        }
        System.out.print("You quit the program. Yippee!");
    }

    private void printPrompt(ClientState state) {
        if (state.inGame) {
            System.out.print("[IN GAME] > ");
        } else if (state.loggedIn) {
            System.out.print("[LOGGED IN] > ");
        } else {
            System.out.print("[LOGGED OUT] > ");
        }
    }

    private void handle(String response, ClientState state) {
        String[] responseParts = response.trim().split("\\s+");
        if (state.inGame) {
            switch (responseParts[0]) {
                case "help", "h" -> System.out.print(HELP_IN_GAME_MESSAGE);
                case "draw", "d" -> redrawBoard(state);
                case "leave", "l" -> leaveGame(state);
                case "move", "m" -> makeMove(responseParts, state);
                case "resign", "r" -> resignGame(state);
                case "highlight", "hm" -> highlightMoves(responseParts, state);
                default -> System.out.println("Command not recognized. Type \"help\" for list of commands.");
            }
        } else if (state.loggedIn) {
            switch (responseParts[0]) {
                case "help", "h" -> System.out.print(HELP_LOGGED_IN_MESSAGE);
                case "logout", "l" -> logout(state);
                case "create", "c" -> createGame(responseParts, state);
                case "list", "ls" -> listGames(state);
                case "play", "p", "join", "j" -> joinGame(responseParts, state);
                case "observe", "o" -> observe(responseParts, state);
                case "quit", "q" -> state.running = false;
                default -> System.out.println("Command not recognized. Type \"help\" for list of commands.");
            }
        } else {
            switch (responseParts[0]) {
                case "help", "h" -> System.out.print(HELP_LOGGED_OUT_MESSAGE);
                case "register", "r" -> register(responseParts, state);
                case "login", "l" -> login(responseParts, state);
                case "quit", "q" -> state.running = false;
                default -> System.out.println("Command not recognized. Type \"help\" for list of commands.");
            }
        }
    }

    private void register(String[] responseParts, ClientState state) {
        if (responseParts.length != 4) {
            System.out.print("Register requires 3 arguments: <username>, <password>, <email>");
            return;
        }
        try {
            AuthData data = serverFacade.register(responseParts[1], responseParts[2], responseParts[3]);
            state.authToken = data.authToken();
            state.loggedIn = true;
            System.out.println(String.format("Register SUCCESS: Signed in as %s", data.username()));
        } catch (ServerException e) {
            String errorMessage = "Register FAILED";
            switch (e.statusCode) {
                case 400 -> errorMessage = errorMessage + ": Bad Request";
                case 403 -> errorMessage = errorMessage + ": Username already taken";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void login(String[] responseParts, ClientState state) {
        if (responseParts.length != 3) {
            System.out.println("Login requires 2 arguments: <username>, <password>");
            return;
        }
        try {
            AuthData data = serverFacade.login(responseParts[1], responseParts[2]);
            state.authToken = data.authToken();
            state.loggedIn = true;
            System.out.println(String.format("Login SUCCESS: Signed in as %s", data.username()));
        } catch (ServerException e) {
            String errorMessage = "Login FAILED";
            switch (e.statusCode) {
                case 400 -> errorMessage = errorMessage + ": Bad Request";
                case 401 -> errorMessage = errorMessage + ": Wrong password!";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void logout(ClientState state) {
        try {
            serverFacade.logout(state.authToken);
            state.authToken = null;
            state.loggedIn = false;
            System.out.println("Logout SUCCESS: Bye bye!");
        } catch (ServerException e) {
            String errorMessage = "Logout FAILED";
            switch (e.statusCode) {
                case 401 -> errorMessage = errorMessage + ": Authentication not recognized." +
                        " Try restarting the application";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void createGame(String[] responseParts, ClientState state) {
        if (responseParts.length != 2) {
            System.out.println("Create requires 1 argument: <game name>");
            return;
        }
        try {
            int gameID = serverFacade.createGame(responseParts[1], state.authToken);
            state.gameIDs.put(state.idCount, gameID);
            state.idCount++;
            System.out.println("Create SUCCESS: You can view the created game by running the list command!");
        } catch (ServerException e) {
            String errorMessage = "Create FAILED";
            switch (e.statusCode) {
                case 400 -> errorMessage = errorMessage + ": Bad Request";
                case 401 -> errorMessage = errorMessage + ": Authentication not recognized." +
                        " Try restarting the application";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void listGames(ClientState state) {
        try {
            List<ServerFacade.ListGameData> gameList = serverFacade.listGames(state.authToken);
            if (gameList.isEmpty()) {
                System.out.println("List SUCCESS: But there's no games! Create one by using the \"create\" command!");
            } else {
                state.gameIDs.clear();
                for (int i = 0; i < gameList.size(); i++) {
                    ServerFacade.ListGameData game = gameList.get(i);
                    state.gameIDs.put(i+1, game.gameID());
                    String wu;
                    String bu;
                    if (game.whiteUsername() == null) {
                        wu = "[ OPEN ]";
                    } else {
                        wu = game.whiteUsername();
                    }
                    if (game.blackUsername() == null) {
                        bu = "[ OPEN ]";
                    } else {
                        bu = game.blackUsername();
                    }
                    String out = String.format("%d) %s | White: %s | Black: %s",i+1, game.gameName(), wu, bu);
                    System.out.println(out);
                }
                System.out.println("List SUCCESS: Join a listed game by running \"join\" with the ID and Color");
            }
        } catch (ServerException e) {
            String errorMessage = "List FAILED";
            switch (e.statusCode) {
                case 401 -> errorMessage = errorMessage + ": Authentication not recognized." +
                        " Try restarting the application";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void joinGame(String[] responseParts, ClientState state) {
        if (responseParts.length != 3) {
            System.out.println("Play requires 2 arguments: <gameID>, [BLACK|WHITE]");
            return;
        }
        if (state.gameIDs.isEmpty()) {
            System.out.println("Uh oh! No valid games are found!" +
                    "\n Try running \"list\" to get games from the server.");
            return;
        }
        String color = responseParts[2];
        if (!(color.equals("WHITE") || color.equals("BLACK"))) {
            System.out.println("Team color can only be \"WHITE\" or \"BLACK\". This is case sensitive.");
            return;
        }
        try {
            int gameID = Integer.parseInt(responseParts[1]);
            if (!state.gameIDs.containsKey(gameID)) {
                System.out.println(String.format("%d is not in the list of games. Run \"list\" to see available games",
                        gameID));
                return;
            }
            int serverID = state.gameIDs.get(gameID);
            serverFacade.joinGame(serverID, color, state.authToken);
            state.isBlack = color.equals("BLACK");
            //websocket stuff
            ws = new WebSocketFacade(url, this::handleServerMessage, state);
            ws.connect(state.authToken, serverID);
            state.inGame = true;
            state.isObserver = false;
            state.currentID = serverID;

        } catch (NumberFormatException e) {
            System.out.println("Play FAILED: Make sure <gameID> is a number!");
            return;
        } catch (ServerException e) {
            state.inGame = false;
            ws = null;
            String errorMessage = "Play FAILED";
            switch (e.statusCode) {
                case 400 -> errorMessage += ": Bad Request";
                case 401 -> errorMessage += ": Authentication not recognized. Try restarting the application";
                case 403 -> errorMessage += String.format(": %s is already taken by another player!", color);
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void observe(String[] responseParts, ClientState state) {
        if (responseParts.length != 2) {
            System.out.println("Observe requires 1 argument: <GameID>");
            return;
        }
        if (state.gameIDs.isEmpty()) {
            System.out.println("Uh oh! No valid games are found!" +
                    "\n Try running \"list\" to get games from the server.");
            return;
        }
        try {
            int gameID = Integer.parseInt(responseParts[1]);
            if (!state.gameIDs.containsKey(gameID)) {
                System.out.println(String.format("%d is not in the list of games. Run \"list\" to see available games",
                        gameID));
                return;
            }
            int serverID = state.gameIDs.get(gameID);
            state.isBlack = false;
            state.isObserver = true;
            state.currentID = serverID;
            state.inGame = true;
            ws = new WebSocketFacade(url, this::handleServerMessage, state);
            ws.connect(state.authToken, serverID);
        } catch (NumberFormatException e) {
            System.out.println("Observe FAILED: Make sure <gameID> is a number!");
            return;
        } catch (ServerException e) {
            String errorMessage = "Play FAILED";
            switch (e.statusCode) {
                case 400 -> errorMessage += ": Bad Request";
                case 401 -> errorMessage += ": Authentication not recognized. Try restarting the application";
                default -> {}
            }
            System.out.println(errorMessage);
        }
    }

    private void redrawBoard(ClientState state) {
        drawChessBoard.printChessBoard(state.game, state.isBlack, null);
    }

    private void leaveGame(ClientState state) {
        boolean serverNotified = true;
        try {
            if (ws != null) {
                ws.leave(state.authToken, state.currentID);
            }
        } catch (ServerException e) {
            serverNotified = false;
        }
        ws = null;
        state.game = null;
        state.inGame = false;
        state.isObserver = false;
        System.out.println("Leave SUCCESS: You left the game.");
        if (!serverNotified) {
            System.out.println("The server couldn't be reached, you may still appear in the game.");
        }
    }

    private void makeMove(String[] responseParts, ClientState state) {
        if (responseParts.length < 3 || responseParts.length > 4) {
            System.out.println("Move requires 2 arguments: <start> <end>, like \"move e2 e4\"." +
                    "\nWhen promoting a pawn, add the piece as a third argument: [Q|R|B|N].");
            return;
        }
        ChessGame game = state.game;
        if (game == null) {
            System.out.println("Move FAILED: the game hasn't loaded yet. Try again in a moment.");
            return;
        }
        if (game.isGameOver()) {
            System.out.println("The game has ended. No more moves can be made.");
            return;
        }
        ChessPosition start = parsePosition(responseParts[1]);
        if (start == null) {
            return;
        }
        ChessPosition end = parsePosition(responseParts[2]);
        if (end == null) {
            return;
        }
        if (state.isObserver) {
            System.out.println("Move FAILED: observers can't make moves.");
            return;
        }
        ChessGame.TeamColor myColor;
        if (state.isBlack) {
            myColor = ChessGame.TeamColor.BLACK;
        } else {
            myColor = ChessGame.TeamColor.WHITE;
        }
        if (game.getTeamTurn() != myColor) {
            System.out.println("Please wait for the other player to make a move.");
            return;
        }
        ChessPiece piece = game.getBoard().getPiece(start);
        if (piece == null) {
            System.out.println("Move FAILED: there is no piece at " + responseParts[1] + ".");
            return;
        }
        if (piece.getTeamColor() != myColor) {
            System.out.println("Move FAILED: the piece at " + responseParts[1] + " isn't yours.");
            return;
        }
        ChessPiece.PieceType promotion = null;
        int lastRow;
        if (myColor == ChessGame.TeamColor.WHITE) {
            lastRow = 8;
        } else {
            lastRow = 1;
        }
        if (piece.getPieceType() == ChessPiece.PieceType.PAWN && end.getRow() == lastRow) {
            if (responseParts.length != 4) {
                System.out.println("Move FAILED: that move promotes your pawn. Add the piece you want, " +
                        "like \"move " + responseParts[1] + " " + responseParts[2] + " Q\" (Q, R, B, or N).");
                return;
            }
            promotion = parsePromotion(responseParts[3]);
            if (promotion == null) {
                System.out.println("Move FAILED: promotion piece must be Q, R, B, or N.");
                return;
            }
        }
        ChessMove move = new ChessMove(start, end, promotion);
        Collection<ChessMove> validMoves = game.validMoves(start);
        if (validMoves == null || !validMoves.contains(move)) {
            System.out.println("Move FAILED: " + responseParts[1] + " to " + responseParts[2] +
                    " is not a legal move. Try \"highlight " + responseParts[1] +
                    "\" to see where that piece can go.");
            return;
        }
        //Websocket Stuff
        try {
            ws.makeMove(state.authToken, state.currentID, move);
        } catch (ServerException e) { //potentially catch helpful messages and display them later
            System.out.println("Move FAILED: Something went wrong!");
        }
    }

    private ChessPiece.PieceType parsePromotion(String input) {
        return switch (input.toUpperCase()) {
            case "Q" -> ChessPiece.PieceType.QUEEN;
            case "R" -> ChessPiece.PieceType.ROOK;
            case "B" -> ChessPiece.PieceType.BISHOP;
            case "N" -> ChessPiece.PieceType.KNIGHT;
            default -> null;
        };
    }

    private void resignGame(ClientState state) {
        if (ws == null) {
            System.out.println("Resign FAILED: you aren't connected to a game.");
            return;
        }
        if (state.isObserver) {
            System.out.println("Resign FAILED: observers can't resign. Use \"leave\" to stop watching.");
            return;
        }
        System.out.print("Are you sure you want to resign? This forfeits the game. (yes/no) > ");
        String answer = input.nextLine().trim().toLowerCase();
        if (!answer.equals("yes") && !answer.equals("y")) {
            System.out.println("Resign cancelled.");
            return;
        }
        try {
            ws.resign(state.authToken, state.currentID);
        } catch (ServerException e) {
            System.out.println("Resign FAILED: something went wrong with the server! Try again!");
        }
    }

    private void highlightMoves(String[] responseParts, ClientState state) {
        if (responseParts.length != 2) {
            System.out.println("Highlight requires 1 argument: <chess position>");
            return;
        }
        String posString = responseParts[1];
        ChessPosition pos = parsePosition(posString);
        if (pos == null) {
            return;
        }
        drawChessBoard.printChessBoard(state.game, state.isBlack, pos);
    }

    private ChessPosition parsePosition(String input) {
        String errorMessage = "\"" + input + "\" is not a valid position. "
                + "Use a letter a-h followed by a number 1-8, like e2.";
        if (input == null || input.length() != 2) {
            System.out.println(errorMessage);
            return null;
        }
        char file = Character.toLowerCase(input.charAt(0));
        char rank = input.charAt(1);
        if (file < 'a' || file > 'h' || rank < '1' || rank > '8') {
            System.out.println(errorMessage);
            return null;
        }
        int row = rank - '0';
        int col = file - 'a' + 1;
        return new ChessPosition(row, col);
    }

    private void loadGame(ClientState state, LoadGameMessage message) {
        state.game = message.getGame();
        drawChessBoard.printChessBoard(state.game, state.isBlack, null);
        printPrompt(state);
    }

    private void notification(ClientState state, NotificationMessage notification) {
        System.out.println("\n" + notification.getMessage());
        printPrompt(state);
    }

    //FOR NOW JUST PRINT THE MESSAGE MAKE IT PRETTY LATER
    private void error(ClientState state, ErrorMessage errorMessage) {
        System.out.println("Server Error: Something went wrong!");
        printPrompt(state);
    }

    @Override
    public void handleServerMessage(ClientState state, String json) {
//        System.out.println("DEBUG" + json);
        ServerMessage base = gson.fromJson(json, ServerMessage.class);
        switch (base.getServerMessageType()) {
            case LOAD_GAME -> loadGame(state, gson.fromJson(json, LoadGameMessage.class));
            case NOTIFICATION -> notification(state, gson.fromJson(json, NotificationMessage.class));
            case ERROR -> error(state, gson.fromJson(json, ErrorMessage.class));
            default -> System.out.println(json);
        }
    }
}
