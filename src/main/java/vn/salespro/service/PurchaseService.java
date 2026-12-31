package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.util.List;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class PurchaseService {

  public record Line(long ingredientId, BigDecimal quantity, BigDecimal unitCost) {}

  public record Choice(long id, String name) {}

  public List<Choice> suppliers(User actor) throws SQLException {
    return choices(
        actor, "SELECT id,name FROM suppliers WHERE restaurant_id=? AND active=1 ORDER BY name");
  }

  public List<Choice> ingredients(User actor) throws SQLException {
    return choices(
        actor, "SELECT id,name FROM ingredients WHERE restaurant_id=? AND active=1 ORDER BY name");
  }

  private List<Choice> choices(User actor, String sql) throws SQLException {

    var result = new java.util.ArrayList<Choice>();

    try (Connection c = Database.getConnection();
        PreparedStatement s = c.prepareStatement(sql)) {
      s.setLong(1, tenant(actor));
      try (ResultSet r = s.executeQuery()) {

        while (r.next()) result.add(new Choice(r.getLong(1), r.getString(2)));
      }
    }

    return result;
  }

  public long receive(User actor, long supplierId, List<Line> lines) throws SQLException {

    if (actor == null || !actor.hasPermission("purchases.manage"))
      throw new SecurityException("Tài khoản không được nhập hàng.");

    long tenant = tenant(actor);

    if (lines == null || lines.isEmpty())
      throw new IllegalArgumentException("Phiếu nhập cần ít nhất một nguyên liệu.");

    for (Line line : lines)
      if (line.quantity() == null
          || line.quantity().signum() <= 0
          || line.unitCost() == null
          || line.unitCost().signum() < 0)
        throw new IllegalArgumentException("Số lượng phải lớn hơn 0 và giá nhập không được âm.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        long purchaseId;

        try (PreparedStatement p =
            c.prepareStatement(
                "SELECT id FROM suppliers WHERE id=? AND restaurant_id=? AND active=1")) {
          p.setLong(1, supplierId);
          p.setLong(2, tenant);
          try (ResultSet r = p.executeQuery()) {
            if (!r.next()) throw new SQLException("Nhà cung cấp không thuộc nhà hàng này.");
          }
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO purchase_orders(restaurant_id,supplier_id,user_id,status) VALUES(?,?,?,'RECEIVED')",
                Statement.RETURN_GENERATED_KEYS)) {

          p.setLong(1, tenant);
          p.setLong(2, supplierId);
          p.setLong(3, actor.id());
          p.executeUpdate();

          try (ResultSet keys = p.getGeneratedKeys()) {
            if (!keys.next()) throw new SQLException("Không tạo được phiếu nhập.");
            purchaseId = keys.getLong(1);
          }
        }

        for (Line line : lines) {

          try (PreparedStatement p =
              c.prepareStatement(
                  "INSERT INTO purchase_order_details(restaurant_id,purchase_order_id,ingredient_id,quantity,unit_cost) SELECT ?,?,id,?,? FROM ingredients WHERE id=? AND restaurant_id=? AND active=1")) {

            p.setLong(1, tenant);
            p.setLong(2, purchaseId);
            p.setBigDecimal(3, line.quantity());
            p.setBigDecimal(4, line.unitCost());
            p.setLong(5, line.ingredientId());
            p.setLong(6, tenant);
            if (p.executeUpdate() != 1)
              throw new SQLException("Nguyên liệu không thuộc nhà hàng hiện tại.");
          }

          String update =
              "UPDATE ingredients SET unit_cost=CASE WHEN quantity+?=0 THEN ? ELSE (quantity*unit_cost+?*?)/(quantity+?) END,quantity=quantity+? WHERE id=? AND restaurant_id=? AND active=1";

          try (PreparedStatement p = c.prepareStatement(update)) {

            p.setBigDecimal(1, line.quantity());
            p.setBigDecimal(2, line.unitCost());
            p.setBigDecimal(3, line.quantity());

            p.setBigDecimal(4, line.unitCost());
            p.setBigDecimal(5, line.quantity());
            p.setBigDecimal(6, line.quantity());
            p.setLong(7, line.ingredientId());
            p.setLong(8, tenant);

            if (p.executeUpdate() != 1)
              throw new SQLException("Không tìm thấy nguyên liệu mã " + line.ingredientId());
          }

          try (PreparedStatement p =
              c.prepareStatement(
                  "INSERT INTO inventory_transactions(restaurant_id,ingredient_id,kind,quantity,reference_type,reference_id,user_id) VALUES(?,?, 'IN',?,'PURCHASE',?,?)")) {

            p.setLong(1, tenant);
            p.setLong(2, line.ingredientId());
            p.setBigDecimal(3, line.quantity());
            p.setLong(4, purchaseId);
            p.setLong(5, actor.id());
            p.executeUpdate();
          }
        }

        c.commit();

        return purchaseId;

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

  public List<List<Object>> history(User actor) throws SQLException {

    String sql =
        "SELECT po.id,s.name,u.full_name,po.status,po.created_at,COALESCE(SUM(pod.quantity*pod.unit_cost),0) total FROM purchase_orders po JOIN suppliers s ON s.id=po.supplier_id AND s.restaurant_id=po.restaurant_id JOIN users u ON u.id=po.user_id AND u.restaurant_id=po.restaurant_id LEFT JOIN purchase_order_details pod ON pod.purchase_order_id=po.id AND pod.restaurant_id=po.restaurant_id WHERE po.restaurant_id=? GROUP BY po.id,s.name,u.full_name,po.status,po.created_at ORDER BY po.id DESC LIMIT 500";

    var rows = new java.util.ArrayList<List<Object>>();

    try (Connection c = Database.getConnection();
        PreparedStatement st = c.prepareStatement(sql)) {
      st.setLong(1, tenant(actor));
      try (ResultSet r = st.executeQuery()) {

        while (r.next())
          rows.add(
              List.of(
                  r.getLong(1),
                  r.getString(2),
                  r.getString(3),
                  r.getString(4),
                  r.getTimestamp(5),
                  r.getBigDecimal(6)));
      }
    }

    return rows;
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("purchases.manage"))
      throw new SecurityException("Tài khoản không được quản lý nhập hàng nhà hàng.");
    return actor.restaurantId();
  }
}
