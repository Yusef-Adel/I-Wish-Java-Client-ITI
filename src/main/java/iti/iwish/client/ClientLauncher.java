package iti.iwish.client;

import javafx.application.Application;

// A separate launcher also allows java -jar with the adjacent JavaFX libraries.
public class ClientLauncher {
    public static void main(String[] args) {
        Application.launch(ClientApplication.class, args);
    }
}
