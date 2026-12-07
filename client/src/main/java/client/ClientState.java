package client;

import chess.ChessGame;

import java.util.HashMap;
import java.util.Map;

//wow this is a really stupid way to do this but if it aint broke dont fix it, eh?
public class ClientState {
    //    Default states on bootup
    boolean running = true;
    boolean loggedIn = false;
    String authToken;
    Map<Integer, Integer> gameIDs = new HashMap<>();
    int idCount = 1;
    volatile boolean inGame = false;
    volatile boolean isBlack = false;
    volatile boolean isObserver = false;
    volatile ChessGame game;
    volatile int currentID;
}