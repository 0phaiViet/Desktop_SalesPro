package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class ShiftService {

  public record ScheduledShift(
      long id, String employee, LocalDateTime startsAt, LocalDateTime endsAt, String status) {}

  public record CashShift(
      long id,
      LocalDateTime startedAt,
      LocalDateTime endedAt,
      BigDecimal openingCash,
      BigDecimal cashSales,
      BigDecimal cashRefunds,
      BigDecimal expectedCash,
      BigDecimal closingCash,
      String status) {}

  public record CashSummary(CashShift current, List<CashShift> recent) {}

  public CashSummary cashSummary(User actor) throws SQLException {

    requirePermission(actor);

    long restaurantId = tenant(actor), employee = employeeId(actor);

    if (employee <= 0) return new CashSummary(null, List.of());

    List<CashShift> shifts = new ArrayList<>();

    String sql =
        "SELECT id,started_at,ended_at,opening_cash,closing_cash,status FROM work_shifts "
            + "WHERE restaurant_id=? AND employee_id=? ORDER BY started_at DESC,id DESC LIMIT 10";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, restaurantId);
      p.setLong(2, employee);

      try (ResultSet r = p.executeQuery()) {

        while (r.next()) {

          long id = r.getLong(1);
          LocalDateTime started = r.getTimestamp(2).toLocalDateTime();

          Timestamp endedValue = r.getTimestamp(3);
          LocalDateTime ended = endedValue == null ? null : endedValue.toLocalDateTime();

          BigDecimal opening = r.getBigDecimal(4), closing = r.getBigDecimal(5);
          String status = r.getString(6);

          LocalDateTime end = ended == null ? LocalDateTime.now() : ended;

          BigDecimal sales = cashSales(c, restaurantId, employee, started, end);

          BigDecimal refunds = cashRefunds(c, restaurantId, employee, started, end);

          BigDecimal expected = opening.add(sales).subtract(refunds);

          shifts.add(
              new CashShift(
                  id, started, ended, opening, sales, refunds, expected, closing, status));
        }
      }
    }

    CashShift current =
        shifts.stream().filter(s -> "OPEN".equals(s.status())).findFirst().orElse(null);

    return new CashSummary(current, List.copyOf(shifts));
  }

  private BigDecimal cashSales(
      Connection c, long restaurantId, long employeeId, LocalDateTime start, LocalDateTime end)
      throws SQLException {

    String sql =
        "SELECT COALESCE(SUM(p.amount),0) FROM payments p JOIN users u ON u.id=p.user_id AND u.restaurant_id=p.restaurant_id WHERE p.restaurant_id=? AND u.employee_id=? AND p.method='CASH' AND p.paid_at>=? AND p.paid_at<=?";

    try (PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, restaurantId);
      p.setLong(2, employeeId);
      p.setTimestamp(3, Timestamp.valueOf(start));
      p.setTimestamp(4, Timestamp.valueOf(end));
      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getBigDecimal(1);
      }
    }
  }

  private BigDecimal cashRefunds(
      Connection c, long restaurantId, long employeeId, LocalDateTime start, LocalDateTime end)
      throws SQLException {

    String sql =
        "SELECT COALESCE(SUM(r.amount),0) FROM refunds r JOIN users u ON u.id=r.user_id AND u.restaurant_id=r.restaurant_id JOIN payments p ON p.order_id=r.order_id AND p.restaurant_id=r.restaurant_id WHERE r.restaurant_id=? AND u.employee_id=? AND p.method='CASH' AND r.refunded_at>=? AND r.refunded_at<=?";

    try (PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, restaurantId);
      p.setLong(2, employeeId);
      p.setTimestamp(3, Timestamp.valueOf(start));
      p.setTimestamp(4, Timestamp.valueOf(end));
      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getBigDecimal(1);
      }
    }
  }

  public boolean isOpen(User user) throws SQLException {

    requirePermission(user);

    String sql =
        "SELECT COUNT(*) FROM work_shifts w JOIN users u ON u.employee_id=w.employee_id AND u.restaurant_id=w.restaurant_id WHERE u.id=? AND u.restaurant_id=? AND w.restaurant_id=? AND w.status='OPEN'";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, user.id());
      p.setLong(2, tenant(user));
      p.setLong(3, tenant(user));

      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getInt(1) > 0;
      }
    }
  }

  public void start(User user) throws SQLException {
    start(user, BigDecimal.ZERO);
  }

  public void start(User user, BigDecimal openingCash) throws SQLException {

    requirePermission(user);

    if (openingCash == null || openingCash.signum() < 0)
      throw new IllegalArgumentException("Opening cash cannot be negative.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        long employeeId;

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT employee_id FROM users WHERE id=? AND restaurant_id=? FOR UPDATE")) {

          p.setLong(1, user.id());
          p.setLong(2, tenant(user));

          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Account not found.");
            employeeId = r.getLong(1);
            if (r.wasNull())
              throw new SQLException("Link this account to an employee profile first.");
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT id FROM work_shifts WHERE employee_id=? AND restaurant_id=? AND status='OPEN'")) {

          p.setLong(1, employeeId);
          p.setLong(2, tenant(user));
          try (ResultSet r = p.executeQuery()) {
            if (r.next()) throw new SQLException("A shift is already open.");
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO work_shifts(restaurant_id,employee_id,started_at,opening_cash,status) VALUES(?,?,NOW(),?,'OPEN')")) {

          p.setLong(1, tenant(user));
          p.setLong(2, employeeId);
          p.setBigDecimal(3, openingCash);
          p.executeUpdate();
        }

        c.commit();

      } catch (SQLException | RuntimeException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void end(User user) throws SQLException {
    end(user, BigDecimal.ZERO, "");
  }

  public void end(User user, BigDecimal closingCash, String handoverNote) throws SQLException {

    requirePermission(user);

    if (closingCash == null || closingCash.signum() < 0)
      throw new IllegalArgumentException("Closing cash cannot be negative.");

    if (handoverNote != null && handoverNote.length() > 500)
      throw new IllegalArgumentException("Handover note is too long.");

    String sql =
        "UPDATE work_shifts w JOIN users u ON u.employee_id=w.employee_id AND u.restaurant_id=w.restaurant_id SET w.ended_at=NOW(),w.closing_cash=?,w.handover_note=?,w.status='CLOSED' WHERE u.id=? AND u.restaurant_id=? AND w.restaurant_id=? AND w.status='OPEN'";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setBigDecimal(1, closingCash);
      p.setString(2, handoverNote);
      p.setLong(3, user.id());
      p.setLong(4, tenant(user));
      p.setLong(5, tenant(user));

      if (p.executeUpdate() != 1) throw new SQLException("No open shift to close.");
    }
  }

  public List<ScheduledShift> schedule(User actor) throws SQLException {

    requirePermission(actor);
    long restaurantId = tenant(actor);

    String sql =
        "SELECT s.id,e.full_name,s.starts_at,s.ends_at,s.status FROM shift_schedules s JOIN employees e ON e.id=s.employee_id AND e.restaurant_id=s.restaurant_id WHERE s.restaurant_id=? AND (?=0 OR s.employee_id=?) ORDER BY s.starts_at DESC LIMIT 300";

    long employeeFilter = "STAFF".equals(actor.role()) ? employeeId(actor) : 0;

    List<ScheduledShift> result = new ArrayList<>();

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, restaurantId);
      p.setLong(2, employeeFilter);
      p.setLong(3, employeeFilter);

      try (ResultSet r = p.executeQuery()) {
        while (r.next())
          result.add(
              new ScheduledShift(
                  r.getLong(1),
                  r.getString(2),
                  r.getTimestamp(3).toLocalDateTime(),
                  r.getTimestamp(4).toLocalDateTime(),
                  r.getString(5)));
      }
    }

    return result;
  }

  public void assign(User actor, long employeeId, LocalDateTime startsAt, LocalDateTime endsAt)
      throws SQLException {

    requirePermission(actor);

    if ("STAFF".equals(actor.role()))
      throw new SecurityException("Only restaurant managers can assign shifts.");

    if (employeeId <= 0 || startsAt == null || endsAt == null || !startsAt.isBefore(endsAt))
      throw new IllegalArgumentException("Enter a valid employee and shift time range.");

    validateNoOverlap(actor, employeeId, startsAt, endsAt, 0);

    String sql =
        "INSERT INTO shift_schedules(restaurant_id,employee_id,starts_at,ends_at,status,created_by) SELECT ?,e.id,?,?, 'SCHEDULED',? FROM employees e WHERE e.id=? AND e.restaurant_id=? AND e.active=1";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, tenant(actor));
      p.setTimestamp(2, Timestamp.valueOf(startsAt));
      p.setTimestamp(3, Timestamp.valueOf(endsAt));
      p.setLong(4, actor.id());
      p.setLong(5, employeeId);
      p.setLong(6, tenant(actor));

      if (p.executeUpdate() != 1) throw new SQLException("Employee not found in this restaurant.");
    }
  }

  public void updateSchedule(
      User actor, long scheduleId, long employeeId, LocalDateTime startsAt, LocalDateTime endsAt)
      throws SQLException {

    requireManager(actor);

    if (scheduleId <= 0
        || employeeId <= 0
        || startsAt == null
        || endsAt == null
        || !startsAt.isBefore(endsAt))
      throw new IllegalArgumentException("Enter a valid employee and shift time range.");

    validateNoOverlap(actor, employeeId, startsAt, endsAt, scheduleId);

    String sql =
        "UPDATE shift_schedules s JOIN employees e ON e.id=? AND e.restaurant_id=s.restaurant_id AND e.active=1 SET s.employee_id=e.id,s.starts_at=?,s.ends_at=? WHERE s.id=? AND s.restaurant_id=? AND s.status='SCHEDULED'";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, employeeId);
      p.setTimestamp(2, Timestamp.valueOf(startsAt));
      p.setTimestamp(3, Timestamp.valueOf(endsAt));
      p.setLong(4, scheduleId);
      p.setLong(5, tenant(actor));

      if (p.executeUpdate() != 1)
        throw new SQLException("Scheduled shift not found or already closed.");
    }
  }

  public void cancelSchedule(User actor, long scheduleId) throws SQLException {

    requireManager(actor);

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "UPDATE shift_schedules SET status='CANCELLED' WHERE id=? AND restaurant_id=? AND status='SCHEDULED'")) {

      p.setLong(1, scheduleId);
      p.setLong(2, tenant(actor));
      if (p.executeUpdate() != 1)
        throw new SQLException("Scheduled shift not found or already closed.");
    }
  }

  private void validateNoOverlap(
      User actor, long employeeId, LocalDateTime start, LocalDateTime end, long excludedId)
      throws SQLException {

    String sql =
        "SELECT id FROM shift_schedules WHERE restaurant_id=? AND employee_id=? AND status='SCHEDULED' AND starts_at<? AND ends_at>? AND id<>? LIMIT 1";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, tenant(actor));
      p.setLong(2, employeeId);
      p.setTimestamp(3, Timestamp.valueOf(end));
      p.setTimestamp(4, Timestamp.valueOf(start));
      p.setLong(5, excludedId);

      try (ResultSet r = p.executeQuery()) {
        if (r.next())
          throw new IllegalArgumentException("This employee already has an overlapping shift.");
      }
    }
  }

  private long employeeId(User actor) throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement("SELECT employee_id FROM users WHERE id=? AND restaurant_id=?")) {

      p.setLong(1, actor.id());
      p.setLong(2, tenant(actor));
      try (ResultSet r = p.executeQuery()) {
        if (!r.next() || r.getObject(1) == null) return -1;
        return r.getLong(1);
      }
    }
  }

  private void requirePermission(User user) {
    if (user == null || !user.hasPermission("shifts.manage"))
      throw new SecurityException("Shift access denied.");
  }

  private void requireManager(User user) {
    if (user == null || !user.hasPermission("shifts.manage") || "STAFF".equals(user.role()))
      throw new SecurityException("Only restaurant managers can edit scheduled shifts.");
  }

  private long tenant(User user) {
    if (user == null || user.restaurantId() == null || user.isSuperAdmin())
      throw new SecurityException("A restaurant account is required.");
    return user.restaurantId();
  }
}
