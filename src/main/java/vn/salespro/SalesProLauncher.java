package vn.salespro;

import javafx.application.Application;

/** Classpath-safe entry point for the shaded Windows JAR. */
public final class SalesProLauncher {
    private SalesProLauncher() {}

    public static void main(String[] args) {
        Application.launch(SalesProApp.class, args);
    }
}
