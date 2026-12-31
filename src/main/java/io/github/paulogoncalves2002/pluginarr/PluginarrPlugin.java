package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.papermc.paper.ServerBuildInfo;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class PluginarrPlugin extends JavaPlugin implements Listener {
    private static final List<String> COMMANDS =
            List.of("list", "check", "update", "cancel", "rollback", "upgrade", "password");

    private Manager manager;
    private Auth auth;
    private final Attempts attempts = new Attempts(Clock.systemUTC());
    private WebServer web;
    private VersionFile versionFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        FileConfiguration config = getConfig();
        Path data = getDataFolder().toPath();
        try {
            ServerBuildInfo build = ServerBuildInfo.buildInfo();
            Manager.Server server = new Manager.Server(build.brandName(), build.minecraftVersionId(),
                    build.buildNumber().orElse(0), Runtime.version().feature(), imageVersion());
            versionFile = VersionFile.of(System.getenv(), imageVersion());
            keepVersionFile();
            Http http = new Http(getPluginMeta().getVersion(), config.getString("github-token", ""));
            Settings settings = new Settings(data.resolve("settings.json"));
            http.githubToken(settings.githubToken());
            Sites sites = new Sites(http, server.software(), new GitHub(http, data.resolve("github.json")));
            Installer installer = new Installer(http, Bukkit.getUpdateFolderFile().toPath(), data.resolve("backups"),
                    server.minecraft(), server.java(), Math.max(1, config.getInt("backups-to-keep", 3)));
            manager = new Manager(data.toAbsolutePath().getParent(), server, new Scanner(sites, knownSources()), sites,
                    new Paper(http), new Catalog(http, server.software()), installer, settings,
                    config.getBoolean("allow-prereleases", false) ? Channel.ALPHA : Channel.STABLE,
                    runtime(config.getBoolean("restart.enabled", false)),
                    new ServerLog(Path.of("logs", "latest.log"), Clock.systemDefaultZone()), versionFile, getLogger());
            auth = new Auth(data.resolve("auth.json"));
        } catch (IOException problem) {
            getLogger().severe("Pluginarr cannot start: " + problem.getMessage());
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        if (config.getBoolean("web.enabled", true)) {
            startWeb(config);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, manager::readLog, 20L, 20L * 30);
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, manager::lookForLateFiles, 20L * 60, 20L * 60);
        long hours = Math.max(1, config.getLong("check-every-hours", 12));
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::scheduledCheck, 20L * 30, 20L * 3600 * hours);
    }

    private void startWeb(FileConfiguration config) {
        String bind = config.getString("web.bind", "0.0.0.0");
        int port = config.getInt("web.port", 25590);
        try {
            web = new WebServer(new InetSocketAddress(bind, port), config.getString("web.public-url", ""),
                    config.getStringList("web.mcp-redirects"), manager, auth, attempts,
                    new Mcp(manager, getPluginMeta().getVersion()), getLogger());
            getLogger().info("Web page and MCP server on port " + port + ".");
            if (!auth.hasPassword()) {
                getLogger().info("Run \"pluginarr password\" to get the password for the web page.");
            }
        } catch (IOException | RuntimeException problem) {
            getLogger().severe("The web page could not start on " + bind + ":" + port + ": " + problem.getMessage());
        }
    }

    @Override
    public void onDisable() {
        if (web != null) {
            web.stop();
        }
        keepVersionFile();
    }

    private void keepVersionFile() {
        try {
            if (versionFile != null) {
                versionFile.ensure();
            }
        } catch (IOException problem) {
            getLogger().severe("The container may not start again, because " + VersionFile.NAME
                    + " could not be written: " + problem.getMessage());
        }
    }

    /** The itzg/minecraft-server image downloads the server named by VERSION each time it starts. */
    private static String imageVersion() {
        if (!Files.exists(Path.of("/image/scripts/start"))) {
            return null;
        }
        // The image replaces VERSION itself with the one it found, and keeps what was asked for under another name.
        String declared = System.getenv("DECLARED_VERSION");
        String version = declared == null ? System.getenv("VERSION") : declared;
        return version == null || version.isBlank() ? "LATEST" : version;
    }

    private Map<String, String> knownSources() throws IOException {
        Map<String, String> known = new HashMap<>();
        try (InputStream in = getResource("known-sources.json")) {
            JsonObject json = new Gson().fromJson(
                    new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            json.entrySet().forEach(entry -> known.put(entry.getKey(), entry.getValue().getAsString()));
        }
        return known;
    }

    private void scheduledCheck() {
        try {
            manager.checkOnSchedule();
            getLogger().info("Plugins with an update: " + manager.updateCount() + ".");
        } catch (IOException | RuntimeException problem) {
            getLogger().warning("The update check failed: " + problem.getMessage());
        }
    }

    private Manager.Runtime runtime(boolean restartAllowed) {
        Instant started = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        return new Manager.Runtime() {
            @Override
            public String state(String name) {
                // The server replaces spaces in names the same way.
                Plugin plugin = Bukkit.getPluginManager().getPlugin(name.replace(' ', '_'));
                return plugin == null ? "not_loaded" : plugin.isEnabled() ? "running" : "disabled";
            }

            @Override
            public Instant started() {
                return started;
            }

            @Override
            public void restart() {
                PluginarrPlugin.this.restart();
            }

            @Override
            public boolean restartAllowed() {
                return restartAllowed;
            }
        };
    }

    private void restart() {
        Bukkit.getScheduler().runTask(this, () -> {
            Bukkit.broadcast(Component.text("The server restarts in 10 seconds."));
            Bukkit.getScheduler().runTaskLater(this, Bukkit::shutdown, 200L);
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        int updates = manager.updateCount();
        if (updates > 0 && getConfig().getBoolean("tell-admins", true) && event.getPlayer().hasPermission("pluginarr.admin")) {
            event.getPlayer().sendMessage("[Pluginarr] Plugins with an update: " + updates + ". See /pluginarr list");
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || !COMMANDS.contains(args[0])) {
            sender.sendMessage("/" + label + " " + String.join(" | ", COMMANDS));
            return true;
        }
        if (args[0].equals("password")) {
            // Answered at once, so that it also reaches a remote console, which does not wait.
            try {
                sender.sendMessage("New password: " + auth.newPassword());
                attempts.reset();
                sender.sendMessage("Everyone was signed out, and connected MCP clients have to connect again.");
            } catch (IOException problem) {
                sender.sendMessage("The password could not be saved: " + problem.getMessage());
            }
            return true;
        }
        if (args[0].equals("list")) {
            answer(sender, args);
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> answer(sender, args));
        }
        return true;
    }

    private void answer(CommandSender sender, String[] args) {
        String name = args.length > 1 ? args[1] : null;
        try {
            switch (args[0]) {
                case "check" -> {
                    manager.check();
                    list(sender);
                }
                case "update" -> {
                    if (name == null) {
                        sender.sendMessage("Give a plugin name, or all.");
                        return;
                    }
                    for (JsonElement result : manager.update(name.equals("all") ? null : List.of(name))) {
                        sender.sendMessage(Json.text(result, "name") + ": " + (Json.flag(result, "downloaded")
                                ? Json.text(result, "version") + " starts with the next restart"
                                : Json.text(result, "problem")));
                    }
                }
                case "cancel" -> {
                    manager.cancel(name);
                    sender.sendMessage("Cancelled.");
                }
                case "rollback" -> sender.sendMessage(manager.rollback(name, args.length > 2 ? args[2] : null)
                        + " is put back with the next restart.");
                case "upgrade" -> upgrades(sender);
                default -> list(sender);
            }
        } catch (Manager.Refused | IOException problem) {
            sender.sendMessage(String.valueOf(problem.getMessage()));
        }
    }

    private void list(CommandSender sender) throws IOException {
        JsonObject overview = manager.overview();
        if (Json.at(overview, "checked") == null) {
            sender.sendMessage("The first check has not finished yet.");
            return;
        }
        int none = 0;
        for (JsonElement plugin : Json.list(overview, "plugins")) {
            String text = Json.text(plugin, "name") + " " + Json.text(plugin, "version");
            if (Json.at(plugin, "waiting") != null) {
                sender.sendMessage(text + " -> " + Json.text(plugin, "waiting") + " (waiting for a restart)");
            } else if (Json.at(plugin, "update") != null) {
                sender.sendMessage(text + " -> " + Json.text(plugin, "update", "version"));
            } else {
                none++;
            }
        }
        sender.sendMessage("Plugins without an update: " + none);
    }

    private void upgrades(CommandSender sender) throws IOException {
        List<JsonElement> newer = Json.list(manager.overview(), "server", "newer_versions");
        if (newer.isEmpty()) {
            sender.sendMessage("No newer Minecraft version was found.");
        }
        for (JsonElement version : newer) {
            sender.sendMessage("Minecraft " + Json.text(version, "minecraft") + ": " + Json.text(version, "verdict")
                    + " (ready " + Json.text(version, "ready_count") + ", after update "
                    + Json.text(version, "after_update_count") + ", not declared "
                    + Json.text(version, "not_declared_count") + ", unknown " + Json.text(version, "unknown_count") + ")");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        Stream<String> options = Stream.of();
        if (args.length == 1) {
            options = COMMANDS.stream();
        } else if (args.length == 2 && List.of("update", "cancel", "rollback").contains(args[0])) {
            List<String> names = new ArrayList<>(manager.names());
            if (args[0].equals("update")) {
                names.add("all");
            }
            options = names.stream();
        }
        String typed = args[args.length - 1].toLowerCase();
        return options.filter(option -> option.toLowerCase().startsWith(typed)).toList();
    }
}
