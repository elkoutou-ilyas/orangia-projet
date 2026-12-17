package com.orangia;

/**
 * Point d'entrée autonome pour le packaging JAR / EXE (jpackage),
 * évitant l'erreur « JavaFX runtime components are missing ».
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Main.main(args);
    }
}
