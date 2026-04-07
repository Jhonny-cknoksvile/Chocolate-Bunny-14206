package com.yourmod.playertracker;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.List;

/**
 * PlayerTrackerServer
 *
 * A lightweight HTTP server that exposes all online players'
 * positions as JSON at: http://localhost:25580/players
 *
 * HOW TO INTEGRATE:
 * 1. Drop this file into your mod's source package
 * 2. Change the package name at the top to match your mod's package
 * 3. In your main mod class (where onInitialize() lives), add:
 *
 *      PlayerTrackerServer.start(server);
 *
 *    ...where `server` is your MinecraftServer instance.
 *    If you don't have it in onInitialize(), use the ServerLifecycleEvents
 *    callback shown at the bottom of this file.
 */
public class PlayerTrackerServer {

    // Change this port if 25580 is already in use
    private static final int PORT = 25580;

    private static HttpServer httpServer;

    /**
     * Starts the HTTP server. Call this once when your mod/server initializes.
     * @param minecraftServer The running MinecraftServer instance
     */
    public static void start(MinecraftServer minecraftServer) {
        try {
            httpServer = HttpServer.create(new InetSocketAddress(PORT), 0);

            // Main endpoint: GET /players
            httpServer.createContext("/players", new PlayerHandler(minecraftServer));

            // Health check endpoint: GET /ping
            httpServer.createContext("/ping", exchange -> {
                sendResponse(exchange, 200, "{\"status\":\"ok\"}");
            });

            httpServer.setExecutor(null); // Default executor
            httpServer.start();

            System.out.println("[PlayerTracker] HTTP server started on port " + PORT);
            System.out.println("[PlayerTracker] Player positions available at http://localhost:" + PORT + "/players");

        } catch (IOException e) {
            System.err.println("[PlayerTracker] Failed to start HTTP server: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Stops the HTTP server gracefully. Call this when the server shuts down.
     */
    public static void stop() {
        if (httpServer != null) {
            httpServer.stop(0);
            System.out.println("[PlayerTracker] HTTP server stopped.");
        }
    }

    // -------------------------------------------------------------------------
    // Internal handler for /players
    // -------------------------------------------------------------------------

    private static class PlayerHandler implements HttpHandler {

        private final MinecraftServer minecraftServer;

        public PlayerHandler(MinecraftServer minecraftServer) {
            this.minecraftServer = minecraftServer;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {

            // Allow browser dashboards on any origin to connect
            exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
            exchange.getResponseHeaders().add("Content-Type", "application/json");

            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                sendResponse(exchange, 405, "{\"error\":\"Method not allowed\"}");
                return;
            }

            try {
                String json = buildPlayerJson();
                sendResponse(exchange, 200, json);
            } catch (Exception e) {
                sendResponse(exchange, 500, "{\"error\":\"Internal server error\"}");
                e.printStackTrace();
            }
        }

        private String buildPlayerJson() {
            List<ServerPlayerEntity> players = minecraftServer.getPlayerManager().getPlayerList();

            StringBuilder sb = new StringBuilder();
            sb.append("{\"players\":[");

            for (int i = 0; i < players.size(); i++) {
                ServerPlayerEntity player = players.get(i);

                String name = player.getName().getString();
                double x = Math.round(player.getX() * 100.0) / 100.0;
                double y = Math.round(player.getY() * 100.0) / 100.0;
                double z = Math.round(player.getZ() * 100.0) / 100.0;

                // Get the dimension the player is in
                String dimension = player.getWorld().getRegistryKey().getValue().toString();
                String dimShort;
                if (dimension.contains("the_nether")) {
                    dimShort = "Nether";
                } else if (dimension.contains("the_end")) {
                    dimShort = "End";
                } else {
                    dimShort = "Overworld";
                }

                // Get health (out of 20)
                float health = Math.round(player.getHealth() * 10f) / 10f;

                sb.append("{");
                sb.append("\"name\":\"").append(escapeName(name)).append("\",");
                sb.append("\"x\":").append(x).append(",");
                sb.append("\"y\":").append(y).append(",");
                sb.append("\"z\":").append(z).append(",");
                sb.append("\"dimension\":\"").append(dimShort).append("\",");
                sb.append("\"health\":").append(health);
                sb.append("}");

                if (i < players.size() - 1) {
                    sb.append(",");
                }
            }

            sb.append("],\"count\":").append(players.size()).append("}");
            return sb.toString();
        }

        // Basic escape for player names to avoid JSON breakage
        private String escapeName(String name) {
            return name.replace("\\", "\\\\").replace("\"", "\\\"");
        }
    }

    // -------------------------------------------------------------------------
    // Helper
    // -------------------------------------------------------------------------

    private static void sendResponse(HttpExchange exchange, int statusCode, String body) throws IOException {
        byte[] bytes = body.getBytes("UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    // -------------------------------------------------------------------------
    // INTEGRATION EXAMPLE
    // -------------------------------------------------------------------------
    //
    // If your mod's onInitialize() doesn't have a MinecraftServer reference yet,
    // use this Fabric lifecycle event. Paste this into your main mod class:
    //
    //   import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
    //
    //   @Override
    //   public void onInitialize() {
    //       // ... your existing code ...
    //
    //       ServerLifecycleEvents.SERVER_STARTED.register(server -> {
    //           PlayerTrackerServer.start(server);
    //       });
    //
    //       ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
    //           PlayerTrackerServer.stop();
    //       });
    //   }
    //
    // -------------------------------------------------------------------------
}
