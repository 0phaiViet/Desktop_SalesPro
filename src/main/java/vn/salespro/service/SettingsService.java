package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class SettingsService {

  private static final java.util.Set<String> RESTAURANT_KEYS =
      java.util.Set.of(
          "logo_path",
          "payment_methods",
          "invoice_footer",
          "bank_id",
          "bank_account_number",
          "bank_account_name");

  public record RestaurantProfile(String name, String phone, String address) {}

  public record BankQrConfig(String bankId, String accountNumber, String accountName) {}

  public BigDecimal taxRate(User actor) throws SQLException {

    long tenant = tenant(actor);
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT setting_value FROM app_settings WHERE restaurant_id=? AND setting_key='tax_percent'")) {

      p.setLong(1, tenant);
      try (ResultSet r = p.executeQuery()) {
        if (!r.next()) return BigDecimal.ZERO;
        return new BigDecimal(r.getString(1));
      }
    }
  }

  public void setTaxRate(User actor, BigDecimal rate) throws SQLException {

    if (actor == null || !actor.hasPermission("settings.manage"))
      throw new SecurityException("Tài khoản không được thay đổi thuế.");

    if (rate == null || rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0)
      throw new IllegalArgumentException("Thuế suất phải nằm trong khoảng 0–100%.");

    long tenant = tenant(actor);
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO app_settings(restaurant_id,setting_key,setting_value) VALUES(?,'tax_percent',?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")) {
      p.setLong(1, tenant);
      p.setString(2, rate.stripTrailingZeros().toPlainString());
      p.executeUpdate();
    }
  }

  public String setting(User actor, String key) throws SQLException {

    if (!RESTAURANT_KEYS.contains(key))
      throw new IllegalArgumentException("Unsupported restaurant setting.");

    long tenant = tenant(actor);
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT setting_value FROM app_settings WHERE restaurant_id=? AND setting_key=?")) {
      p.setLong(1, tenant);
      p.setString(2, key);
      try (ResultSet r = p.executeQuery()) {
        return r.next() ? r.getString(1) : "";
      }
    }
  }

  public void setSetting(User actor, String key, String value) throws SQLException {

    requireSettings(actor);
    if (!RESTAURANT_KEYS.contains(key))
      throw new IllegalArgumentException("Unsupported restaurant setting.");

    if (value == null || value.length() > 255)
      throw new IllegalArgumentException("Setting value must be 255 characters or fewer.");

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO app_settings(restaurant_id,setting_key,setting_value) VALUES(?,?,?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")) {
      p.setLong(1, tenant(actor));
      p.setString(2, key);
      p.setString(3, value.trim());
      p.executeUpdate();
    }
  }

  public BankQrConfig bankQrConfig(User actor) throws SQLException {

    if (actor == null
        || (!actor.hasPermission("pos.use") && !actor.hasPermission("settings.manage")))
      throw new SecurityException("Tài khoản không được truy cập cấu hình thanh toán.");

    long restaurantId = tenant(actor);
    java.util.Map<String, String> values = new java.util.HashMap<>();

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT setting_key,setting_value FROM app_settings WHERE restaurant_id=? AND setting_key IN ('bank_id','bank_account_number','bank_account_name')")) {

      p.setLong(1, restaurantId);
      try (ResultSet r = p.executeQuery()) {
        while (r.next()) values.put(r.getString(1), r.getString(2));
      }
    }

    return new BankQrConfig(
        values.getOrDefault("bank_id", ""),
        values.getOrDefault("bank_account_number", ""),
        values.getOrDefault("bank_account_name", ""));
  }

  public void setBankQrConfig(User actor, String bankId, String accountNumber, String accountName)
      throws SQLException {

    requireSettings(actor);
    String bank = blank(bankId), number = blank(accountNumber), name = blank(accountName);

    long restaurantId = tenant(actor);

    if (bank == null && number == null && name == null) {
      try (Connection c = Database.getConnection();
          PreparedStatement p =
              c.prepareStatement(
                  "DELETE FROM app_settings WHERE restaurant_id=? AND setting_key IN ('bank_id','bank_account_number','bank_account_name')")) {
        p.setLong(1, restaurantId);
        p.executeUpdate();
      }
      return;
    }

    if (bank == null || !bank.matches("\\d{6}"))
      throw new IllegalArgumentException("BIN ngân hàng phải gồm đúng 6 chữ số.");

    if (number == null || !number.matches("[A-Za-z0-9]{6,19}"))
      throw new IllegalArgumentException("Số tài khoản phải gồm 6–19 chữ hoặc số.");

    if (name == null || name.length() > 140)
      throw new IllegalArgumentException("Tên chủ tài khoản là bắt buộc và tối đa 140 ký tự.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try (PreparedStatement p =
          c.prepareStatement(
              "INSERT INTO app_settings(restaurant_id,setting_key,setting_value) VALUES(?,?,?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")) {

        for (String[] item :
            new String[][] {
              {"bank_id", bank}, {"bank_account_number", number}, {"bank_account_name", name}
            }) {
          p.setLong(1, restaurantId);
          p.setString(2, item[0]);
          p.setString(3, item[1]);
          p.addBatch();
        }

        p.executeBatch();
        c.commit();

      } catch (SQLException | RuntimeException ex) {
        c.rollback();
        throw ex;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void updateRestaurant(User actor, String name, String phone, String address)
      throws SQLException {

    requireSettings(actor);
    if (name == null || name.isBlank() || name.trim().length() > 140)
      throw new IllegalArgumentException(
          "Restaurant name is required and must be at most 140 characters.");

    if (phone != null && phone.length() > 25 || address != null && address.length() > 255)
      throw new IllegalArgumentException("Phone or address is too long.");

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "UPDATE restaurants SET name=?,phone=?,address=? WHERE id=? AND active=1")) {
      p.setString(1, name.trim());
      p.setString(2, blank(phone));
      p.setString(3, blank(address));
      p.setLong(4, tenant(actor));
      if (p.executeUpdate() != 1)
        throw new SQLException("Restaurant was not found or is inactive.");
    }
  }

  public RestaurantProfile restaurant(User actor) throws SQLException {

    long restaurantId = tenant(actor);

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT name,phone,address FROM restaurants WHERE id=? AND active=1")) {

      p.setLong(1, restaurantId);
      try (ResultSet r = p.executeQuery()) {
        if (!r.next()) throw new SQLException("Restaurant not found or inactive.");
        return new RestaurantProfile(r.getString(1), r.getString(2), r.getString(3));
      }
    }
  }

  private void requireSettings(User actor) {
    if (actor == null || !actor.hasPermission("settings.manage"))
      throw new SecurityException("Restaurant settings permission required.");
  }

  private String blank(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || (!actor.hasPermission("settings.manage") && !actor.hasPermission("pos.use")))
      throw new SecurityException("Tài khoản không được truy cập cài đặt nhà hàng.");
    return actor.restaurantId();
  }
}
