package vn.salespro.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class KitchenService {

  private static final Set<String> STATUSES = Set.of("WAITING", "PREPARING", "READY", "SERVED");

  public record Ticket(
      long detailId,
      String orderCode,
      String table,
      String product,
      int quantity,
      String note,
      String status,
      Timestamp createdAt) {}

  public List<Ticket> activeTickets(User actor) throws SQLException {

    long restaurantId = tenant(actor);

    String sql =
        "SELECT d.id,o.order_code,COALESCE(t.table_code,'Mang đi'),p.name,d.quantity,d.note,d.kitchen_status,o.created_at "
            + "FROM order_details d JOIN orders o ON o.id=d.order_id AND o.restaurant_id=d.restaurant_id "
            + "JOIN products p ON p.id=d.product_id AND p.restaurant_id=d.restaurant_id "
            + "LEFT JOIN dining_tables t ON t.id=o.table_id AND t.restaurant_id=o.restaurant_id "
            + "WHERE d.restaurant_id=? AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL)) ORDER BY o.created_at,d.id";

    List<Ticket> tickets = new ArrayList<>();

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, restaurantId);

      try (ResultSet r = p.executeQuery()) {

        while (r.next())
          tickets.add(
              new Ticket(
                  r.getLong(1),
                  r.getString(2),
                  r.getString(3),
                  r.getString(4),
                  r.getInt(5),
                  r.getString(6),
                  r.getString(7),
                  r.getTimestamp(8)));
      }
    }

    return tickets;
  }

  public void updateStatus(User actor, long detailId, String status) throws SQLException {

    long restaurantId = tenant(actor);

    if (!STATUSES.contains(status))
      throw new IllegalArgumentException("Trạng thái chế biến không hợp lệ.");

    String sql =
        "UPDATE order_details d JOIN orders o ON o.id=d.order_id AND o.restaurant_id=d.restaurant_id "
            + "SET d.kitchen_status=? WHERE d.id=? AND d.restaurant_id=? AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL))";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setString(1, status);
      p.setLong(2, detailId);
      p.setLong(3, restaurantId);

      if (p.executeUpdate() != 1)
        throw new SQLException("Món không còn thuộc đơn đang mở của nhà hàng này.");
    }
  }

  private long tenant(User actor) {

    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("orders.view"))
      throw new SecurityException("Tài khoản không được theo dõi chế biến trong nhà hàng.");

    return actor.restaurantId();
  }
}
