package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;
import vn.salespro.util.PasswordHasher;

public class AccountService {

  public record Account(
      long id, String username, String fullName, String role, Long employeeId, boolean active) {}

  public record Employee(long id, String name) {}

  public record Profile(
      String fullName,
      String username,
      String role,
      String phone,
      Long employeeId,
      BigDecimal salary) {}

  public Profile profile(User actor) throws SQLException {

    if (actor == null) throw new SecurityException("Sign in is required.");

    String sql =
        "SELECT u.full_name,u.username,r.code,e.phone,u.employee_id,e.salary FROM users u JOIN roles r ON r.id=u.role_id LEFT JOIN employees e ON e.id=u.employee_id AND e.restaurant_id=u.restaurant_id WHERE u.id=? AND u.restaurant_id <=> ? AND u.active=1";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, actor.id());
      if (actor.restaurantId() == null) p.setNull(2, Types.BIGINT);
      else p.setLong(2, actor.restaurantId());

      try (ResultSet r = p.executeQuery()) {
        if (!r.next()) throw new SQLException("Profile not found.");
        long employeeId = r.getLong(5);
        boolean noEmployee = r.wasNull();
        return new Profile(
            r.getString(1),
            r.getString(2),
            r.getString(3),
            r.getString(4),
            noEmployee ? null : employeeId,
            r.getBigDecimal(6));
      }
    }
  }

  public void updateOwnProfile(User actor, String fullName, String phone) throws SQLException {

    if (actor == null) throw new SecurityException("Sign in is required.");

    if (fullName == null || fullName.isBlank() || fullName.trim().length() > 120)
      throw new IllegalArgumentException("Name is required and must be at most 120 characters.");

    if (phone != null && phone.trim().length() > 25)
      throw new IllegalArgumentException("Phone must be at most 25 characters.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        Long employeeId = null;

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT employee_id FROM users WHERE id=? AND restaurant_id <=> ? AND active=1 FOR UPDATE")) {

          p.setLong(1, actor.id());
          if (actor.restaurantId() == null) p.setNull(2, Types.BIGINT);
          else p.setLong(2, actor.restaurantId());

          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Profile not found.");
            long id = r.getLong(1);
            if (!r.wasNull()) employeeId = id;
          }
        }

        try (PreparedStatement p =
            c.prepareStatement("UPDATE users SET full_name=? WHERE id=? AND restaurant_id <=> ?")) {

          p.setString(1, fullName.trim());
          p.setLong(2, actor.id());
          if (actor.restaurantId() == null) p.setNull(3, Types.BIGINT);
          else p.setLong(3, actor.restaurantId());
          p.executeUpdate();
        }

        if (employeeId != null)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE employees SET full_name=?,phone=? WHERE id=? AND restaurant_id=?")) {

            p.setString(1, fullName.trim());
            if (phone == null || phone.isBlank()) p.setNull(2, Types.VARCHAR);
            else p.setString(2, phone.trim());
            p.setLong(3, employeeId);
            p.setLong(4, actor.restaurantId());
            p.executeUpdate();
          }

        c.commit();

      } catch (SQLException | RuntimeException ex) {
        c.rollback();
        throw ex;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public List<Account> list(User actor) throws SQLException {

    long tenant = tenant(actor);
    List<Account> rows = new ArrayList<>();
    String sql =
        "SELECT u.id,u.username,u.full_name,r.code,u.employee_id,u.active FROM users u JOIN roles r ON r.id=u.role_id WHERE u.restaurant_id=? ORDER BY u.id";

    try (Connection c = Database.getConnection();
        PreparedStatement s = c.prepareStatement(sql)) {
      s.setLong(1, tenant);
      try (ResultSet r = s.executeQuery()) {
        while (r.next()) {
          long emp = r.getLong(5);
          boolean noEmployee = r.wasNull();
          rows.add(
              new Account(
                  r.getLong(1),
                  r.getString(2),
                  r.getString(3),
                  r.getString(4),
                  noEmployee ? null : emp,
                  r.getBoolean(6)));
        }
      }
    }
    return rows;
  }

  public List<Employee> employees(User actor) throws SQLException {
    long tenant = tenant(actor);
    List<Employee> rows = new ArrayList<>();
    try (Connection c = Database.getConnection();
        PreparedStatement s =
            c.prepareStatement(
                "SELECT id,full_name FROM employees WHERE restaurant_id=? AND active=1 ORDER BY full_name")) {
      s.setLong(1, tenant);
      try (ResultSet r = s.executeQuery()) {
        while (r.next()) rows.add(new Employee(r.getLong(1), r.getString(2)));
      }
    }
    return rows;
  }

  public void changeOwnPassword(User actor, String currentPassword, String newPassword)
      throws SQLException {

    if (actor == null) throw new SecurityException("Vui lòng đăng nhập lại.");

    if (currentPassword == null || currentPassword.isBlank())
      throw new IllegalArgumentException("Nhập mật khẩu hiện tại.");

    if (newPassword == null || newPassword.length() < 8)
      throw new IllegalArgumentException("Mật khẩu mới cần ít nhất 8 ký tự.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        String hash;

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT password_hash FROM users WHERE id=? AND restaurant_id <=> ? AND active=1 FOR UPDATE")) {

          p.setLong(1, actor.id());
          if (actor.restaurantId() == null) p.setNull(2, Types.BIGINT);
          else p.setLong(2, actor.restaurantId());

          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Không tìm thấy tài khoản đang đăng nhập.");
            hash = r.getString(1);
          }
        }

        if (!PasswordHasher.verify(currentPassword, hash))
          throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");

        try (PreparedStatement p =
            c.prepareStatement("UPDATE users SET password_hash=? WHERE id=? AND active=1")) {

          p.setString(1, PasswordHasher.hash(newPassword));
          p.setLong(2, actor.id());
          if (p.executeUpdate() != 1) throw new SQLException("Không cập nhật được mật khẩu.");
        }

        c.commit();

      } catch (SQLException | RuntimeException ex) {
        c.rollback();
        throw ex;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void save(
      User actor,
      long id,
      String username,
      String fullName,
      String password,
      String role,
      Long employeeId,
      boolean active)
      throws SQLException {

    if (actor == null || !actor.hasPermission("accounts.manage"))
      throw new SecurityException("Tài khoản không được quản lý tài khoản.");

    if (username == null || username.isBlank() || fullName == null || fullName.isBlank())
      throw new IllegalArgumentException("Tên đăng nhập và họ tên là bắt buộc.");

    if (id == 0 && (password == null || password.length() < 8))
      throw new IllegalArgumentException("Mật khẩu mới cần ít nhất 8 ký tự.");

    if (password != null && !password.isBlank() && password.length() < 8)
      throw new IllegalArgumentException("Mật khẩu cần ít nhất 8 ký tự.");

    if (!Set.of("ADMIN", "MANAGER", "STAFF").contains(role))
      throw new IllegalArgumentException("Chỉ có thể quản lý vai trò trong nhà hàng.");

    long tenant = tenant(actor);

    try (Connection c = Database.getConnection()) {

      if (employeeId != null)
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT id FROM employees WHERE id=? AND restaurant_id=? AND active=1")) {
          p.setLong(1, employeeId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next())
              throw new IllegalArgumentException("Hồ sơ nhân viên không thuộc nhà hàng hiện tại.");
          }
        }

      long roleId;
      try (PreparedStatement p = c.prepareStatement("SELECT id FROM roles WHERE code=?")) {
        p.setString(1, role);
        try (ResultSet r = p.executeQuery()) {
          if (!r.next()) throw new SQLException("Vai trò chưa được khởi tạo.");
          roleId = r.getLong(1);
        }
      }

      String sql =
          id == 0
              ? "INSERT INTO users(employee_id,role_id,restaurant_id,username,password_hash,full_name,active) VALUES(?,?, ?,?,?,?,?)"
              : (password == null || password.isBlank()
                  ? "UPDATE users SET employee_id=?,role_id=?,username=?,full_name=?,active=? WHERE id=? AND restaurant_id=?"
                  : "UPDATE users SET employee_id=?,role_id=?,username=?,full_name=?,active=?,password_hash=? WHERE id=? AND restaurant_id=?");

      try (PreparedStatement p = c.prepareStatement(sql)) {
        int i = 1;
        if (employeeId == null) p.setNull(i++, Types.BIGINT);
        else p.setLong(i++, employeeId);
        p.setLong(i++, roleId);

        if (id == 0) {
          p.setLong(i++, tenant);
          p.setString(i++, username.trim());
          p.setString(i++, PasswordHasher.hash(password));
          p.setString(i++, fullName.trim());
          p.setBoolean(i++, active);

        } else {
          p.setString(i++, username.trim());
          p.setString(i++, fullName.trim());
          p.setBoolean(i++, active);
          if (password != null && !password.isBlank())
            p.setString(i++, PasswordHasher.hash(password));
          p.setLong(i++, id);
          p.setLong(i++, tenant);
        }
        if (p.executeUpdate() != 1)
          throw new SQLException("Không tìm thấy tài khoản trong nhà hàng hiện tại.");
      }
    }
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("accounts.manage"))
      throw new SecurityException("Tài khoản không được quản lý nhân sự nhà hàng.");
    return actor.restaurantId();
  }
}
