package io.github.paulogoncalves2002.pluginarr;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** The web page, its API, the MCP endpoint and the sign-in that MCP clients use (OAuth 2.1 with PKCE). */
class WebServer {
    private static final String COOKIE = "pluginarr";
    private static final Duration SESSION = Duration.ofDays(30);
    private static final Duration ACCESS = Duration.ofHours(1);
    private static final Duration REFRESH = Duration.ofDays(60);
    private static final int MOST_BODY = 256 * 1024;
    private static final Map<String, String> FILES = Map.of("/", "index.html", "/app.js", "app.js", "/theme.js", "theme.js",
            "/style.css", "style.css", "/icon.svg", "icon.svg");
    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8",
            "js", "text/javascript; charset=utf-8", "css", "text/css; charset=utf-8", "svg", "image/svg+xml");
    /** Where the pictures in plugin descriptions may come from: the sites themselves, and where most authors keep theirs. */
    private static final String PICTURES = "https://cdn.modrinth.com https://hangarcdn.papermc.io https://hangar.papermc.io "
            + "https://github.com https://*.githubusercontent.com https://i.imgur.com";
    private static final Pattern HOST = Pattern.compile("[A-Za-z0-9.-]+(:\\d{1,5})?|\\[[0-9a-fA-F:]+](:\\d{1,5})?");
    private static final Pattern LOOPBACK = Pattern.compile("http://(localhost|127\\.0\\.0\\.1)(:\\d{1,5})?(/[^#]*)?");

    /** An answer that is ready to send. */
    private record Reply(int status, String type, byte[] body) {
    }

    private final Manager manager;
    private final Auth auth;
    private final Mcp mcp;
    private final String publicUrl;
    /** Where an MCP client may send people back after they sign in. */
    private final List<String> redirects;
    private final Logger log;
    private final Attempts attempts;
    private final HttpServer server;
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();

    WebServer(InetSocketAddress address, String publicUrl, List<String> redirects, Manager manager, Auth auth, Attempts attempts,
              Mcp mcp, Logger log) throws IOException {
        this.manager = manager;
        this.auth = auth;
        this.attempts = attempts;
        this.mcp = mcp;
        this.publicUrl = publicUrl == null ? "" : publicUrl.trim().replaceAll("/+$", "");
        this.redirects = redirects;
        this.log = log;
        server = HttpServer.create(address, 0);
        server.setExecutor(workers);
        server.createContext("/", this::handle);
        server.start();
    }

    int port() {
        return server.getAddress().getPort();
    }

    void stop() {
        server.stop(0);
        workers.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; img-src 'self' " + PICTURES + "; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
            Reply reply;
            try {
                reply = route(exchange);
            } catch (Manager.Refused refused) {
                reply = problem(400, refused.getMessage());
            } catch (JsonParseException | IllegalStateException | IllegalArgumentException bad) {
                reply = problem(400, "The request could not be read.");
            } catch (IOException | RuntimeException failed) {
                log.log(Level.WARNING, "Request to " + exchange.getRequestURI().getPath() + " failed", failed);
                reply = problem(500, String.valueOf(failed.getMessage()));
            }
            if (reply.type() != null) {
                exchange.getResponseHeaders().set("Content-Type", reply.type());
            }
            boolean empty = reply.body().length == 0 || exchange.getRequestMethod().equals("HEAD");
            exchange.sendResponseHeaders(reply.status(), empty ? -1 : reply.body().length);
            if (!empty) {
                exchange.getResponseBody().write(reply.body());
            }
        }
    }

    private Reply route(HttpExchange exchange) throws IOException, Manager.Refused {
        String path = exchange.getRequestURI().getPath();
        boolean post = exchange.getRequestMethod().equals("POST");
        boolean get = exchange.getRequestMethod().equals("GET") || exchange.getRequestMethod().equals("HEAD");
        if (path.equals("/mcp")) {
            return post ? mcp(exchange) : problem(405, "Send MCP messages with POST.");
        }
        if (path.startsWith("/api/")) {
            return api(exchange, path.substring(5), post);
        }
        if (path.equals("/oauth/authorize")) {
            return authorize(exchange, post);
        }
        if (post && path.equals("/oauth/register")) {
            return register(exchange);
        }
        if (post && path.equals("/oauth/token")) {
            return token(exchange);
        }
        if (get && path.startsWith("/.well-known/oauth-protected-resource")) {
            return json(200, Json.object("resource", base(exchange) + "/mcp", "authorization_servers",
                    Json.array(List.of(base(exchange))), "bearer_methods_supported", Json.array(List.of("header")),
                    "resource_name", "Pluginarr"));
        }
        if (get && path.equals("/.well-known/oauth-authorization-server")) {
            String base = base(exchange);
            return json(200, Json.object("issuer", base, "authorization_endpoint", base + "/oauth/authorize",
                    "token_endpoint", base + "/oauth/token", "registration_endpoint", base + "/oauth/register",
                    "response_types_supported", Json.array(List.of("code")),
                    "grant_types_supported", Json.array(List.of("authorization_code", "refresh_token")),
                    "code_challenge_methods_supported", Json.array(List.of("S256")),
                    "token_endpoint_auth_methods_supported", Json.array(List.of("none")),
                    "authorization_response_iss_parameter_supported", true));
        }
        String file = FILES.get(path);
        if (get && file != null) {
            try (InputStream in = WebServer.class.getResourceAsStream("/web/" + file)) {
                return new Reply(200, TYPES.get(file.substring(file.indexOf('.') + 1)), in.readAllBytes());
            }
        }
        return problem(404, "There is nothing here.");
    }

    // The web page's own API

    private Reply api(HttpExchange exchange, String action, boolean post) throws IOException, Manager.Refused {
        // Another site can neither add this header nor read the answers, so it cannot act for a signed-in person.
        if (post && exchange.getRequestHeaders().getFirst("X-Pluginarr") == null) {
            return problem(403, "The request did not come from the Pluginarr page.");
        }
        if (post && action.equals("upload")) {
            return upload(exchange);
        }
        JsonElement body = post ? JsonParser.parseString(read(exchange)) : new JsonObject();
        if (post && action.equals("login")) {
            Sign sign = sign(exchange, Json.text(body, "password"));
            if (sign != Sign.RIGHT) {
                return sign == Sign.WRONG ? problem(401, "wrong_password") : problem(429, "too_many");
            }
            setCookie(exchange, auth.issue(Auth.Kind.SESSION, "web", SESSION), SESSION);
            return json(200, new JsonObject());
        }
        String session = cookie(exchange);
        if (!auth.valid(session, Auth.Kind.SESSION)) {
            return problem(401, "signed_out");
        }
        if (!post) {
            return switch (action) {
                case "overview" -> overview(exchange);
                case "upgrade" -> json(200, manager.upgrade(
                        query(exchange, "minecraft"), true));
                case "changes" -> json(200, manager.changes(query(exchange, "name")));
                case "search" -> {
                    String page = query(exchange, "page");
                    yield json(200, manager.search(query(exchange, "text"), query(exchange, "category"), query(exchange, "order"),
                            query(exchange, "any").equals("1"), page.matches("\\d{1,4}") ? Integer.parseInt(page) : 0));
                }
                case "builds" -> json(200, manager.builds(query(exchange, "minecraft")));
                case "forks" -> json(200, manager.forks(query(exchange, "name")));
                case "about" -> json(200, manager.about(query(exchange, "source")));
                case "errors" -> json(200, manager.errors(query(exchange, "name")));
                default -> problem(404, "There is nothing here.");
            };
        }
        String name = Json.text(body, "name");
        JsonObject extra = new JsonObject();
        switch (action) {
            case "logout" -> {
                auth.end(session);
                setCookie(exchange, "", Duration.ZERO);
                return json(200, extra);
            }
            case "password" -> {
                String next = Json.text(body, "password");
                if (!Auth.acceptable(next)) {
                    return problem(400, "password_length");
                }
                Sign sign = sign(exchange, Json.text(body, "current"));
                if (sign != Sign.RIGHT) {
                    return sign == Sign.WRONG ? problem(400, "wrong_current") : problem(429, "too_many");
                }
                auth.setPassword(next);
                setCookie(exchange, auth.issue(Auth.Kind.SESSION, "web", SESSION), SESSION);
            }
            case "check" -> manager.checkSoon();
            case "update" -> {
                List<String> names = Json.strings(body, "names");
                extra.add("results", manager.update(Json.flag(body, "all") ? null : names));
            }
            case "install" -> extra.add("result", manager.install(Json.text(body, "source")));
            case "server" -> {
                String build = Json.text(body, "build");
                manager.chooseServer(Json.text(body, "minecraft"), build == null || build.isEmpty() ? null : Integer.valueOf(build));
            }
            case "cancel" -> manager.cancel(name);
            case "rollback" -> manager.rollback(name, Json.text(body, "backup"));
            case "policy" -> manager.policy(name, Json.text(body, "policy"));
            case "channel" -> manager.channel(name, Json.text(body, "channel"), Json.flag(body, "every_plugin"));
            case "server-channel" -> manager.serverChannel(Json.text(body, "channel"));
            case "fork" -> manager.follow(name, Json.text(body, "source"));
            case "source" -> manager.source(name, Json.text(body, "source"));
            case "key" -> extra.addProperty("key", auth.issue(Auth.Kind.KEY, "key", null));
            case "github-token" -> manager.githubToken(Json.text(body, "token"));
            case "restart" -> manager.restart();
            case "allow-restart" -> manager.allowRestart(Json.flag(body, "allowed"));
            default -> {
                return problem(404, "There is nothing here.");
            }
        }
        JsonObject answer = overviewJson(exchange);
        extra.entrySet().forEach(entry -> answer.add(entry.getKey(), entry.getValue()));
        return json(200, answer);
    }

    /** The file is the whole request, so it goes straight to the disk. */
    private Reply upload(HttpExchange exchange) throws IOException, Manager.Refused {
        if (!auth.valid(cookie(exchange), Auth.Kind.SESSION)) {
            return problem(401, "signed_out");
        }
        String length = exchange.getRequestHeaders().getFirst("Content-Length");
        if (length != null && Long.parseLong(length) > Manager.MOST_UPLOAD) {
            return problem(413, Manager.TOO_LARGE);
        }
        JsonObject result = manager.upload(exchange.getRequestBody());
        JsonObject answer = overviewJson(exchange);
        answer.add("result", result);
        return json(200, answer);
    }

    private static String query(HttpExchange exchange, String name) {
        return form(exchange.getRequestURI().getRawQuery()).getOrDefault(name, "");
    }

    private enum Sign { RIGHT, WRONG, TOO_MANY }

    private Sign sign(HttpExchange exchange, String password) {
        String address = address(exchange);
        if (!attempts.start(address)) {
            return Sign.TOO_MANY;
        }
        if (!auth.checkPassword(password)) {
            return Sign.WRONG;
        }
        attempts.succeeded(address);
        return Sign.RIGHT;
    }

    /**
     * Who is asking. Behind a proxy this is what the proxy says, which can be made up when there is none;
     * the limit for all addresses together covers that.
     */
    private static String address(HttpExchange exchange) {
        String address = exchange.getRequestHeaders().getFirst("CF-Connecting-IP");
        String forwarded = exchange.getRequestHeaders().getFirst("X-Forwarded-For");
        if (address == null && forwarded != null) {
            address = forwarded.substring(forwarded.lastIndexOf(',') + 1).trim();
        }
        if (address == null) {
            address = exchange.getRemoteAddress().getAddress().getHostAddress();
        }
        // One IPv6 customer has a whole /64 network of addresses.
        String[] groups = address.split(":");
        return groups.length > 4 && !address.contains("::") ? String.join(":", List.of(groups).subList(0, 4)) : address;
    }

    private Reply overview(HttpExchange exchange) throws IOException {
        return json(200, overviewJson(exchange));
    }

    private JsonObject overviewJson(HttpExchange exchange) throws IOException {
        JsonObject overview = manager.overview();
        overview.addProperty("mcp_address", base(exchange) + "/mcp");
        overview.addProperty("has_key", auth.hasKey());
        return overview;
    }

    // MCP

    private Reply mcp(HttpExchange exchange) throws IOException {
        String base = base(exchange);
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        if (origin != null && !origin.equals(base) && redirects.stream().noneMatch(url -> url.startsWith(origin + "/"))) {
            return problem(403, "Requests from this site are not accepted.");
        }
        String authorization = exchange.getRequestHeaders().getFirst("Authorization");
        String token = authorization != null && authorization.regionMatches(true, 0, "Bearer ", 0, 7)
                ? authorization.substring(7).trim() : null;
        if (!auth.valid(token, Auth.Kind.ACCESS, Auth.Kind.KEY)) {
            exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer resource_metadata=\"" + base
                    + "/.well-known/oauth-protected-resource/mcp\"" + (token == null ? "" : ", error=\"invalid_token\""));
            return problem(401, "Sign in first.");
        }
        Mcp.Answer answer = mcp.handle(read(exchange), exchange.getRequestHeaders()::getFirst);
        return answer.body() == null ? new Reply(answer.status(), null, new byte[0]) : json(answer.status(), answer.body());
    }

    // OAuth. A client's id is its list of return addresses, so nothing has to be stored to register one.

    private Reply register(HttpExchange exchange) throws IOException {
        JsonElement body = JsonParser.parseString(read(exchange));
        List<String> addresses = Json.strings(body, "redirect_uris");
        if (addresses.isEmpty() || addresses.size() > 5 || !addresses.stream().allMatch(this::allowed)) {
            return json(400, Json.object("error", "invalid_redirect_uri", "error_description",
                    "Add the address to web.mcp-redirects in config.yml to allow this client."));
        }
        JsonArray list = Json.array(addresses);
        String id = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(list.toString().getBytes(StandardCharsets.UTF_8));
        return json(201, Json.object("client_id", id, "redirect_uris", list, "token_endpoint_auth_method", "none",
                "grant_types", Json.array(List.of("authorization_code", "refresh_token")),
                "response_types", Json.array(List.of("code"))));
    }

    private boolean allowed(String redirect) {
        return redirects.contains(redirect) || LOOPBACK.matcher(redirect).matches();
    }

    private boolean registered(String client, String redirect) {
        if (client == null || redirect == null || !allowed(redirect)) {
            return false;
        }
        String wanted = withoutPort(redirect);
        String list = new String(Base64.getUrlDecoder().decode(client), StandardCharsets.UTF_8);
        return Json.strings(JsonParser.parseString(list)).stream().anyMatch(own -> withoutPort(own).equals(wanted));
    }

    /** Programs on the person's own computer listen on a different port each time. */
    private static String withoutPort(String address) {
        return LOOPBACK.matcher(address).matches() ? address.replaceFirst("^(http://[^/:]+):\\d+", "$1") : address;
    }

    private Reply authorize(HttpExchange exchange, boolean post) throws IOException {
        Map<String, String> query = form(post ? read(exchange) : exchange.getRequestURI().getRawQuery());
        String client = query.get("client_id");
        String redirect = query.get("redirect_uri");
        if (!registered(client, redirect)) {
            return page(exchange, 400, "'self'", words(exchange, "<h1>This link is not valid</h1><p>Start again from the app.</p>",
                    "<h1>Esta ligação não é válida</h1><p>Começa outra vez na aplicação.</p>"));
        }
        String challenge = query.get("code_challenge");
        if (!"code".equals(query.get("response_type")) || !"S256".equals(query.get("code_challenge_method"))
                || challenge == null || challenge.length() != 43) {
            return page(exchange, 400, "'self'", words(exchange, "<h1>This app is not supported</h1><p>It must use PKCE with S256.</p>",
                    "<h1>Esta aplicação não é suportada</h1><p>Tem de usar PKCE com S256.</p>"));
        }
        URI target = URI.create(redirect);
        String origin = target.getScheme() + "://" + target.getAuthority();
        Sign sign = null;
        if (post) {
            sign = sign(exchange, query.get("password"));
            if (sign == Sign.RIGHT) {
                String state = query.get("state");
                String location = redirect + (redirect.contains("?") ? "&" : "?") + "code="
                        + auth.code(client, redirect, challenge) + "&iss=" + Http.encode(base(exchange))
                        + (state == null ? "" : "&state=" + Http.encode(state));
                exchange.getResponseHeaders().set("Location", location);
                return new Reply(302, null, new byte[0]);
            }
        }
        StringBuilder html = new StringBuilder(words(exchange, "<h1>Connect to Pluginarr</h1><p><strong>", "<h1>Ligar ao Pluginarr</h1><p><strong>"))
                .append(escape(target.getHost())).append(words(exchange, "</strong> will be able to install plugins and updates, and to change the"
                        + " version of this server.</p>", "</strong> vai poder instalar plugins e atualizações, e mudar a"
                        + " versão deste servidor.</p>"));
        if (LOOPBACK.matcher(redirect).matches()) {
            html.append(words(exchange, "<p>This is a program on your own computer. Continue only if you started it.</p>",
                    "<p>É um programa no teu próprio computador. Continua só se foste tu que o abriste.</p>"));
        }
        html.append("<form method=\"post\" action=\"/oauth/authorize\">");
        for (String field : List.of("client_id", "redirect_uri", "response_type", "code_challenge",
                "code_challenge_method", "state")) {
            if (query.get(field) != null) {
                html.append("<input type=\"hidden\" name=\"").append(field).append("\" value=\"")
                        .append(escape(query.get(field))).append("\">");
            }
        }
        html.append("<label for=\"password\">" + words(exchange, "Password", "Palavra-passe") + "</label><input id=\"password\" name=\"password\" type=\"password\"")
                .append(" autocomplete=\"current-password\" required autofocus>")
                .append(sign == null ? "" : "<p class=\"wrong\" role=\"alert\">" + (sign == Sign.WRONG
                        ? words(exchange, "That password is not right.", "A palavra-passe não está certa.")
                        : words(exchange, "Too many tries. Wait 15 minutes.", "Demasiadas tentativas. Espera 15 minutos.")) + "</p>")
                .append("<button class=\"main\">" + words(exchange, "Connect", "Ligar") + "</button></form>");
        // The browser also applies this rule to the address the form sends people on to.
        return page(exchange, sign == null ? 200 : sign == Sign.WRONG ? 401 : 429, "'self' " + origin, html.toString());
    }

    /** These pages come before the web page's own language setting, so they follow the browser. */
    private static String words(HttpExchange exchange, String english, String portuguese) {
        String languages = exchange.getRequestHeaders().getFirst("Accept-Language");
        return languages != null && languages.toLowerCase(Locale.ROOT).startsWith("pt") ? portuguese : english;
    }

    private Reply page(HttpExchange exchange, int status, String formTargets, String html) {
        exchange.getResponseHeaders().set("Content-Security-Policy",
                "default-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action " + formTargets);
        return new Reply(status, TYPES.get("html"), ("<!doctype html><html lang=\"" + words(exchange, "en", "pt") + "\"><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Pluginarr</title>"
                + "<link rel=\"icon\" href=\"/icon.svg\"><link rel=\"stylesheet\" href=\"/style.css\">"
                + "<script src=\"/theme.js\"></script>"
                + "<main class=\"gate\">" + html + "</main></html>").getBytes(StandardCharsets.UTF_8));
    }

    private Reply token(HttpExchange exchange) throws IOException {
        Map<String, String> form = form(read(exchange));
        String client = form.get("client_id");
        String label = client == null ? null : Auth.challenge(client);
        boolean granted = switch (String.valueOf(form.get("grant_type"))) {
            case "authorization_code" ->
                    auth.redeem(form.get("code"), client, form.get("redirect_uri"), form.get("code_verifier"));
            case "refresh_token" -> label != null && auth.renew(form.get("refresh_token"), label);
            default -> false;
        };
        if (!granted) {
            return json(400, Json.object("error", "invalid_grant"));
        }
        return json(200, Json.object("access_token", auth.issue(Auth.Kind.ACCESS, label, ACCESS),
                "token_type", "Bearer", "expires_in", ACCESS.toSeconds(),
                "refresh_token", auth.issue(Auth.Kind.REFRESH, label, REFRESH)));
    }

    // Small helpers

    /** The address people use, taken from the request when it is not set. */
    private String base(HttpExchange exchange) {
        if (!publicUrl.isEmpty()) {
            return publicUrl;
        }
        String host = exchange.getRequestHeaders().getFirst("Host");
        return (secure(exchange) ? "https://" : "http://")
                + (host != null && HOST.matcher(host).matches() ? host : "localhost:" + port());
    }

    /** Set by the reverse proxy or tunnel when the person's side of the connection is encrypted. */
    private static boolean secure(HttpExchange exchange) {
        return "https".equals(exchange.getRequestHeaders().getFirst("X-Forwarded-Proto"));
    }

    private void setCookie(HttpExchange exchange, String value, Duration life) {
        exchange.getResponseHeaders().add("Set-Cookie", COOKIE + "=" + value + "; Path=/; HttpOnly; SameSite=Strict"
                + "; Max-Age=" + life.toSeconds() + (secure(exchange) ? "; Secure" : ""));
    }

    private static String cookie(HttpExchange exchange) {
        for (String header : exchange.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String part : header.split(";")) {
                if (part.trim().startsWith(COOKIE + "=")) {
                    return part.trim().substring(COOKIE.length() + 1);
                }
            }
        }
        return null;
    }

    private static String read(HttpExchange exchange) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MOST_BODY + 1);
        if (body.length > MOST_BODY) {
            throw new IllegalArgumentException("too large");
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    private static Map<String, String> form(String text) {
        Map<String, String> values = new HashMap<>();
        for (String pair : text == null ? new String[0] : text.split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0) {
                values.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
            }
        }
        return values;
    }

    private static String escape(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static Reply json(int status, JsonObject body) {
        return new Reply(status, "application/json", body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Reply problem(int status, String message) {
        return json(status, Json.object("problem", message));
    }
}
