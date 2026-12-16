import java.sql.*;

// Uses the project's PostgreSQL JDBC driver; no psql or system database installation required.
class DatabaseSetup {
    public static void main(String[] args) throws Exception {
        String password = System.getenv("DB_PASSWORD");
        if (password == null || !password.matches("[a-f0-9]{64}")) {
            throw new IllegalStateException("Invalid generated local database credential.");
        }
        try (Connection connection = DriverManager.getConnection("jdbc:postgresql://127.0.0.1:55432/postgres",
                "postgres", System.getenv("POSTGRES_ADMIN_PASSWORD")); Statement sql = connection.createStatement()) {
            try (ResultSet roles = sql.executeQuery("SELECT 1 FROM pg_roles WHERE rolname='northstar_app'")) {
                if (!roles.next()) {
                    try (Statement create = connection.createStatement()) {
                        create.execute("CREATE ROLE northstar_app LOGIN PASSWORD '" + password + "'");
                    }
                }
            }
            for (String database : new String[]{"northstar", "northstar_test"}) {
                try (ResultSet databases = sql.executeQuery("SELECT 1 FROM pg_database WHERE datname='" + database + "'")) {
                    if (!databases.next()) {
                        try (Statement create = connection.createStatement()) {
                            create.execute("CREATE DATABASE " + database + " OWNER northstar_app");
                        }
                    }
                }
            }
        }
    }
}
