package vn.salespro.service;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import vn.salespro.config.Database;
import vn.salespro.model.User;
import vn.salespro.util.PasswordHasher;

public class RestaurantService {

  public record Restaurant(
      long id,
      String code,
      String name,
      String businessType,
      String phone,
      String address,
      boolean active) {}

  public record PlatformSummary(long total, long active, long locked, long newThisMonth) {}

  public PlatformSummary summary(User actor) throws SQLException {

    requirePlatformAdmin(actor);

    String sql =
        "SELECT COUNT(*),COALESCE(SUM(active=1),0),COALESCE(SUM(active=0),0),"
            + "COALESCE(SUM(created_at>=DATE_FORMAT(CURRENT_DATE,'%Y-%m-01')),0) FROM restaurants";

    try (Connection c = Database.getConnection();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery(sql)) {

      if (!r.next()) throw new SQLException("Không tải được tổng quan nền tảng.");

      return new PlatformSummary(r.getLong(1), r.getLong(2), r.getLong(3), r.getLong(4));
    }
  }

  public List<Restaurant> list(User actor) throws SQLException {

    requirePlatformAdmin(actor);

    List<Restaurant> rows = new ArrayList<>();

    String sql =
        "SELECT id,restaurant_code,name,business_type,phone,address,active FROM restaurants ORDER BY id";

    try (Connection c = Database.getConnection();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery(sql)) {

      while (r.next())
        rows.add(
            new Restaurant(
                r.getLong(1),
                r.getString(2),
                r.getString(3),
                r.getString(4),
                r.getString(5),
                r.getString(6),
                r.getBoolean(7)));
    }

    return rows;
  }

  public String displayName(User actor) throws SQLException {

    if (actor == null) throw new SecurityException("Chưa đăng nhập.");

    if (actor.isSuperAdmin()) return "SalesPro Platform";

    if (actor.restaurantId() == null)
      throw new IllegalStateException("Tài khoản chưa được gắn với nhà hàng.");

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement("SELECT name FROM restaurants WHERE id=? AND active=1")) {

      p.setLong(1, actor.restaurantId());

      try (ResultSet r = p.executeQuery()) {

        if (!r.next())
          throw new IllegalStateException("Nhà hàng của tài khoản không còn hoạt động.");

        return r.getString(1);
      }
    }
  }

  public void save(
      User actor,
      long id,
      String code,
      String name,
      String businessType,
      String phone,
      String address,
      boolean active)
      throws SQLException {

    requirePlatformAdmin(actor);

    String normalizedCode = code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);

    if (!normalizedCode.matches("[A-Z0-9][A-Z0-9_-]{2,39}"))
      throw new IllegalArgumentException(
          "Mã nhà hàng cần 3–40 ký tự gồm chữ, số, gạch ngang hoặc gạch dưới.");

    if (name == null || name.isBlank() || name.trim().length() > 140)
      throw new IllegalArgumentException("Tên nhà hàng là bắt buộc và tối đa 140 ký tự.");

    if (businessType == null
        || !Set.of("RESTAURANT", "CAFE", "FAST_FOOD", "BAKERY", "FOOD_TRUCK", "OTHER")
            .contains(businessType))
      throw new IllegalArgumentException("Loại hình kinh doanh không hợp lệ.");

    if ("SALESPRO-DEFAULT".equals(normalizedCode) && !active)
      throw new IllegalArgumentException("Không thể khóa nhà hàng mặc định.");

    if (id != 0 && !"SALESPRO-DEFAULT".equals(normalizedCode)) {

      try (Connection c = Database.getConnection();
          PreparedStatement p =
              c.prepareStatement("SELECT restaurant_code FROM restaurants WHERE id=?")) {

        p.setLong(1, id);

        try (ResultSet r = p.executeQuery()) {

          if (r.next() && "SALESPRO-DEFAULT".equals(r.getString(1)))
            throw new IllegalArgumentException("Không thể đổi mã nhà hàng mặc định.");
        }
      }
    }

    String sql =
        id == 0
            ? "INSERT INTO restaurants(restaurant_code,name,business_type,phone,address,active) VALUES(?,?,?,?,?,?)"
            : "UPDATE restaurants SET restaurant_code=?,name=?,business_type=?,phone=?,address=?,active=? WHERE id=?";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setString(1, normalizedCode);
      p.setString(2, name.trim());
      p.setString(3, businessType);

      p.setString(4, blankToNull(phone));
      p.setString(5, blankToNull(address));
      p.setBoolean(6, active);

      if (id != 0) p.setLong(7, id);

      if (p.executeUpdate() != 1) throw new SQLException("Không lưu được nhà hàng.");
    }
  }

  public void setActive(User actor, long id, boolean active) throws SQLException {

    requirePlatformAdmin(actor);

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "UPDATE restaurants SET active=? WHERE id=? AND restaurant_code<>'SALESPRO-DEFAULT'")) {

      p.setBoolean(1, active);

      p.setLong(2, id);

      if (p.executeUpdate() != 1)
        throw new SQLException("Không tìm thấy nhà hàng hoặc không thể khóa nhà hàng mặc định.");
    }
  }

  public long createWithAdmin(
      User actor,
      String code,
      String name,
      String businessType,
      String phone,
      String address,
      String username,
      String password,
      String adminName)
      throws SQLException {

    requirePlatformAdmin(actor);

    if (username == null || !username.trim().matches("[A-Za-z0-9._-]{3,60}"))
      throw new IllegalArgumentException(
          "Tên đăng nhập Admin cần 3–60 ký tự gồm chữ, số, dấu chấm, gạch ngang hoặc gạch dưới.");

    if (password == null || password.length() < 8)
      throw new IllegalArgumentException("Mật khẩu Admin cần ít nhất 8 ký tự.");

    if (adminName == null || adminName.isBlank() || adminName.trim().length() > 120)
      throw new IllegalArgumentException(
          "Họ tên Restaurant Admin là bắt buộc và tối đa 120 ký tự.");

    String normalized = code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);

    if (!normalized.matches("[A-Z0-9][A-Z0-9_-]{2,39}"))
      throw new IllegalArgumentException("Mã nhà hàng không hợp lệ.");

    if (name == null || name.isBlank() || name.trim().length() > 140)
      throw new IllegalArgumentException("Tên nhà hàng là bắt buộc và tối đa 140 ký tự.");

    if (businessType == null
        || !Set.of("RESTAURANT", "CAFE", "FAST_FOOD", "BAKERY", "FOOD_TRUCK", "OTHER")
            .contains(businessType))
      throw new IllegalArgumentException("Loại hình kinh doanh không hợp lệ.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        long restaurantId;

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO restaurants(restaurant_code,name,business_type,phone,address,active) VALUES(?,?,?,?,?,TRUE)",
                Statement.RETURN_GENERATED_KEYS)) {

          p.setString(1, normalized);
          p.setString(2, name.trim());
          p.setString(3, businessType);
          p.setString(4, blankToNull(phone));
          p.setString(5, blankToNull(address));
          p.executeUpdate();
          try (ResultSet r = p.getGeneratedKeys()) {
            if (!r.next()) throw new SQLException("Không tạo được nhà hàng.");
            restaurantId = r.getLong(1);
          }
        }

        long roleId;
        try (PreparedStatement p = c.prepareStatement("SELECT id FROM roles WHERE code='ADMIN'")) {
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Thiếu vai trò ADMIN.");
            roleId = r.getLong(1);
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO users(role_id,restaurant_id,username,password_hash,full_name,active) VALUES(?,?,?,?,?,TRUE)")) {

          p.setLong(1, roleId);
          p.setLong(2, restaurantId);
          p.setString(3, username.trim());
          p.setString(4, PasswordHasher.hash(password));
          p.setString(5, adminName.trim());
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO categories(restaurant_id,name) VALUES(?,?),(?,?),(?,?)")) {

          p.setLong(1, restaurantId);
          p.setString(2, "Cà phê");
          p.setLong(3, restaurantId);
          p.setString(4, "Trà & đá xay");
          p.setLong(5, restaurantId);
          p.setString(6, "Đồ ăn nhẹ");
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO app_settings(restaurant_id,setting_key,setting_value) VALUES(?,'tax_percent','0')")) {
          p.setLong(1, restaurantId);
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO role_permissions(restaurant_id,role_id,permission_code) SELECT ?,r.id,pm.code FROM roles r CROSS JOIN permissions pm WHERE (r.code='ADMIN' AND pm.code<>'restaurants.manage') OR (r.code='MANAGER' AND pm.code NOT IN ('accounts.manage','settings.manage','restaurants.manage')) OR (r.code='STAFF' AND pm.code IN ('dashboard.view','pos.use','orders.view','orders.transfer','reservations.manage','shifts.manage','invoices.view'))")) {
          p.setLong(1, restaurantId);
          p.executeUpdate();
        }

        c.commit();
        return restaurantId;

      } catch (SQLException | RuntimeException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private void requirePlatformAdmin(User actor) {

    if (actor == null || !actor.isSuperAdmin() || !actor.hasPermission("restaurants.manage"))
      throw new SecurityException("Chỉ SUPER ADMIN được quản lý nhà hàng.");
  }
}
