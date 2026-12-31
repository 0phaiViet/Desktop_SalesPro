package vn.salespro.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import vn.salespro.config.Database;
import vn.salespro.model.CartLine;
import vn.salespro.model.User;

public class SalesService {

  public long checkout(
      User user, List<CartLine> lines, String paymentMethod, long customerId, long tableId)
      throws SQLException {

    return checkout(user, lines, paymentMethod, customerId, tableId, BigDecimal.ZERO);
  }

  public long checkout(
      User user,
      List<CartLine> lines,
      String paymentMethod,
      long customerId,
      long tableId,
      BigDecimal discountPercent)
      throws SQLException {

    return checkout(
        user, lines, paymentMethod, customerId, tableId, discountPercent, BigDecimal.ZERO);
  }

  public long checkout(
      User user,
      List<CartLine> lines,
      String paymentMethod,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent)
      throws SQLException {

    return checkout(
        user, lines, paymentMethod, customerId, tableId, discountPercent, taxPercent, 0);
  }

  public long checkout(
      User user,
      List<CartLine> lines,
      String paymentMethod,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent,
      int redeemPoints)
      throws SQLException {

    return checkout(
        user,
        lines,
        paymentMethod,
        customerId,
        tableId,
        discountPercent,
        taxPercent,
        redeemPoints,
        null);
  }

  public long checkout(
      User user,
      List<CartLine> lines,
      String paymentMethod,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent,
      int redeemPoints,
      String promotionCode)
      throws SQLException {

    return checkout(
        user,
        lines,
        paymentMethod,
        customerId,
        tableId,
        discountPercent,
        taxPercent,
        redeemPoints,
        promotionCode,
        null);
  }

  public long checkout(
      User user,
      List<CartLine> lines,
      String paymentMethod,
      long customerId,
      long tableId,
      BigDecimal discountPercent,
      BigDecimal taxPercent,
      int redeemPoints,
      String promotionCode,
      String paymentReference)
      throws SQLException {

    if (user == null) throw new IllegalArgumentException("Phiên đăng nhập không hợp lệ.");

    if (lines == null || lines.isEmpty())
      throw new IllegalArgumentException("Không thể thanh toán đơn hàng rỗng.");

    if (!user.hasPermission("pos.use"))
      throw new SecurityException("Tài khoản không được sử dụng POS.");

    if (!Set.of("CASH", "TRANSFER").contains(paymentMethod))
      throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ.");

    if (discountPercent == null
        || discountPercent.signum() < 0
        || discountPercent.compareTo(BigDecimal.valueOf(100)) > 0)
      throw new IllegalArgumentException("Giảm giá phải nằm trong khoảng 0–100%.");

    if (discountPercent.signum() > 0
        && !user.hasPermission("discount.apply")
        && (promotionCode == null || promotionCode.isBlank()))
      throw new SecurityException("Tài khoản không được áp dụng giảm giá.");

    if (taxPercent == null
        || taxPercent.signum() < 0
        || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0)
      throw new IllegalArgumentException("Thuế suất phải nằm trong khoảng 0–100%.");

    if (redeemPoints < 0) throw new IllegalArgumentException("Điểm đổi không được âm.");

    if (redeemPoints > 0 && customerId == 0)
      throw new IllegalArgumentException("Chọn khách hàng trước khi đổi điểm.");

    long tenantId = requireTenant(user);

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        if (tableId != 0) validateCheckoutTable(c, tenantId, tableId);

        Map<Long, BigDecimal> prices = lockProductPrices(c, tenantId, lines);

        BigDecimal subtotal = subtotal(lines, prices);

        BigDecimal appliedRate = discountPercent;
        String appliedCode = null;

        if (promotionCode != null && !promotionCode.isBlank()) {
          PromotionService.Promotion promotion =
              new PromotionService().validate(c, tenantId, promotionCode, subtotal);
          appliedRate = promotion.percent();
          appliedCode = promotion.code();
        }

        BigDecimal discount =
            subtotal
                .multiply(appliedRate)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                .add(BigDecimal.valueOf(redeemPoints).multiply(BigDecimal.valueOf(100)));

        if (discount.compareTo(subtotal) > 0)
          throw new IllegalArgumentException("Giảm giá và điểm đổi vượt quá tạm tính.");

        BigDecimal tax =
            subtotal
                .subtract(discount)
                .multiply(taxPercent)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);

        BigDecimal total = subtotal.subtract(discount).add(tax);

        if (customerId != 0) validateCustomer(c, tenantId, customerId);

        if (redeemPoints > 0) reserveLoyalty(c, tenantId, customerId, redeemPoints);

        long orderId =
            createPaidOrder(
                c,
                user,
                tenantId,
                customerId,
                tableId,
                subtotal,
                discount,
                tax,
                total,
                appliedCode,
                paymentReference);

        OrderAuditService.record(
            c,
            tenantId,
            orderId,
            null,
            user.id(),
            "ORDER_CREATED",
            appliedCode == null ? "POS checkout" : "Promotion " + appliedCode);

        for (CartLine line : lines) {

          insertOrderLine(c, tenantId, orderId, line, prices.get(line.product().id()));

          consumeRecipe(c, tenantId, user.id(), orderId, line);
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO payments(restaurant_id,order_id,user_id,method,amount,status,paid_at) VALUES(?,?,?,?,?,'PAID',NOW())")) {

          p.setLong(1, tenantId);
          p.setLong(2, orderId);
          p.setLong(3, user.id());
          p.setString(4, paymentMethod);
          p.setBigDecimal(5, total);
          p.executeUpdate();

          OrderAuditService.record(
              c,
              tenantId,
              orderId,
              null,
              user.id(),
              "PAYMENT_COMPLETED",
              paymentMethod + " " + total.toPlainString());
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO invoices(restaurant_id,order_id,invoice_code,issued_at) VALUES(?,?,?,NOW())")) {

          p.setLong(1, tenantId);
          p.setLong(2, orderId);
          p.setString(3, "HD-" + orderId);
          p.executeUpdate();
        }

        if (redeemPoints > 0) recordRedeemedPoints(c, tenantId, customerId, orderId, redeemPoints);

        if (customerId != 0) awardLoyalty(c, tenantId, customerId, orderId, total);

        if (tableId != 0)
          try (PreparedStatement p =
              c.prepareStatement(
                  "UPDATE dining_tables SET status='FREE' WHERE id=? AND restaurant_id=? AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND restaurant_id=? AND status='SEATED')")) {

            p.setLong(1, tableId);
            p.setLong(2, tenantId);
            p.setLong(3, tableId);
            p.setLong(4, tenantId);
            p.executeUpdate();
          }

        c.commit();

        return orderId;

      } catch (Exception ex) {

        c.rollback();

        if (ex instanceof SQLException sql) throw sql;

        if (ex instanceof RuntimeException runtime) throw runtime;

        throw new SQLException(ex);

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  private long createPaidOrder(
      Connection c,
      User user,
      long tenantId,
      long customerId,
      long tableId,
      BigDecimal subtotal,
      BigDecimal discount,
      BigDecimal tax,
      BigDecimal total,
      String promotionCode,
      String paymentReference)
      throws SQLException {

    String sql =
        "INSERT INTO orders(restaurant_id,order_code,user_id,customer_id,table_id,status,subtotal,discount,promotion_code,tax_amount,total,paid_at,completed_at) VALUES(?,?,?,?,?, 'PAID',?,?,?,?,?,NOW(),NOW())";

    try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

      String code =
          paymentReference == null || paymentReference.isBlank()
              ? "SP-"
                  + UUID.randomUUID().toString().substring(0, 12).toUpperCase(java.util.Locale.ROOT)
              : paymentReference;

      p.setLong(1, tenantId);
      p.setString(2, code);
      p.setLong(3, user.id());

      if (customerId == 0) p.setNull(4, Types.BIGINT);
      else p.setLong(4, customerId);

      if (tableId == 0) p.setNull(5, Types.BIGINT);
      else p.setLong(5, tableId);

      p.setBigDecimal(6, subtotal);
      p.setBigDecimal(7, discount);
      p.setString(8, promotionCode);
      p.setBigDecimal(9, tax);
      p.setBigDecimal(10, total);
      p.executeUpdate();

      try (ResultSet keys = p.getGeneratedKeys()) {
        if (!keys.next()) throw new SQLException("Không tạo được mã đơn hàng.");
        return keys.getLong(1);
      }
    }
  }

  private void validateCheckoutTable(Connection c, long tenantId, long tableId)
      throws SQLException {

    String status;
    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT status FROM dining_tables WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
      p.setLong(1, tableId);
      p.setLong(2, tenantId);
      try (ResultSet r = p.executeQuery()) {
        if (!r.next())
          throw new SQLException("Bàn không tồn tại trong nhà hàng này hoặc đã ngừng hoạt động.");
        status = r.getString(1);
      }
    }

    if ("FREE".equals(status)) {
      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT id FROM reservations WHERE table_id=? AND restaurant_id=? AND status='BOOKED' AND reserved_at<DATE_ADD(NOW(),INTERVAL 120 MINUTE) AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>NOW() LIMIT 1")) {
        p.setLong(1, tableId);
        p.setLong(2, tenantId);
        try (ResultSet r = p.executeQuery()) {
          if (r.next()) throw new SQLException("Bàn sắp có lịch đặt; hãy chọn bàn khác.");
        }
      }
      return;
    }

    if ("RESERVED".equals(status)) {
      try (PreparedStatement p =
          c.prepareStatement(
              "SELECT id FROM reservations r WHERE r.table_id=? AND r.restaurant_id=? AND r.status='SEATED' AND NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=r.table_id AND o.restaurant_id=r.restaurant_id AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL))) LIMIT 1")) {
        p.setLong(1, tableId);
        p.setLong(2, tenantId);
        try (ResultSet r = p.executeQuery()) {
          if (r.next()) return;
        }
      }
    }

    throw new SQLException("Bàn hiện không thể nhận đơn.");
  }

  private void insertOrderLine(
      Connection c, long tenantId, long orderId, CartLine line, BigDecimal price)
      throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO order_details(restaurant_id,order_id,product_id,quantity,unit_price,note) VALUES(?,?,?,?,?,?)")) {

      p.setLong(1, tenantId);
      p.setLong(2, orderId);
      p.setLong(3, line.product().id());
      p.setInt(4, line.quantity());

      p.setBigDecimal(5, price);
      p.setString(6, line.note());
      p.executeUpdate();
    }
  }

  private Map<Long, BigDecimal> lockProductPrices(Connection c, long tenantId, List<CartLine> lines)
      throws SQLException {

    Map<Long, BigDecimal> prices = new java.util.HashMap<>();

    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT price,available FROM products WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {

      for (CartLine line : lines) {
        if (line == null || line.product() == null || line.quantity() < 1)
          throw new IllegalArgumentException("Giỏ hàng có món hoặc số lượng không hợp lệ.");
        long id = line.product().id();
        if (prices.containsKey(id)) continue;
        p.setLong(1, id);
        p.setLong(2, tenantId);
        try (ResultSet r = p.executeQuery()) {
          if (!r.next()) throw new SQLException("Món không còn kinh doanh tại nhà hàng này.");
          if (!r.getBoolean(2))
            throw new SQLException("Món đang tạm ngừng bán: " + line.product().name());
          prices.put(id, r.getBigDecimal(1));
        }
      }
    }

    return prices;
  }

  private BigDecimal subtotal(List<CartLine> lines, Map<Long, BigDecimal> prices) {
    BigDecimal total = BigDecimal.ZERO;
    for (CartLine line : lines)
      total =
          total.add(prices.get(line.product().id()).multiply(BigDecimal.valueOf(line.quantity())));
    return total;
  }

  private void consumeRecipe(Connection c, long tenantId, long userId, long orderId, CartLine line)
      throws SQLException {

    String recipeSql =
        "SELECT ingredient_id,quantity FROM recipes WHERE product_id=? AND restaurant_id=?";

    try (PreparedStatement recipe = c.prepareStatement(recipeSql)) {

      recipe.setLong(1, line.product().id());
      recipe.setLong(2, tenantId);

      try (ResultSet r = recipe.executeQuery()) {

        while (r.next()) {

          BigDecimal amount = r.getBigDecimal(2).multiply(BigDecimal.valueOf(line.quantity()));

          try (PreparedStatement update =
              c.prepareStatement(
                  "UPDATE ingredients SET quantity=quantity-? WHERE id=? AND restaurant_id=? AND quantity>=? AND active=1")) {

            update.setBigDecimal(1, amount);
            update.setLong(2, r.getLong(1));
            update.setLong(3, tenantId);
            update.setBigDecimal(4, amount);

            if (update.executeUpdate() != 1)
              throw new SQLException("Không đủ tồn kho nguyên liệu để thanh toán.");
          }

          inventoryEntry(c, tenantId, r.getLong(1), "OUT", amount, "ORDER", orderId, userId);
        }
      }
    }
  }

  private void awardLoyalty(
      Connection c, long tenantId, long customerId, long orderId, BigDecimal total)
      throws SQLException {

    int points = total.divideToIntegralValue(BigDecimal.valueOf(10_000)).intValue();

    if (points <= 0) return;

    try (PreparedStatement p =
        c.prepareStatement(
            "UPDATE customers SET loyalty_points=loyalty_points+? WHERE id=? AND restaurant_id=? AND active=1")) {

      p.setInt(1, points);
      p.setLong(2, customerId);
      p.setLong(3, tenantId);

      if (p.executeUpdate() != 1) throw new SQLException("Khách hàng không còn hoạt động.");
    }

    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO loyalty_transactions(restaurant_id,customer_id,order_id,points) VALUES(?,?,?,?)")) {

      p.setLong(1, tenantId);
      p.setLong(2, customerId);
      p.setLong(3, orderId);
      p.setInt(4, points);
      p.executeUpdate();
    }
  }

  private void reserveLoyalty(Connection c, long tenantId, long customerId, int points)
      throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT loyalty_points FROM customers WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
      p.setLong(1, customerId);
      p.setLong(2, tenantId);
      try (ResultSet r = p.executeQuery()) {
        if (!r.next()) throw new SQLException("Không tìm thấy khách hàng.");
        if (r.getInt(1) < points) throw new SQLException("Khách hàng không đủ điểm để đổi.");
      }
    }

    try (PreparedStatement p =
        c.prepareStatement(
            "UPDATE customers SET loyalty_points=loyalty_points-? WHERE id=? AND restaurant_id=?")) {
      p.setInt(1, points);
      p.setLong(2, customerId);
      p.setLong(3, tenantId);
      p.executeUpdate();
    }
  }

  private void recordRedeemedPoints(
      Connection c, long tenantId, long customerId, long orderId, int points) throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO loyalty_transactions(restaurant_id,customer_id,order_id,points) VALUES(?,?,?,?)")) {
      p.setLong(1, tenantId);
      p.setLong(2, customerId);
      p.setLong(3, orderId);
      p.setInt(4, -points);
      p.executeUpdate();
    }
  }

  public void refund(User actor, long orderId, String reason) throws SQLException {

    if (actor == null
        || "STAFF".equals(actor.role())
        || !Set.of("ADMIN", "MANAGER").contains(actor.role())
        || !actor.hasPermission("refunds.manage"))
      throw new SecurityException("Chỉ ADMIN hoặc MANAGER có quyền hoàn tiền.");

    if (reason == null || reason.isBlank())
      throw new IllegalArgumentException("Cần nhập lý do hoàn tiền.");

    long tenantId = requireTenant(actor);

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        Long customerId = null;

        BigDecimal refundAmount;

        try (PreparedStatement lock =
            c.prepareStatement(
                "SELECT status,customer_id,total FROM orders WHERE id=? AND restaurant_id=? FOR UPDATE")) {

          lock.setLong(1, orderId);
          lock.setLong(2, tenantId);

          try (ResultSet r = lock.executeQuery()) {

            if (!r.next()) throw new SQLException("Không tìm thấy đơn hàng.");

            if (!"PAID".equals(r.getString(1)))
              throw new SQLException("Đơn hàng này không còn ở trạng thái đã thanh toán.");

            long customer = r.getLong(2);
            if (!r.wasNull()) customerId = customer;

            refundAmount = r.getBigDecimal(3);
          }
        }

        String q =
            "SELECT d.product_id,d.quantity,r.ingredient_id,r.quantity FROM order_details d LEFT JOIN recipes r ON r.product_id=d.product_id AND r.restaurant_id=d.restaurant_id WHERE d.order_id=? AND d.restaurant_id=?";

        try (PreparedStatement p = c.prepareStatement(q)) {

          p.setLong(1, orderId);
          p.setLong(2, tenantId);

          try (ResultSet r = p.executeQuery()) {

            while (r.next())
              if (r.getObject(3) != null) {

                long ingredientId = r.getLong(3);

                BigDecimal amount = r.getBigDecimal(4).multiply(BigDecimal.valueOf(r.getInt(2)));

                try (PreparedStatement update =
                    c.prepareStatement(
                        "UPDATE ingredients SET quantity=quantity+? WHERE id=? AND restaurant_id=?")) {

                  update.setBigDecimal(1, amount);
                  update.setLong(2, ingredientId);
                  update.setLong(3, tenantId);
                  if (update.executeUpdate() != 1)
                    throw new SQLException("Nguyên liệu đơn hàng không thuộc nhà hàng.");
                }

                inventoryEntry(
                    c, tenantId, ingredientId, "IN", amount, "REFUND", orderId, actor.id());
              }
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE orders SET status='REFUNDED' WHERE id=? AND restaurant_id=? AND status='PAID'")) {

          p.setLong(1, orderId);
          p.setLong(2, tenantId);
          if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được xử lý ở nơi khác.");
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE payments SET status='REFUNDED' WHERE order_id=? AND restaurant_id=? AND status='PAID'")) {

          p.setLong(1, orderId);
          p.setLong(2, tenantId);
          p.executeUpdate();
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO refunds(restaurant_id,order_id,user_id,amount,reason,refunded_at) VALUES(?,?,?,?,?,NOW())")) {

          p.setLong(1, tenantId);
          p.setLong(2, orderId);
          p.setLong(3, actor.id());
          p.setBigDecimal(4, refundAmount);
          p.setString(5, reason.trim());
          p.executeUpdate();

          OrderAuditService.record(
              c, tenantId, orderId, null, actor.id(), "REFUND_COMPLETED", reason.trim());
        }

        if (customerId != null) reverseLoyalty(c, tenantId, orderId, customerId);

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE dining_tables t JOIN orders o ON o.table_id=t.id AND o.restaurant_id=t.restaurant_id SET t.status='FREE' WHERE o.id=? AND o.restaurant_id=?")) {

          p.setLong(1, orderId);
          p.setLong(2, tenantId);
          p.executeUpdate();
        }

        c.commit();

      } catch (Exception ex) {

        c.rollback();

        if (ex instanceof SQLException sql) throw sql;

        if (ex instanceof RuntimeException runtime) throw runtime;

        throw new SQLException(ex);

      } finally {
        c.setAutoCommit(true);
      }
    }
  }

  private void reverseLoyalty(Connection c, long tenantId, long orderId, long customerId)
      throws SQLException {

    try (PreparedStatement q =
        c.prepareStatement(
            "SELECT COALESCE(SUM(points),0) FROM loyalty_transactions WHERE order_id=? AND restaurant_id=?")) {

      q.setLong(1, orderId);
      q.setLong(2, tenantId);

      try (ResultSet r = q.executeQuery()) {
        r.next();
        int points = r.getInt(1);

        if (points != 0) {

          try (PreparedStatement update =
              c.prepareStatement(
                  "UPDATE customers SET loyalty_points=GREATEST(0,loyalty_points-?) WHERE id=? AND restaurant_id=?")) {
            update.setInt(1, points);
            update.setLong(2, customerId);
            update.setLong(3, tenantId);
            update.executeUpdate();
          }

          try (PreparedStatement insert =
              c.prepareStatement(
                  "INSERT INTO loyalty_transactions(restaurant_id,customer_id,order_id,points) VALUES(?,?,?,?)")) {
            insert.setLong(1, tenantId);
            insert.setLong(2, customerId);
            insert.setLong(3, orderId);
            insert.setInt(4, -points);
            insert.executeUpdate();
          }
        }
      }
    }
  }

  private void inventoryEntry(
      Connection c,
      long tenantId,
      long ingredientId,
      String kind,
      BigDecimal amount,
      String reference,
      long referenceId,
      long userId)
      throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "INSERT INTO inventory_transactions(restaurant_id,ingredient_id,kind,quantity,reference_type,reference_id,user_id) VALUES(?,?,?,?,?,?,?)")) {

      p.setLong(1, tenantId);
      p.setLong(2, ingredientId);
      p.setString(3, kind);
      p.setBigDecimal(4, amount);
      p.setString(5, reference);

      p.setLong(6, referenceId);
      p.setLong(7, userId);
      p.executeUpdate();
    }
  }

  private long requireTenant(User actor) {

    if (actor.isSuperAdmin() || actor.restaurantId() == null)
      throw new SecurityException("Thao tác POS cần tài khoản thuộc nhà hàng.");

    return actor.restaurantId();
  }

  private void validateCustomer(Connection c, long tenantId, long customerId) throws SQLException {

    try (PreparedStatement p =
        c.prepareStatement(
            "SELECT id FROM customers WHERE id=? AND restaurant_id=? AND active=1 FOR UPDATE")) {
      p.setLong(1, customerId);
      p.setLong(2, tenantId);
      try (ResultSet r = p.executeQuery()) {
        if (!r.next()) throw new SQLException("Khách hàng không thuộc nhà hàng hiện tại.");
      }
    }
  }
}
