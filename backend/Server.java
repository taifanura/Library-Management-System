import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public class Server {

    private static final String COOKIE_NAME = "SESSIONID";

    private static final Path FRONTEND =
            Paths.get("frontend").toAbsolutePath().normalize();

    public static void main(String[] args) throws Exception {

        HttpServer server = HttpServer.create(
                new InetSocketAddress("localhost", 8080), 0
        );

        server.createContext("/api/login", Server::adminLogin);
        server.createContext("/api/user/login", Server::userLogin);
        server.createContext("/api/signup", Server::signup);
        server.createContext("/api/logout", Server::logout);
        server.createContext("/api/me", Server::checkLogin);
        server.createContext("/", Server::serveFrontend);

        server.setExecutor(null);
        server.start();

        System.out.println("Library Management Server Started!");
        System.out.println("Open: http://localhost:8080/login.html");
    }

    // ADMIN LOGIN

    private static void adminLogin(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            sendJson(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        try {
            Map<String, String> data =
                    parseForm(readRequestBody(exchange));

            String username = data.get("username");
            String password = data.get("password");

            if (username == null || password == null
                    || username.isBlank() || password.isEmpty()) {

                sendJson(exchange, 400,
                        "{\"message\":\"Username and password are required\"}");
                return;
            }

            username = username.trim();

            AdminDAO adminDAO = new AdminDAO();

            String storedHash =
                    adminDAO.getPasswordHash(username);

            if (storedHash == null
                    || !PasswordUtil.verifyPassword(
                            password, storedHash)) {

                sendJson(exchange, 401,
                        "{\"message\":\"Invalid admin username or password\"}");
                return;
            }

            String token =
                    SessionManager.createSession(username, "ADMIN");

            setSessionCookie(exchange, token);

            sendJson(exchange, 200,
                    "{\"success\":true,\"role\":\"ADMIN\","
                            + "\"message\":\"Admin login successful\"}");

        } catch (SQLException e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"Database connection error\"}");

        } catch (Exception e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"Admin login failed\"}");
        }
    }

    // USER LOGIN

    private static void userLogin(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            sendJson(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        try {
            Map<String, String> data =
                    parseForm(readRequestBody(exchange));

            String username = data.get("username");
            String password = data.get("password");

            if (username == null || password == null
                    || username.isBlank() || password.isEmpty()) {

                sendJson(exchange, 400,
                        "{\"message\":\"Username and password are required\"}");
                return;
            }

            username = username.trim();

            UserDAO userDAO = new UserDAO();

            String storedHash =
                    userDAO.getPasswordHash(username);

            if (storedHash == null
                    || !PasswordUtil.verifyPassword(
                            password, storedHash)) {

                sendJson(exchange, 401,
                        "{\"message\":\"Invalid username or password\"}");
                return;
            }

            String token =
                    SessionManager.createSession(username, "USER");

            setSessionCookie(exchange, token);

            sendJson(exchange, 200,
                    "{\"success\":true,\"role\":\"USER\","
                            + "\"message\":\"User login successful\"}");

        } catch (SQLException e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"Database connection error\"}");

        } catch (Exception e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"User login failed\"}");
        }
    }

    // USER SIGN UP

    private static void signup(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            sendJson(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        try {
            Map<String, String> data =
                    parseForm(readRequestBody(exchange));

            String username = data.get("username");
            String password = data.get("password");
            String fullName = data.get("fullName");
            String email = data.get("email");

            if (username == null || password == null
                    || fullName == null || email == null
                    || username.isBlank() || password.isEmpty()
                    || fullName.isBlank() || email.isBlank()) {

                sendJson(exchange, 400,
                        "{\"message\":\"All fields are required\"}");
                return;
            }

            username = username.trim();
            fullName = fullName.trim();
            email = email.trim().toLowerCase();

            if (username.length() < 3 || username.length() > 50) {
                sendJson(exchange, 400,
                        "{\"message\":\"Username must be 3 to 50 characters\"}");
                return;
            }

            if (fullName.length() > 100) {
                sendJson(exchange, 400,
                        "{\"message\":\"Full name is too long\"}");
                return;
            }

            if (password.length() < 8) {
                sendJson(exchange, 400,
                        "{\"message\":\"Password must be at least 8 characters\"}");
                return;
            }

            if (email.length() > 100
                    || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

                sendJson(exchange, 400,
                        "{\"message\":\"Enter a valid email address\"}");
                return;
            }

            UserDAO userDAO = new UserDAO();

            if (userDAO.usernameExists(username)) {
                sendJson(exchange, 409,
                        "{\"message\":\"Username already exists\"}");
                return;
            }

            if (userDAO.emailExists(email)) {
                sendJson(exchange, 409,
                        "{\"message\":\"Email already registered\"}");
                return;
            }

            String passwordHash =
                    PasswordUtil.hashPassword(password);

            userDAO.createUser(
                    username,
                    passwordHash,
                    fullName,
                    email
            );

            sendJson(exchange, 201,
                    "{\"success\":true,"
                            + "\"message\":\"Account created successfully\"}");

        } catch (SQLException e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"Database error during registration\"}");

        } catch (Exception e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"message\":\"Registration failed\"}");
        }
    }

    // LOGOUT

    private static void logout(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
            sendJson(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        SessionManager.logout(token);

        exchange.getResponseHeaders().add(
                "Set-Cookie",
                COOKIE_NAME + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0"
        );

        sendJson(exchange, 200,
                "{\"success\":true,\"message\":\"Logged out successfully\"}");
    }

    // CHECK CURRENT SESSION

    private static void checkLogin(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendJson(exchange, 405,
                    "{\"message\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        String username = SessionManager.getUsername(token);
        String role = SessionManager.getRole(token);

        if (username == null || role == null) {
            sendJson(exchange, 401,
                    "{\"authenticated\":false}");
            return;
        }

        String response =
                "{\"authenticated\":true,"
                        + "\"username\":\"" + jsonEscape(username) + "\","
                        + "\"role\":\"" + jsonEscape(role) + "\"}";

        sendJson(exchange, 200, response);
    }

    // SERVE FRONTEND FILES

    private static void serveFrontend(HttpExchange exchange)
            throws IOException {

        if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
            sendText(exchange, 405,
                    "Method not allowed", "text/plain");
            return;
        }

        String requestPath = URLDecoder.decode(
                exchange.getRequestURI().getPath(),
                StandardCharsets.UTF_8
        );

        if (requestPath.equals("/")) {
            requestPath = "/index.html";
        }

        String token = getCookie(exchange, COOKIE_NAME);

        // Admin dashboard: ADMIN only
        if (requestPath.equals("/index.html")) {

            if (!SessionManager.hasRole(token, "ADMIN")) {
                redirect(exchange, "/login.html");
                return;
            }
        }

        // User dashboard: USER only
        if (requestPath.equals("/user-dashboard.html")) {

            if (!SessionManager.hasRole(token, "USER")) {
                redirect(exchange, "/user-login.html");
                return;
            }
        }

        Path file = FRONTEND.resolve(
                requestPath.substring(1)
        ).normalize();

        if (!file.startsWith(FRONTEND)
                || !Files.exists(file)
                || !Files.isRegularFile(file)) {

            sendText(exchange, 404,
                    "File not found", "text/plain");
            return;
        }

        String contentType = getContentType(file);
        byte[] content = Files.readAllBytes(file);

        exchange.getResponseHeaders().set(
                "Content-Type", contentType
        );

        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
    }

    // HELPER METHODS

    private static String readRequestBody(HttpExchange exchange)
            throws IOException {

        return new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8
        );
    }

    private static void setSessionCookie(
            HttpExchange exchange, String token) {

        exchange.getResponseHeaders().add(
                "Set-Cookie",
                COOKIE_NAME + "=" + token
                        + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=1800"
        );
    }

    private static void redirect(
            HttpExchange exchange, String location)
            throws IOException {

        exchange.getResponseHeaders().add("Location", location);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    private static String getContentType(Path file) {

        String name = file.getFileName().toString().toLowerCase();

        if (name.endsWith(".html")) return "text/html; charset=UTF-8";
        if (name.endsWith(".css")) return "text/css; charset=UTF-8";
        if (name.endsWith(".js")) return "application/javascript; charset=UTF-8";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".svg")) return "image/svg+xml";

        return "application/octet-stream";
    }

    private static Map<String, String> parseForm(String body) {

        Map<String, String> data = new HashMap<>();

        for (String pair : body.split("&")) {

            String[] parts = pair.split("=", 2);

            String key = URLDecoder.decode(
                    parts[0], StandardCharsets.UTF_8
            );

            String value = parts.length > 1
                    ? URLDecoder.decode(
                            parts[1], StandardCharsets.UTF_8)
                    : "";

            data.put(key, value);
        }

        return data;
    }

    private static String getCookie(
            HttpExchange exchange, String name) {

        String cookieHeader =
                exchange.getRequestHeaders().getFirst("Cookie");

        if (cookieHeader == null) {
            return null;
        }

        for (String cookie : cookieHeader.split(";")) {

            String[] parts = cookie.trim().split("=", 2);

            if (parts.length == 2 && parts[0].equals(name)) {
                return parts[1];
            }
        }

        return null;
    }

    private static String jsonEscape(String value) {

        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }

    private static void sendJson(
            HttpExchange exchange, int status, String json)
            throws IOException {

        sendText(exchange, status, json,
                "application/json; charset=UTF-8");
    }

    private static void sendText(
            HttpExchange exchange,
            int status,
            String content,
            String contentType) throws IOException {

        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", contentType
        );

        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}