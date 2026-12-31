package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class ReportService {

  public record Report(List<String> columns, List<List<Object>> rows) {}

  public record RevenueComparison(
      BigDecimal current, BigDecimal previous, BigDecimal changePercent) {}

  public List<List<Object>> revenue(User actor, LocalDate from, LocalDate to) throws SQLException {

    return query(
        "SELECT DATE(paid_at),COUNT(*),SUM(total),AVG(total) FROM orders WHERE restaurant_id=? AND status='PAID' AND DATE(paid_at) BETWEEN ? AND ? GROUP BY DATE(paid_at) ORDER BY DATE(paid_at)",
        tenant(actor),
        from,
        to);
  }

  public Report report(User actor, String kind, LocalDate from, LocalDate to) throws SQLException {

    return report(actor, kind, from, to, "day");
  }

  public Report report(User actor, String kind, LocalDate from, LocalDate to, String granularity)
      throws SQLException {

    long tenant = tenant(actor);

    if (!"inventory".equals(kind)) validateRange(from, to);

    if ("revenue".equals(kind)) return revenueReport(tenant, from, to, granularity);

    String sql;

    List<String> columns;

    switch (kind) {
      case "products" -> {
        columns = List.of("Món", "Số lượng", "Doanh thu", "Lợi nhuận ước tính");
        sql =
            "SELECT p.name,COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity ELSE 0 END),0),COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity*d.unit_price ELSE 0 END),0),COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity*(d.unit_price-COALESCE((SELECT SUM(r.quantity*i.unit_cost) FROM recipes r JOIN ingredients i ON i.id=r.ingredient_id AND i.restaurant_id=r.restaurant_id WHERE r.product_id=p.id AND r.restaurant_id=p.restaurant_id),0)) ELSE 0 END),0) FROM products p LEFT JOIN order_details d ON d.product_id=p.id AND d.restaurant_id=p.restaurant_id LEFT JOIN orders o ON o.id=d.order_id AND o.restaurant_id=p.restaurant_id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? WHERE p.restaurant_id=? AND p.active=1 GROUP BY p.id,p.name ORDER BY SUM(d.quantity*d.unit_price) DESC";
      }

      case "customers" -> {
        columns = List.of("Khách hàng", "Điện thoại", "Số đơn", "Tổng chi tiêu");
        sql =
            "SELECT c.full_name,c.phone,COUNT(o.id),COALESCE(SUM(o.total),0) FROM customers c LEFT JOIN orders o ON o.customer_id=c.id AND o.restaurant_id=c.restaurant_id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? WHERE c.restaurant_id=? AND c.active=1 GROUP BY c.id,c.full_name,c.phone ORDER BY SUM(o.total) DESC";
      }

      case "peak" -> {
        columns = List.of("Khung giờ", "Đơn hàng", "Doanh thu");
        sql =
            "SELECT HOUR(paid_at),COUNT(*),SUM(total) FROM orders WHERE status='PAID' AND DATE(paid_at) BETWEEN ? AND ? AND restaurant_id=? GROUP BY HOUR(paid_at) ORDER BY COUNT(*) DESC";
      }

      case "employees" -> {
        columns = List.of("Nhân viên", "Số đơn", "Doanh thu");
        sql =
            "SELECT u.full_name,COUNT(o.id),COALESCE(SUM(o.total),0) FROM users u LEFT JOIN orders o ON o.user_id=u.id AND o.restaurant_id=u.restaurant_id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? WHERE u.restaurant_id=? GROUP BY u.id,u.full_name ORDER BY SUM(o.total) DESC";
      }

      case "inventory" -> {
        columns =
            List.of(
                "Nguy\u00ean li\u1ec7u",
                "\u0110\u01a1n v\u1ecb",
                "T\u1ed3n kho",
                "T\u1ed3n t\u1ed1i thi\u1ec3u",
                "H\u1ea1n s\u1eed d\u1ee5ng",
                "Gi\u00e1 tr\u1ecb t\u1ed3n");
        sql =
            "SELECT name,unit,quantity,minimum_quantity,expiry_date,quantity*unit_cost FROM ingredients WHERE restaurant_id=? AND active=1 ORDER BY quantity<=minimum_quantity DESC,name";
      }

      default -> throw new IllegalArgumentException("Loại báo cáo không hợp lệ.");
    }

    return new Report(
        columns,
        "inventory".equals(kind) ? query(sql, tenant) : queryTenantDates(sql, tenant, from, to));
  }

  public RevenueComparison compareRevenue(User actor, LocalDate from, LocalDate to)
      throws SQLException {

    long tenant = tenant(actor);

    validateRange(from, to);

    long days = java.time.temporal.ChronoUnit.DAYS.between(from, to) + 1;

    LocalDate previousTo = from.minusDays(1);

    LocalDate previousFrom = previousTo.minusDays(days - 1);

    BigDecimal current = revenueTotal(tenant, from, to);

    BigDecimal previous = revenueTotal(tenant, previousFrom, previousTo);

    BigDecimal change =
        previous.signum() == 0
            ? null
            : current
                .subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 1, java.math.RoundingMode.HALF_UP);

    return new RevenueComparison(current, previous, change);
  }

  private Report revenueReport(long tenant, LocalDate from, LocalDate to, String granularity)
      throws SQLException {

    validateRange(from, to);

    String period;

    String grouping;

    switch (granularity) {
      case "week" -> {
        period =
            "CONCAT(FLOOR(MIN(YEARWEEK(paid_at,3))/100),'-W',LPAD(MOD(MIN(YEARWEEK(paid_at,3)),100),2,'0'))";

        grouping = "YEARWEEK(paid_at,3)";
      }

      case "month" -> {
        period = "DATE_FORMAT(MIN(paid_at),'%Y-%m')";

        grouping = "YEAR(paid_at),MONTH(paid_at)";
      }

      case "year" -> {
        period = "YEAR(paid_at)";

        grouping = "YEAR(paid_at)";
      }

      case "day" -> {
        period = "DATE(paid_at)";

        grouping = "DATE(paid_at)";
      }

      default -> throw new IllegalArgumentException("Khoảng tổng hợp doanh thu không hợp lệ.");
    }

    String sql =
        "SELECT "
            + period
            + ",COUNT(*),SUM(total),AVG(total) FROM orders "
            + "WHERE restaurant_id=? AND status='PAID' AND DATE(paid_at) BETWEEN ? AND ? GROUP BY "
            + grouping
            + " ORDER BY "
            + grouping;

    List<String> columns =
        List.of(
            switch (granularity) {
              case "week" -> "Tuần";
              case "month" -> "Tháng";
              case "year" -> "Năm";
              default -> "Ngày";
            },
            "Đơn hàng",
            "Doanh thu",
            "Giá trị TB");

    return new Report(columns, query(sql, tenant, from, to));
  }

  private BigDecimal revenueTotal(long tenant, LocalDate from, LocalDate to) throws SQLException {

    String sql =
        "SELECT COALESCE(SUM(total),0) FROM orders WHERE restaurant_id=? AND status='PAID' AND DATE(paid_at) BETWEEN ? AND ?";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, tenant);
      p.setDate(2, java.sql.Date.valueOf(from));

      p.setDate(3, java.sql.Date.valueOf(to));

      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getBigDecimal(1);
      }
    }
  }

  private void validateRange(LocalDate from, LocalDate to) {

    if (from == null || to == null)
      throw new IllegalArgumentException("Chọn ngày bắt đầu và ngày kết thúc.");

    if (from.isAfter(to))
      throw new IllegalArgumentException("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.");
  }

  private List<List<Object>> query(String sql, LocalDate from, LocalDate to) throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setDate(1, java.sql.Date.valueOf(from));
      p.setDate(2, java.sql.Date.valueOf(to));
      return collect(p);
    }
  }

  private List<List<Object>> query(String sql, long tenant) throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, tenant);
      return collect(p);
    }
  }

  private List<List<Object>> query(String sql, long tenant, LocalDate from, LocalDate to)
      throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, tenant);
      p.setDate(2, java.sql.Date.valueOf(from));
      p.setDate(3, java.sql.Date.valueOf(to));
      return collect(p);
    }
  }

  private List<List<Object>> queryTenantDates(String sql, long tenant, LocalDate from, LocalDate to)
      throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setDate(1, java.sql.Date.valueOf(from));
      p.setDate(2, java.sql.Date.valueOf(to));
      p.setLong(3, tenant);
      return collect(p);
    }
  }

  private List<List<Object>> query(String sql) throws SQLException {

    try (Connection c = Database.getConnection();
        Statement s = c.createStatement();
        ResultSet r = s.executeQuery(sql)) {
      return collect(r);
    }
  }

  private List<List<Object>> collect(PreparedStatement p) throws SQLException {
    try (ResultSet r = p.executeQuery()) {
      return collect(r);
    }
  }

  private List<List<Object>> collect(ResultSet r) throws SQLException {

    List<List<Object>> rows = new ArrayList<>();
    int count = r.getMetaData().getColumnCount();

    while (r.next()) {
      List<Object> row = new ArrayList<>();
      for (int i = 1; i <= count; i++) row.add(r.getObject(i));
      rows.add(row);
    }
    return rows;
  }

  public BigDecimal inventoryValue(User actor) throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "SELECT COALESCE(SUM(quantity*unit_cost),0) FROM ingredients WHERE restaurant_id=? AND active=1")) {
      p.setLong(1, tenant(actor));
      try (ResultSet r = p.executeQuery()) {
        r.next();
        return r.getBigDecimal(1);
      }
    }
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("reports.view"))
      throw new SecurityException("Tài khoản không được xem báo cáo nhà hàng.");
    return actor.restaurantId();
  }
}
