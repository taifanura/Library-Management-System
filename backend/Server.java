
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
import java.sql.ResultSet;
import java.sql.PreparedStatement;
import java.sql.Connection;
import java.util.HashMap;
import java.util.Map;

public class Server {

    private static final String COOKIE_NAME = "SESSIONID";

    private static final Path FRONTEND =
            Paths.get("frontend").toAbsolutePath().normalize();

    public static void main(String[] args) throws Exception {

        String portValue = System.getenv("PORT");
        int port = (portValue == null || portValue.isBlank())
                ? 8080
                : Integer.parseInt(portValue);

        HttpServer server = HttpServer.create(
                new InetSocketAddress("0.0.0.0", port), 0
        );

        server.createContext("/api/login", Server::adminLogin);
        server.createContext("/api/user/login", Server::userLogin);
        server.createContext("/api/signup", Server::signup);
        server.createContext("/api/member/catalogue", Server::memberCatalogue);
        server.createContext("/api/libraries", Server::libraryDirectory);
        server.createContext("/api/admin/books", Server::adminBooks);
        server.createContext("/api/admin/inventory-summary", Server::adminInventorySummary);
        server.createContext("/api/logout", Server::logout);
        server.createContext("/api/me", Server::checkLogin);
        server.createContext("/", Server::serveFrontend);

        server.setExecutor(null);
        server.start();

        System.out.println("Library Management Server Started!");
        System.out.println("Open: http://localhost:8080/");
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

            String password = data.get("password");
            String username = data.get("username");
            String fullName = data.get("fullName");
            String email = data.get("email");

            if (password == null || username == null
                    || fullName == null || email == null
                    || password.isEmpty()
                    || username.isBlank()
                    || fullName.isBlank() || email.isBlank()) {

                sendJson(exchange, 400,
                        "{\"message\":\"All fields are required\"}");
                return;
            }

            username = username.trim();
            fullName = fullName.trim();
            email = email.trim().toLowerCase();

            if (!username.matches("^[A-Za-z][A-Za-z0-9_]{2,29}$")) {
                sendJson(exchange, 400,
                        "{\"message\":\"Username must be 3-30 characters, start with a letter, and contain only letters, numbers or underscores\"}");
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
                        "{\"message\":\"Username already taken. Please choose another username.\"}");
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
                            + "\"username\":\"" + jsonEscape(username) + "\","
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

    // MEMBER CATALOGUE API

    private static void memberCatalogue(HttpExchange exchange)
            throws IOException {

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405,
                    "{\"error\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        if (token == null || !SessionManager.hasRole(token, "USER")) {
            sendJson(exchange, 401,
                    "{\"error\":\"User login required\"}");
            return;
        }

        String sql =
            "SELECT l.library_id, l.library_name, l.library_type, l.area, l.address, " +
            "l.contact_number, b.book_id, b.title, b.author, b.isbn, " +
            "b.book_code, b.category, b.language, b.edition, b.publisher, " +
            "li.total_copies, li.available_copies, li.book_price " +
            "FROM libraries l " +
            "LEFT JOIN library_inventory li ON l.library_id = li.library_id " +
            "LEFT JOIN books b ON li.book_id = b.book_id " +
            "ORDER BY l.library_name, b.title";

        StringBuilder json = new StringBuilder();
        json.append("{\"items\":[");

        try (
            Connection connection = DBConnection.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()
        ) {
            boolean first = true;

            while (rs.next()) {

                if (!first) {
                    json.append(",");
                }
                first = false;

                int bookId = rs.getInt("book_id");
                boolean hasBook = !rs.wasNull();

                json.append("{");

                json.append("\"libraryId\":").append(rs.getInt("library_id")).append(",");
                json.append("\"libraryName\":").append(jsonValue(rs.getString("library_name"))).append(",");
                json.append("\"libraryType\":").append(jsonValue(rs.getString("library_type"))).append(",");
                json.append("\"area\":").append(jsonValue(rs.getString("area"))).append(",");
                json.append("\"address\":").append(jsonValue(rs.getString("address"))).append(",");
                json.append("\"contact\":").append(jsonValue(rs.getString("contact_number"))).append(",");

                if (hasBook) {
                    json.append("\"bookId\":").append(bookId).append(",");
                    json.append("\"title\":").append(jsonValue(rs.getString("title"))).append(",");
                    json.append("\"author\":").append(jsonValue(rs.getString("author"))).append(",");
                    json.append("\"isbn\":").append(jsonValue(rs.getString("isbn"))).append(",");
                    json.append("\"bookCode\":").append(jsonValue(rs.getString("book_code"))).append(",");
                    json.append("\"category\":").append(jsonValue(rs.getString("category"))).append(",");
                    json.append("\"language\":").append(jsonValue(rs.getString("language"))).append(",");
                    json.append("\"edition\":").append(jsonValue(rs.getString("edition"))).append(",");
                    json.append("\"publisher\":").append(jsonValue(rs.getString("publisher"))).append(",");
                    json.append("\"totalCopies\":").append(rs.getInt("total_copies")).append(",");
                    json.append("\"availableCopies\":").append(rs.getInt("available_copies")).append(",");

                    java.math.BigDecimal price = rs.getBigDecimal("book_price");
                    json.append("\"bookPrice\":");
                    json.append(price == null ? "null" : price.toPlainString());

                } else {
                    json.append("\"bookId\":null,");
                    json.append("\"title\":null,");
                    json.append("\"author\":null,");
                    json.append("\"isbn\":null,");
                    json.append("\"bookCode\":null,");
                    json.append("\"category\":null,");
                    json.append("\"language\":null,");
                    json.append("\"edition\":null,");
                    json.append("\"publisher\":null,");
                    json.append("\"totalCopies\":0,");
                    json.append("\"availableCopies\":0,");
                    json.append("\"bookPrice\":null");
                }

                json.append("}");
            }

            json.append("]}");
            sendJson(exchange, 200, json.toString());

        } catch (SQLException e) {
            e.printStackTrace();
            sendJson(exchange, 500,
                    "{\"error\":\"Unable to load library catalogue\"}");
        }
    }


    // ADMIN INVENTORY SUMMARY API

    private static void adminInventorySummary(HttpExchange exchange)
            throws IOException {

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405,
                    "{\"error\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        if (!SessionManager.hasRole(token, "ADMIN")) {
            sendJson(exchange, 401,
                    "{\"error\":\"Admin login required\"}");
            return;
        }

        String sql =
                "SELECT " +
                "COALESCE(SUM(total_copies), 0) AS total_copies, " +
                "COALESCE(SUM(available_copies), 0) AS available_copies, " +
                "COALESCE(SUM(total_copies - available_copies), 0) AS unavailable_copies, " +
                "COUNT(*) AS inventory_records " +
                "FROM library_inventory";

        try (
            Connection connection = DBConnection.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()
        ) {
            if (rs.next()) {
                String json =
                        "{\"totalCopies\":" + rs.getInt("total_copies") +
                        ",\"availableCopies\":" + rs.getInt("available_copies") +
                        ",\"unavailableCopies\":" + rs.getInt("unavailable_copies") +
                        ",\"inventoryRecords\":" + rs.getInt("inventory_records") +
                        "}";

                sendJson(exchange, 200, json);
            }

        } catch (SQLException e) {
            e.printStackTrace();
            sendJson(exchange, 500,
                    "{\"error\":\"Unable to load inventory summary\"}");
        }
    }
    // ADMIN BOOK CATALOGUE API

    private static void adminBooks(HttpExchange exchange)
            throws IOException {

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405,
                    "{\"error\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        if (!SessionManager.hasRole(token, "ADMIN")) {
            sendJson(exchange, 401,
                    "{\"error\":\"Admin login required\"}");
            return;
        }

        String sql =
                "SELECT b.book_id, b.book_code, b.title, b.author, " +
                "b.category, b.language, " +
                "COALESCE(GROUP_CONCAT(DISTINCT l.library_name " +
                "ORDER BY l.library_name SEPARATOR ', '), 'Not assigned') AS libraries, " +
                "COALESCE(SUM(li.total_copies), 0) AS total_copies, " +
                "COALESCE(SUM(li.available_copies), 0) AS available_copies " +
                "FROM books b " +
                "LEFT JOIN library_inventory li ON b.book_id = li.book_id " +
                "LEFT JOIN libraries l ON li.library_id = l.library_id " +
                "GROUP BY b.book_id, b.book_code, b.title, b.author, " +
                "b.category, b.language " +
                "ORDER BY b.title";

        StringBuilder json = new StringBuilder();
        json.append("{\"books\":[");

        try (
            Connection connection = DBConnection.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()
        ) {
            boolean first = true;

            while (rs.next()) {
                if (!first) {
                    json.append(",");
                }
                first = false;

                json.append("{");
                json.append("\"bookId\":").append(rs.getInt("book_id")).append(",");
                json.append("\"bookCode\":").append(jsonValue(rs.getString("book_code"))).append(",");
                json.append("\"title\":").append(jsonValue(rs.getString("title"))).append(",");
                json.append("\"author\":").append(jsonValue(rs.getString("author"))).append(",");
                json.append("\"category\":").append(jsonValue(rs.getString("category"))).append(",");
                json.append("\"language\":").append(jsonValue(rs.getString("language"))).append(",");
                json.append("\"libraries\":").append(jsonValue(rs.getString("libraries"))).append(",");
                json.append("\"totalCopies\":").append(rs.getInt("total_copies")).append(",");
                json.append("\"availableCopies\":").append(rs.getInt("available_copies"));
                json.append("}");
            }

            json.append("]}");
            sendJson(exchange, 200, json.toString());

        } catch (SQLException e) {
            e.printStackTrace();
            sendJson(exchange, 500,
                    "{\"error\":\"Unable to load book catalogue\"}");
        }
    }
    // LIBRARY DIRECTORY API
    // Accessible to authenticated ADMIN and USER accounts.

    private static void libraryDirectory(HttpExchange exchange)
            throws IOException {

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendJson(exchange, 405,
                    "{\"error\":\"Method not allowed\"}");
            return;
        }

        String token = getCookie(exchange, COOKIE_NAME);

        boolean isAdmin = SessionManager.hasRole(token, "ADMIN");
        boolean isUser = SessionManager.hasRole(token, "USER");

        if (!isAdmin && !isUser) {
            sendJson(exchange, 401,
                    "{\"error\":\"Login required\"}");
            return;
        }

        String sql =
                "SELECT library_id, library_name, library_type, area, " +
                "address, contact_number, email, description " +
                "FROM libraries ORDER BY area, library_name";

        StringBuilder json = new StringBuilder();
        json.append("{\"libraries\":[");

        try (
            Connection connection = DBConnection.getConnection();
            PreparedStatement statement = connection.prepareStatement(sql);
            ResultSet rs = statement.executeQuery()
        ) {

            boolean first = true;

            while (rs.next()) {

                if (!first) {
                    json.append(",");
                }
                first = false;

                json.append("{");

                json.append("\"libraryId\":")
                        .append(rs.getInt("library_id")).append(",");

                json.append("\"libraryName\":")
                        .append(jsonValue(rs.getString("library_name"))).append(",");

                json.append("\"libraryType\":")
                        .append(jsonValue(rs.getString("library_type"))).append(",");

                json.append("\"area\":")
                        .append(jsonValue(rs.getString("area"))).append(",");

                json.append("\"address\":")
                        .append(jsonValue(rs.getString("address"))).append(",");

                json.append("\"contact\":")
                        .append(jsonValue(rs.getString("contact_number"))).append(",");

                json.append("\"email\":")
                        .append(jsonValue(rs.getString("email"))).append(",");

                json.append("\"description\":")
                        .append(jsonValue(rs.getString("description")));

                json.append("}");
            }

            json.append("]}");

            sendJson(exchange, 200, json.toString());

        } catch (SQLException e) {
            e.printStackTrace();

            sendJson(exchange, 500,
                    "{\"error\":\"Unable to load library directory\"}");
        }
    }

    private static String jsonValue(String value) {

        if (value == null) {
            return "null";
        }

        return "\"" + jsonEscape(value) + "\"";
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
            requestPath = "/welcome.html";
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

