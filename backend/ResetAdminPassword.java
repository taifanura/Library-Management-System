import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.Scanner;

public class ResetAdminPassword {

    public static void main(String[] args) {

        Scanner scanner = new Scanner(System.in);

        try {
            System.out.println("===== RESET ADMIN PASSWORD =====");

            System.out.print("Enter admin username: ");
            String username = scanner.nextLine().trim();

            System.out.print("Enter new password: ");
            String newPassword = scanner.nextLine();

            if (username.isEmpty() || newPassword.length() < 8) {
                System.out.println(
                    "Username is required and password must be at least 8 characters."
                );
                return;
            }

            String hashedPassword =
                    PasswordUtil.hashPassword(newPassword);

            String sql =
                    "UPDATE admin SET password_hash = ? WHERE username = ?";

            try (Connection connection = DBConnection.getConnection();
                 PreparedStatement statement =
                         connection.prepareStatement(sql)) {

                statement.setString(1, hashedPassword);
                statement.setString(2, username);

                int updated = statement.executeUpdate();

                if (updated > 0) {
                    System.out.println(
                        "Admin password updated successfully!"
                    );
                } else {
                    System.out.println("Admin username not found!");
                }
            }

        } catch (Exception e) {
            System.out.println("Password reset failed!");
            System.out.println(e.getMessage());
        }
    }
}