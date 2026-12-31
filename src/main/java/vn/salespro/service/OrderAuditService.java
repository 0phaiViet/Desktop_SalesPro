package vn.salespro.service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;

/** Writes order audit events using the caller's transaction. */
final class OrderAuditService {

  private OrderAuditService() {}

  static void record(
      Connection c,
      long restaurantId,
      long orderId,
      Long relatedOrderId,
      long userId,
      String event,
      String details)
      throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO order_events(restaurant_id,order_id,related_order_id,user_id,event_type,details) VALUES(?,?,?,?,?,?)")) {

      p.setLong(1, restaurantId);
      p.setLong(2, orderId);

      if (relatedOrderId == null) p.setNull(3, Types.BIGINT);
      else p.setLong(3, relatedOrderId);

      p.setLong(4, userId);
      p.setString(5, event);
      p.setString(6, details);
      p.executeUpdate();
    }
  }
}
