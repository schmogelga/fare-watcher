package dev.farewatcher.core;

/**
 * Minimal entry point for the fare-watcher core skeleton.
 * Product logic lands in later MVP slices.
 */
public final class App {

    private App() {}

    public static void main(String[] args) {
        System.out.println("fare-watcher-core " + version());
    }

    static String version() {
        return "0.0.1-SNAPSHOT";
    }
}
