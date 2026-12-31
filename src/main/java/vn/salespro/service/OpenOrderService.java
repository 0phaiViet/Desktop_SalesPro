package vn.salespro.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.CartLine;
import vn.salespro.model.User;

public class OpenOrderService {

  private long tenant(User actor) {
    if (actor == null || actor.restaurantId() == null || actor.isSuperAdmin())
      throw new SecurityException("Tài khoản cần thuộc một nhà hàng.");
    return actor.restaurantId();
  }

  public record OpenOrder(
      long id,
      String code,
      String table,
      String customer,
      BigDecimal total,
      Timestamp createdAt,
      String paymentStatus) {}

  public record TableOrderLine(
      String product, int quantity, BigDecimal unitPrice, String note, String kitchenStatus) {}

  public record TableOrder(
      String code, String paymentStatus, BigDecimal total, List<TableOrderLine> items) {}

  public List<TableOrder> forTable(User actor, long tableId) throws SQLException {

    if (actor == null || (!actor.hasPermission("pos.use") && !actor.hasPermission("orders.view")))
      throw new SecurityException("Tài khoản không được xem đơn tại bàn.");

    long restaurantId = tenant(actor);
    List<TableOrder> orders = new ArrayList<>();

    String sql =
        "SELECT o.id,o.order_code,o.status,o.total,COALESCE((SELECT p.status FROM payments p WHERE p.order_id=o.id AND p.restaurant_id=o.restaurant_id ORDER BY p.id DESC LIMIT 1),'') FROM orders o WHERE o.table_id=? AND o.restaurant_id=? AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL)) ORDER BY o.created_at,o.id";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, tableId);
      p.setLong(2, restaurantId);

      try (ResultSet r = p.executeQuery()) {

        while (r.next()) {

          long orderId = r.getLong(1);
          String state = r.getString(3), payment = r.getString(5);

          String paymentLabel =
              "OPEN".equals(state)
                  ? ("PAID".equals(payment) ? "Đã thanh toán" : "Chưa thanh toán")
                  : "REFUNDED".equals(payment) ? "Đã hoàn tiền" : "Đã thanh toán";

          List<TableOrderLine> items = new ArrayList<>();

          try (PreparedStatement lines =
              c.prepareStatement(
                  "SELECT p.name,d.quantity,d.unit_price,d.note,d.kitchen_status FROM order_details d JOIN products p ON p.id=d.product_id AND p.restaurant_id=d.restaurant_id WHERE d.order_id=? AND d.restaurant_id=? ORDER BY d.id")) {

            lines.setLong(1, orderId);
            lines.setLong(2, restaurantId);

            try (ResultSet item = lines.executeQuery()) {
              while (item.next())
                items.add(
                    new TableOrderLine(
                        item.getString(1),
                        item.getInt(2),
                        item.getBigDecimal(3),
                        item.getString(4),
                        item.getString(5)));
            }
          }

          orders.add(
              new TableOrder(r.getString(2), paymentLabel, r.getBigDecimal(4), List.copyOf(items)));
        }
      }
    }

    return orders;
  }

  public long saveDraft(
      User user,
      List<CartLine> lines,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent)
      throws SQLException {

    return saveDraft(user, lines, customerId, tableId, discountPercent, taxPercent, null);
  }

  public long saveDraft(
      User user,
      List<CartLine> lines,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent,
      String promotionCode)
      throws SQLException {

    if (user == null || !user.hasPermission("pos.use"))
      throw new SecurityException("Tài khoản không được sử dụng POS.");
    if (lines == null || lines.isEmpty())
      throw new IllegalArgumentException("Không thể lưu đơn rỗng.");

    if (tableId == 0) throw new IllegalArgumentException("Chọn bàn trước khi lưu đơn chờ.");

    if (discountPercent == null || taxPercent == null)
      throw new IllegalArgumentException("Tỷ lệ giảm giá và thuế là bắt buộc.");

    if (discountPercent.signum() < 0
        || discountPercent.compareTo(BigDecimal.valueOf(100)) > 0
        || taxPercent.signum() < 0
        || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0)
      throw new IllegalArgumentException("Tỷ lệ giảm giá/thuế không hợp lệ.");

    if (discountPercent.signum() > 0
        && !user.hasPermission("discount.apply")
        && (promotionCode == null || promotionCode.isBlank()))
      throw new SecurityException("Tài khoản không được áp dụng giảm giá.");

    long tenant = tenant(user);

    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {

        String tableStatus;
        try (PreparedStatement lock =
            c.prepareStatement(
                "SELECT status FROM dining_tables WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
          lock.setLong(1, tableId);
          lock.setLong(2, tenant);
          try (ResultSet r = lock.executeQuery()) {
            if (!r.next())
              throw new SQLException(
                  "Bàn không tồn tại trong nhà hàng này hoặc đã ngừng hoạt động.");
            tableStatus = r.getString(1);
          }
        }

        if (!"FREE".equals(tableStatus)) {
          if (!"RESERVED".equals(tableStatus)) throw new SQLException("Bàn đã được sử dụng.");
          try (PreparedStatement check =
              c.prepareStatement(
                  "SELECT COUNT(*) FROM reservations r WHERE r.table_id=? AND r.restaurant_id=? AND r.status='SEATED' AND NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=r.table_id AND o.restaurant_id=r.restaurant_id AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL)))")) {
            check.setLong(1, tableId);
            check.setLong(2, tenant);
            try (ResultSet r = check.executeQuery()) {
              if (!r.next() || r.getInt(1) == 0)
                throw new SQLException("Bàn đặt trước chỉ nhận đơn sau khi khách đã đến.");
            }
          }

        } else
          try (PreparedStatement check =
              c.prepareStatement(
                  "SELECT id FROM reservations WHERE table_id=? AND restaurant_id=? AND status='BOOKED' AND reserved_at<DATE_ADD(NOW(),INTERVAL 120 MINUTE) AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>NOW() LIMIT 1")) {
            check.setLong(1, tableId);
            check.setLong(2, tenant);
            try (ResultSet r = check.executeQuery()) {
              if (r.next()) throw new SQLException("Bàn sắp có lịch đặt; hãy chọn bàn khác.");
            }
          }

        if (customerId != 0)
          try (PreparedStatement q =
              c.prepareStatement(
                  "SELECT id FROM customers WHERE id=? AND restaurant_id=? AND active=1")) {
            q.setLong(1, customerId);
            q.setLong(2, tenant);
            try (ResultSet r = q.executeQuery()) {
              if (!r.next()) throw new SQLException("Khách hàng không thuộc nhà hàng này.");
            }
          }

        Map<Long, BigDecimal> prices = new HashMap<>();
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT price,available FROM products WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
          for (CartLine line : lines) {
            if (line == null || line.product() == null || line.quantity() < 1)
              throw new IllegalArgumentException("Giỏ hàng có món hoặc số lượng không hợp lệ.");
            long productId = line.product().id();
            if (prices.containsKey(productId)) continue;
            p.setLong(1, productId);
            p.setLong(2, tenant);
            try (ResultSet r = p.executeQuery()) {
              if (!r.next() || !r.getBoolean(2))
                throw new SQLException("Món không còn kinh doanh trong nhà hàng này.");
              prices.put(productId, r.getBigDecimal(1));
            }
          }
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartLine line : lines)
          subtotal =
              subtotal.add(
                  prices.get(line.product().id()).multiply(BigDecimal.valueOf(line.quantity())));
        BigDecimal appliedRate = discountPercent;
        String appliedCode = null;
        if (promotionCode != null && !promotionCode.isBlank()) {
          PromotionService.Promotion promotion =
              new PromotionService().validate(c, tenant, promotionCode, subtotal);
          appliedRate = promotion.percent();
          appliedCode = promotion.code();
        }
        BigDecimal discount =
            subtotal.multiply(appliedRate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal tax =
            subtotal
                .subtract(discount)
                .multiply(taxPercent)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.subtract(discount).add(tax);

        long id;
        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO orders(restaurant_id,order_code,user_id,customer_id,table_id,status,subtotal,discount,promotion_code,tax_amount,total) VALUES(?,?,?,?,?, 'OPEN',?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
          p.setLong(1, tenant);
          p.setString(
              2, "SP-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT));
          p.setLong(3, user.id());
          if (customerId == 0) p.setNull(4, Types.BIGINT);
          else p.setLong(4, customerId);
          p.setLong(5, tableId);
          p.setBigDecimal(6, subtotal);
          p.setBigDecimal(7, discount);
          p.setString(8, appliedCode);
          p.setBigDecimal(9, tax);
          p.setBigDecimal(10, total);
          p.executeUpdate();
          try (ResultSet k = p.getGeneratedKeys()) {
            if (!k.next()) throw new SQLException("Không tạo được đơn chờ.");
            id = k.getLong(1);
          }
        }

        OrderAuditService.record(
            c,
            tenant,
            id,
            null,
            user.id(),
            "ORDER_CREATED",
            appliedCode == null ? "Open POS order" : "Promotion " + appliedCode);

        for (CartLine line : lines)
          try (PreparedStatement p =
              c.prepareStatement(
                  "INSERT INTO order_details(restaurant_id,order_id,product_id,quantity,unit_price,note) VALUES(?,?,?,?,?,?)")) {
            p.setLong(1, tenant);
            p.setLong(2, id);
            p.setLong(3, line.product().id());
            p.setInt(4, line.quantity());
            p.setBigDecimal(5, prices.get(line.product().id()));
            p.setString(6, line.note());
            p.executeUpdate();
          }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE dining_tables SET status='SERVING' WHERE id=? AND restaurant_id=?")) {
          p.setLong(1, tableId);
          p.setLong(2, tenant);
          p.executeUpdate();
        }
        c.commit();
        return id;

      } catch (Exception e) {
        c.rollback();
        if (e instanceof SQLException sql) throw sql;
        if (e instanceof RuntimeException runtime) throw runtime;
        throw new SQLException(e);

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public List<OpenOrder> list(User actor) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.view"))
      throw new SecurityException("Tài khoản không được xem đơn chờ.");
    long tenant = tenant(actor);
    List<OpenOrder> rows = new ArrayList<>();
    String sql =
        "SELECT o.id,o.order_code,COALESCE(t.table_code,'Mang đi'),COALESCE(c.full_name,'Khách lẻ'),o.total,o.created_at,CASE WHEN o.status='PAID' THEN 'PAID' ELSE 'UNPAID' END FROM orders o LEFT JOIN dining_tables t ON t.id=o.table_id AND t.restaurant_id=o.restaurant_id LEFT JOIN customers c ON c.id=o.customer_id AND c.restaurant_id=o.restaurant_id WHERE o.restaurant_id=? AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL)) ORDER BY o.created_at";
    try (Connection c = Database.getConnection();
        PreparedStatement s = c.prepareStatement(sql)) {
      s.setLong(1, tenant);
      try (ResultSet r = s.executeQuery()) {
        while (r.next())
          rows.add(
              new OpenOrder(
                  r.getLong(1),
                  r.getString(2),
                  r.getString(3),
                  r.getString(4),
                  r.getBigDecimal(5),
                  r.getTimestamp(6),
                  r.getString(7)));
      }
    }
    return rows;
  }

  public void pay(User actor, long orderId, String method) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.view") || !actor.hasPermission("pos.use"))
      throw new SecurityException("Tài khoản không được thanh toán đơn chờ.");
    long tenant = tenant(actor);
    if (!Set.of("CASH", "TRANSFER").contains(method))
      throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ.");
    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {
        long tableId;
        long customerId;
        BigDecimal total;
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT table_id,customer_id,total FROM orders WHERE id=? AND restaurant_id=? AND status='OPEN' FOR UPDATE")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Đơn không còn mở trong nhà hàng này.");
            tableId = r.getLong(1);
            if (r.wasNull()) tableId = 0;
            customerId = r.getLong(2);
            if (r.wasNull()) customerId = 0;
            total = r.getBigDecimal(3);
          }
        }

        String q =
            "SELECT d.product_id,d.quantity,r.ingredient_id,r.quantity FROM order_details d LEFT JOIN recipes r ON r.product_id=d.product_id AND r.restaurant_id=d.restaurant_id WHERE d.order_id=? AND d.restaurant_id=?";
        try (PreparedStatement p = c.prepareStatement(q)) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            while (r.next())
              if (r.getObject(3) != null) {
                long ingredientId = r.getLong(3);
                BigDecimal amount = r.getBigDecimal(4).multiply(BigDecimal.valueOf(r.getInt(2)));
                try (PreparedStatement u =
                    c.prepareStatement(
                        "UPDATE ingredients SET quantity=quantity-? WHERE id=? AND restaurant_id=? AND quantity>=? AND active=1")) {
                  u.setBigDecimal(1, amount);
                  u.setLong(2, ingredientId);
                  u.setLong(3, tenant);
                  u.setBigDecimal(4, amount);
                  if (u.executeUpdate() != 1)
                    throw new SQLException("Không đủ tồn kho để thanh toán đơn chờ.");
                }
                try (PreparedStatement tx =
                    c.prepareStatement(
                        "INSERT INTO inventory_transactions(restaurant_id,ingredient_id,kind,quantity,reference_type,reference_id,user_id) VALUES(?,?,'OUT',?,'ORDER',?,?)")) {
                  tx.setLong(1, tenant);
                  tx.setLong(2, ingredientId);
                  tx.setBigDecimal(3, amount);
                  tx.setLong(4, orderId);
                  tx.setLong(5, actor.id());
                  tx.executeUpdate();
                }
              }
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET status='PAID',paid_at=NOW() WHERE id=? AND restaurant_id=? AND status='OPEN'")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được xử lý.");
        }

        OrderAuditService.record(
            c,
            tenant,
            orderId,
            null,
            actor.id(),
            "PAYMENT_COMPLETED",
            method + " " + total.toPlainString());

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO payments(restaurant_id,order_id,user_id,method,amount,status,paid_at) VALUES(?,?,?,?,?,'PAID',NOW())")) {
          p.setLong(1, tenant);
          p.setLong(2, orderId);
          p.setLong(3, actor.id());
          p.setString(4, method);
          p.setBigDecimal(5, total);
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO invoices(restaurant_id,order_id,invoice_code,issued_at) VALUES(?,?,?,NOW())")) {
          p.setLong(1, tenant);
          p.setLong(2, orderId);
          p.setString(3, "HD-" + orderId);
          p.executeUpdate();
        }

        if (customerId != 0) {
          int pts = total.divideToIntegralValue(BigDecimal.valueOf(10000)).intValue();
          if (pts > 0) {
            try (PreparedStatement p =
                c.prepareStatement(
                    "UPDATE customers SET loyalty_points=loyalty_points+? WHERE id=? AND restaurant_id=?")) {
              p.setInt(1, pts);
              p.setLong(2, customerId);
              p.setLong(3, tenant);
              if (p.executeUpdate() != 1)
                throw new SQLException("Khách không thuộc nhà hàng hiện tại.");
            }
            try (PreparedStatement p =
                c.prepareStatement(
                    "INSERT INTO loyalty_transactions(restaurant_id,customer_id,order_id,points) VALUES(?,?,?,?)")) {
              p.setLong(1, tenant);
              p.setLong(2, customerId);
              p.setLong(3, orderId);
              p.setInt(4, pts);
              p.executeUpdate();
            }
          }
        }

        c.commit();

      } catch (Exception e) {
        c.rollback();
        if (e instanceof SQLException sql) throw sql;
        if (e instanceof RuntimeException runtime) throw runtime;
        throw new SQLException(e);

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void complete(User actor, long orderId) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.view"))
      throw new SecurityException("Tài khoản không được hoàn tất đơn.");
    long tenant = tenant(actor);
    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {
        long tableId;
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT table_id FROM orders WHERE id=? AND restaurant_id=? AND status='PAID' AND completed_at IS NULL FOR UPDATE")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Chỉ đơn đã thanh toán mới có thể hoàn tất.");
            tableId = r.getLong(1);
            if (r.wasNull()) tableId = 0;
          }
        }
        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET completed_at=NOW() WHERE id=? AND restaurant_id=? AND status='PAID' AND completed_at IS NULL")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được hoàn tất.");
        }
        OrderAuditService.record(
            c, tenant, orderId, null, actor.id(), "ORDER_COMPLETED", "Customer has left");
        if (tableId != 0)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='FREE' WHERE id=? AND restaurant_id=? AND NOT EXISTS(SELECT 1 FROM orders WHERE table_id=? AND restaurant_id=? AND (status='OPEN' OR (status='PAID' AND completed_at IS NULL))) AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND restaurant_id=? AND status='SEATED')")) {
            p.setLong(1, tableId);
            p.setLong(2, tenant);
            p.setLong(3, tableId);
            p.setLong(4, tenant);
            p.setLong(5, tableId);
            p.setLong(6, tenant);
            p.executeUpdate();
          }
        c.commit();

      } catch (SQLException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void transfer(User actor, long orderId, long targetTableId) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.transfer"))
      throw new SecurityException("Tài khoản không được chuyển bàn.");
    long tenant = tenant(actor);
    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {
        long oldTable;
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT table_id FROM orders WHERE id=? AND restaurant_id=? AND status='OPEN' FOR UPDATE")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Đơn không còn mở.");
            oldTable = r.getLong(1);
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT status FROM dining_tables WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
          p.setLong(1, targetTableId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next() || !"FREE".equals(r.getString(1)))
              throw new SQLException("Bàn đích không trống trong nhà hàng này.");
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT id FROM reservations WHERE table_id=? AND restaurant_id=? AND status='BOOKED' AND reserved_at<DATE_ADD(NOW(),INTERVAL 120 MINUTE) AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>NOW() LIMIT 1")) {
          p.setLong(1, targetTableId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (r.next()) throw new SQLException("Bàn đích sắp có lịch đặt.");
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET table_id=? WHERE id=? AND restaurant_id=? AND status='OPEN'")) {
          p.setLong(1, targetTableId);
          p.setLong(2, orderId);
          p.setLong(3, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được xử lý.");
        }

        OrderAuditService.record(
            c,
            tenant,
            orderId,
            null,
            actor.id(),
            "TABLE_TRANSFERRED",
            "Target table " + targetTableId);

        if (oldTable != 0)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='FREE' WHERE id=? AND restaurant_id=? AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND restaurant_id=? AND status='SEATED')")) {
            p.setLong(1, oldTable);
            p.setLong(2, tenant);
            p.setLong(3, oldTable);
            p.setLong(4, tenant);
            p.executeUpdate();
          }
        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE dining_tables SET status='SERVING' WHERE id=? AND restaurant_id=?")) {
          p.setLong(1, targetTableId);
          p.setLong(2, tenant);
          p.executeUpdate();
        }
        c.commit();

      } catch (SQLException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void cancel(User actor, long orderId, String reason) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.cancel"))
      throw new SecurityException("Tài khoản không được hủy đơn chờ.");
    long tenant = tenant(actor);
    if (reason == null || reason.isBlank())
      throw new IllegalArgumentException("Cần nhập lý do hủy đơn.");
    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {
        long tableId;
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT table_id FROM orders WHERE id=? AND restaurant_id=? AND status='OPEN' FOR UPDATE")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Đơn không còn mở.");
            tableId = r.getLong(1);
            if (r.wasNull()) tableId = 0;
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET status='CANCELLED' WHERE id=? AND restaurant_id=? AND status='OPEN'")) {
          p.setLong(1, orderId);
          p.setLong(2, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được xử lý.");
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO order_cancellations(restaurant_id,order_id,user_id,reason,cancelled_at) VALUES(?,?,?,?,NOW())")) {
          p.setLong(1, tenant);
          p.setLong(2, orderId);
          p.setLong(3, actor.id());
          p.setString(4, reason.trim());
          p.executeUpdate();
        }

        OrderAuditService.record(
            c, tenant, orderId, null, actor.id(), "ORDER_CANCELLED", reason.trim());

        if (tableId != 0)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='FREE' WHERE id=? AND restaurant_id=? AND NOT EXISTS(SELECT 1 FROM orders WHERE table_id=? AND restaurant_id=? AND (status='OPEN' OR (status='PAID' AND completed_at IS NULL))) AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND restaurant_id=? AND status='SEATED')")) {
            p.setLong(1, tableId);
            p.setLong(2, tenant);
            p.setLong(3, tableId);
            p.setLong(4, tenant);
            p.setLong(5, tableId);
            p.setLong(6, tenant);
            p.executeUpdate();
          }
        c.commit();

      } catch (SQLException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  public void merge(User actor, long sourceId, long targetId) throws SQLException {
    if (actor == null || !actor.hasPermission("orders.transfer"))
      throw new SecurityException("Tài khoản không được gộp đơn.");
    long tenant = tenant(actor);
    if (sourceId == targetId) throw new IllegalArgumentException("Chọn hai đơn khác nhau.");
    try (Connection c = Database.getConnection()) {
      c.setAutoCommit(false);
      try {
        Map<Long, Long> table = new HashMap<>();
        Map<Long, Long> customer = new HashMap<>();
        Map<Long, BigDecimal[]> totals = new HashMap<>();
        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT id,status,table_id,customer_id,subtotal,discount,tax_amount,total FROM orders WHERE id IN (?,?) AND restaurant_id=? FOR UPDATE")) {
          p.setLong(1, sourceId);
          p.setLong(2, targetId);
          p.setLong(3, tenant);
          try (ResultSet r = p.executeQuery()) {
            while (r.next()) {
              if (!"OPEN".equals(r.getString(2)))
                throw new SQLException("Chỉ gộp được đơn đang mở.");
              table.put(r.getLong(1), r.getLong(3));
              long cust = r.getLong(4);
              if (!r.wasNull()) customer.put(r.getLong(1), cust);
              totals.put(
                  r.getLong(1),
                  new BigDecimal[] {
                    r.getBigDecimal(5), r.getBigDecimal(6), r.getBigDecimal(7), r.getBigDecimal(8)
                  });
            }
          }
        }
        if (totals.size() != 2) throw new SQLException("Không tìm thấy đủ hai đơn trong nhà hàng.");
        Long sc = customer.get(sourceId), tc = customer.get(targetId);
        if (sc != null && tc != null && !sc.equals(tc))
          throw new SQLException("Không thể gộp đơn của hai khách hàng khác nhau.");
        BigDecimal[] a = totals.get(targetId), b = totals.get(sourceId);

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE order_details SET order_id=? WHERE order_id=? AND restaurant_id=?")) {
          p.setLong(1, targetId);
          p.setLong(2, sourceId);
          p.setLong(3, tenant);
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET subtotal=?,discount=?,tax_amount=?,total=?,customer_id=? WHERE id=? AND restaurant_id=? AND status='OPEN'")) {
          for (int i = 0; i < 4; i++) p.setBigDecimal(i + 1, a[i].add(b[i]));
          if (tc == null && sc != null) p.setLong(5, sc);
          else if (tc == null) p.setNull(5, Types.BIGINT);
          else p.setLong(5, tc);
          p.setLong(6, targetId);
          p.setLong(7, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đích đã thay đổi.");
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET status='CANCELLED' WHERE id=? AND restaurant_id=? AND status='OPEN'")) {
          p.setLong(1, sourceId);
          p.setLong(2, tenant);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn nguồn đã thay đổi.");
        }
        long from = table.getOrDefault(sourceId, 0L), to = table.getOrDefault(targetId, 0L);
        if (from != 0 && from != to)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='FREE' WHERE id=? AND restaurant_id=? AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND restaurant_id=? AND status='SEATED')")) {
            p.setLong(1, from);
            p.setLong(2, tenant);
            p.setLong(3, from);
            p.setLong(4, tenant);
            p.executeUpdate();
          }
        if (to != 0)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='SERVING' WHERE id=? AND restaurant_id=?")) {
            p.setLong(1, to);
            p.setLong(2, tenant);
            p.executeUpdate();
          }
        c.commit();

        OrderAuditService.record(
            c,
            tenant,
            sourceId,
            targetId,
            actor.id(),
            "ORDER_MERGED",
            "Merged into order " + targetId);

      } catch (SQLException e) {
        c.rollback();
        throw e;

      } finally {
        c.setAutoCommit(true);
      }
    }
  }
}
