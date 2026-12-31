package vn.salespro.dao;

import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class DashboardDao {

  public Map<String, Object> summary(User actor) throws SQLException {

    long tenant = businessTenant(actor);
    Map<String, Object> m = new HashMap<>();

    try (Connection c = Database.getConnection()) {

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT COALESCE(SUM(total),0),COUNT(*) FROM orders WHERE restaurant_id=? AND status='PAID' AND DATE(paid_at)=CURDATE()")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          r.next();
          m.put("revenue", r.getBigDecimal(1));
          m.put("orders", r.getLong(2));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT COALESCE(SUM(od.quantity),0) FROM order_details od JOIN orders o ON o.id=od.order_id AND o.restaurant_id=od.restaurant_id WHERE od.restaurant_id=? AND o.status='PAID' AND DATE(o.paid_at)=CURDATE()")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          r.next();
          m.put("items", r.getLong(1));
        }
      }

      String profitSql =
          "SELECT COALESCE(SUM(o.subtotal-o.discount-COALESCE(cost.ingredient_cost,0)),0) FROM orders o LEFT JOIN (SELECT d.order_id,d.restaurant_id,SUM(d.quantity*rc.quantity*i.unit_cost) ingredient_cost FROM order_details d JOIN recipes rc ON rc.product_id=d.product_id AND rc.restaurant_id=d.restaurant_id JOIN ingredients i ON i.id=rc.ingredient_id AND i.restaurant_id=rc.restaurant_id GROUP BY d.order_id,d.restaurant_id) cost ON cost.order_id=o.id AND cost.restaurant_id=o.restaurant_id WHERE o.restaurant_id=? AND o.status='PAID' AND DATE(o.paid_at)=CURDATE()";

      try (PreparedStatement p = c.prepareStatement(profitSql)) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          r.next();
          m.put("profit", r.getBigDecimal(1));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement("SELECT COUNT(*) FROM customers WHERE restaurant_id=? AND active=1")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          r.next();
          m.put("customers", r.getLong(1));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT p.name,SUM(d.quantity) qty FROM order_details d JOIN orders o ON o.id=d.order_id AND o.restaurant_id=d.restaurant_id JOIN products p ON p.id=d.product_id AND p.restaurant_id=d.restaurant_id WHERE d.restaurant_id=? AND o.status='PAID' AND o.paid_at>=DATE_SUB(CURDATE(),INTERVAL 7 DAY) GROUP BY p.id,p.name ORDER BY qty DESC LIMIT 5")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          List<String> best = new ArrayList<>();
          while (r.next()) best.add(r.getString(1) + " · " + r.getLong(2));
          m.put("best", best);
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT name,quantity,minimum_quantity FROM ingredients WHERE restaurant_id=? AND active=1 AND quantity<=minimum_quantity ORDER BY quantity LIMIT 5")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          List<String> low = new ArrayList<>();
          while (r.next()) low.add(r.getString(1) + " · còn " + r.getBigDecimal(2));
          m.put("low", low);
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT name,expiry_date FROM ingredients WHERE restaurant_id=? AND active=1 AND expiry_date BETWEEN CURDATE() AND DATE_ADD(CURDATE(),INTERVAL 14 DAY) ORDER BY expiry_date LIMIT 10")) {
        p.setLong(1, tenant);
        try (ResultSet r = p.executeQuery()) {
          List<String> expiry = new ArrayList<>();
          while (r.next()) expiry.add(r.getString(1) + " \u00b7 h\u1ebft h\u1ea1n " + r.getDate(2));
          m.put("expiring", expiry);
        }
      }
    }
    return m;
  }

  public Map<String, Object> staffSummary(User actor) throws SQLException {

    long tenant = tenant(actor);

    if (!"STAFF".equals(actor.role()) || !actor.hasPermission("dashboard.view"))
      throw new SecurityException("Tài khoản không được xem bảng ca cá nhân này.");

    Map<String, Object> result = new HashMap<>();

    try (Connection c = Database.getConnection()) {

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT COUNT(DISTINCT o.id),COALESCE(SUM(p.amount),0) FROM payments p JOIN orders o ON o.id=p.order_id AND o.restaurant_id=p.restaurant_id WHERE p.restaurant_id=? AND p.user_id=? AND p.status='PAID' AND DATE(p.paid_at)=CURDATE()")) {

        p.setLong(1, tenant);
        p.setLong(2, actor.id());

        try (ResultSet r = p.executeQuery()) {
          r.next();
          result.put("orders", r.getLong(1));
          result.put("revenue", r.getBigDecimal(2));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT COUNT(*) FROM orders WHERE restaurant_id=? AND user_id=? AND (status='OPEN' OR (status='PAID' AND completed_at IS NULL))")) {

        p.setLong(1, tenant);
        p.setLong(2, actor.id());

        try (ResultSet r = p.executeQuery()) {
          r.next();
          result.put("openOrders", r.getLong(1));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT status,COUNT(*) FROM dining_tables WHERE restaurant_id=? AND active=1 GROUP BY status")) {

        p.setLong(1, tenant);

        try (ResultSet r = p.executeQuery()) {
          while (r.next())
            result.put("tables_" + r.getString(1).toLowerCase(Locale.ROOT), r.getLong(2));
        }
      }

      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT COUNT(*) FROM work_shifts w JOIN users u ON u.employee_id=w.employee_id AND u.restaurant_id=w.restaurant_id WHERE u.id=? AND u.restaurant_id=? AND w.restaurant_id=? AND w.status='OPEN'")) {

        p.setLong(1, actor.id());
        p.setLong(2, tenant);
        p.setLong(3, tenant);

        try (ResultSet r = p.executeQuery()) {
          r.next();
          result.put("shiftOpen", r.getLong(1) > 0);
        }
      }
    }

    result.putIfAbsent("tables_free", 0L);
    result.putIfAbsent("tables_serving", 0L);
    result.putIfAbsent("tables_reserved", 0L);

    return result;
  }

  public Map<String, BigDecimal> revenueSeries(User actor) throws SQLException {
    long tenant = businessTenant(actor);
    Map<String, BigDecimal> m = new LinkedHashMap<>();
    String q =
        "SELECT DATE_FORMAT(d.day_value,'%d/%m'),d.day_total FROM (SELECT DATE(paid_at) day_value,SUM(total) day_total FROM orders WHERE restaurant_id=? AND status='PAID' AND paid_at>=DATE_SUB(CURDATE(),INTERVAL 6 DAY) GROUP BY DATE(paid_at)) d ORDER BY d.day_value";
    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(q)) {
      p.setLong(1, tenant);
      try (ResultSet r = p.executeQuery()) {
        while (r.next()) m.put(r.getString(1), r.getBigDecimal(2));
      }
    }
    return m;
  }

  public List<String> recentOrders(User actor) throws SQLException {
    long tenant = businessTenant(actor);
    List<String> out = new ArrayList<>();
    String q =
        "SELECT order_code,total,status FROM orders WHERE restaurant_id=? ORDER BY id DESC LIMIT 5";
    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(q)) {
      p.setLong(1, tenant);
      try (ResultSet r = p.executeQuery()) {
        while (r.next())
          out.add(
              r.getString(1)
                  + " · "
                  + String.format("%,.0f ₫", r.getBigDecimal(2))
                  + " · "
                  + r.getString(3));
      }
    }
    return out;
  }

  private long businessTenant(User actor) {
    if (actor != null && "STAFF".equals(actor.role()))
      throw new SecurityException("STAFF chỉ được xem số liệu cá nhân.");
    return tenant(actor);
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("dashboard.view"))
      throw new SecurityException("Tài khoản không được xem bảng điều khiển nhà hàng.");
    return actor.restaurantId();
  }
}
