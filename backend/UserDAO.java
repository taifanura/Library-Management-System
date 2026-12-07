

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UserDAO {

    public String getPasswordHash(String username)
            throws SQLException {

        String sql = "SELECT password_hash FROM users WHERE username = ?";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);

            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    return result.getString("password_hash");
                }
            }
        }

        return null;
    }

    public boolean usernameExists(String username)
            throws SQLException {

        String sql = "SELECT user_id FROM users WHERE username = ?";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public boolean emailExists(String email)
            throws SQLException {

        String sql = "SELECT user_id FROM users WHERE email = ?";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, email);

            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    public String generateUsername() throws SQLException {

        String sql = "SELECT MAX(user_id) AS last_id FROM users";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {

            int nextId = 1001;

            if (result.next()) {
                nextId = Math.max(1001, result.getInt("last_id") + 1001);
            }

            String username;

            do {
                username = "member" + nextId;
                nextId++;
            } while (usernameExists(username));

            return username;
        }
    }

    public void createUser(String username, String passwordHash,
                           String fullName, String email)
            throws SQLException {

        String sql = "INSERT INTO users "
                + "(username, password_hash, full_name, email) "
                + "VALUES (?, ?, ?, ?)";

        try (Connection connection = DBConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, username);
            statement.setString(2, passwordHash);
            statement.setString(3, fullName);
            statement.setString(4, email);

            statement.executeUpdate();
        }
    }
}
