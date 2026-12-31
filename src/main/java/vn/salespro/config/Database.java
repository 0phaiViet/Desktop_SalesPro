package vn.salespro.config;

import java.sql.*;

public final class Database {

  private Database() {}

  private static String env(String key, String fallback) {
    String value = System.getenv(key);
    return value == null || value.isBlank() ? fallback : value;
  }

  public static Connection getConnection() throws SQLException {

    return DriverManager.getConnection(
        env(
            "SALESPRO_DB_URL",
            "jdbc:mysql://localhost:3306/salespro?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh"),
        env("SALESPRO_DB_USER", "root"),
        env("SALESPRO_DB_PASSWORD", ""));
  }

  public static void ping() throws SQLException {
    try (Connection c = getConnection();
        Statement s = c.createStatement()) {
      s.execute("SELECT 1");
    }
  }
}
