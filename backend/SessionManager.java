import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    private static final long SESSION_TIMEOUT = 30 * 60 * 1000;

    private static final ConcurrentHashMap<String, UserSession> sessions =
            new ConcurrentHashMap<>();

    private static class UserSession {

        String username;
        String role;
        long lastAccess;

        UserSession(String username, String role) {
            this.username = username;
            this.role = role;
            this.lastAccess = System.currentTimeMillis();
        }
    }

    public static String createSession(String username, String role) {

        if (!"ADMIN".equals(role) && !"USER".equals(role)) {
            throw new IllegalArgumentException("Invalid user role!");
        }

        byte[] randomBytes = new byte[32];
        new SecureRandom().nextBytes(randomBytes);

        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        sessions.put(token, new UserSession(username, role));

        return token;
    }

    public static boolean isValid(String token) {

        if (token == null) {
            return false;
        }

        UserSession session = sessions.get(token);

        if (session == null) {
            return false;
        }

        long now = System.currentTimeMillis();

        if (now - session.lastAccess > SESSION_TIMEOUT) {
            sessions.remove(token, session);
            return false;
        }

        session.lastAccess = now;
        return true;
    }

    public static void logout(String token) {

        if (token != null) {
            sessions.remove(token);
        }
    }

    public static String getUsername(String token) {

        if (!isValid(token)) {
            return null;
        }

        return sessions.get(token).username;
    }

    public static String getRole(String token) {

        if (!isValid(token)) {
            return null;
        }

        return sessions.get(token).role;
    }

    public static boolean hasRole(String token, String requiredRole) {

        String role = getRole(token);

        return role != null && role.equals(requiredRole);
    }
}