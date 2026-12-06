package smartfood.web;

import java.awt.Desktop;
import java.io.IOException;
import java.net.BindException;
import java.net.URI;

/**
 * Entry point aplikasi web SmartFoodInventory.
 * Menjalankan Java HTTP Server bawaan JDK dan membuka UI web di browser.
 *
 * Jalankan:
 *   java -cp out smartfood.web.SmartFoodWebApp
 *   java -cp out smartfood.web.SmartFoodWebApp 8080
 */
public final class SmartFoodWebApp {
    private SmartFoodWebApp() { }

    public static void main(String[] args) throws IOException {
        int requestedPort = 8080;
        boolean openBrowser = true;
        for (String arg : args) {
            if ("--no-browser".equalsIgnoreCase(arg)) {
                openBrowser = false;
            } else {
                try {
                    requestedPort = Integer.parseInt(arg);
                } catch (NumberFormatException ignored) {
                }
            }
        }

        SmartFoodWebServer server = startWithFallback(requestedPort);
        String url = "http://localhost:" + server.getPort();
        System.out.println("============================================================");
        System.out.println(" SmartFoodInventory Java Web Server berjalan!");
        System.out.println(" URL     : " + url);
        System.out.println(" Storage : " + server.getRepository().getStorageMode());
        System.out.println(" Info    : " + server.getRepository().getStatusMessage());
        System.out.println(" Tekan Ctrl+C di terminal untuk menghentikan server.");
        System.out.println("============================================================");

        if (openBrowser) {
            tryOpenBrowser(url);
        }

        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
    }

    private static SmartFoodWebServer startWithFallback(int port) throws IOException {
        try {
            SmartFoodWebServer s = new SmartFoodWebServer(port);
            s.start();
            return s;
        } catch (BindException e) {
            SmartFoodWebServer s = new SmartFoodWebServer(0);
            s.start();
            return s;
        }
    }

    private static void tryOpenBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
            // Lingkungan tanpa desktop/browser: user bisa buka URL secara manual.
        }
    }
}
