package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;

public class RecipeService {

  public List<List<Object>> list(User actor, long productId) throws SQLException {

    long tenant = tenant(actor);
    List<List<Object>> rows = new ArrayList<>();
    String sql =
        "SELECT r.ingredient_id,i.name,i.unit,r.quantity FROM recipes r JOIN ingredients i ON i.id=r.ingredient_id AND i.restaurant_id=r.restaurant_id WHERE r.product_id=? AND r.restaurant_id=? AND i.active=1 ORDER BY i.name";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, productId);
      p.setLong(2, tenant);
      try (ResultSet r = p.executeQuery()) {
        while (r.next())
          rows.add(List.of(r.getLong(1), r.getString(2), r.getString(3), r.getBigDecimal(4)));
      }
    }
    return rows;
  }

  public void save(User actor, long productId, long ingredientId, BigDecimal quantity)
      throws SQLException {

    if (quantity == null || quantity.signum() <= 0)
      throw new IllegalArgumentException("Định mức phải lớn hơn 0.");
    long tenant = tenant(actor);

    String sql =
        "INSERT INTO recipes(restaurant_id,product_id,ingredient_id,quantity) SELECT ?,p.id,i.id,? FROM products p JOIN ingredients i ON i.id=? AND i.restaurant_id=p.restaurant_id WHERE p.id=? AND p.restaurant_id=? ON DUPLICATE KEY UPDATE quantity=VALUES(quantity)";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {
      p.setLong(1, tenant);
      p.setBigDecimal(2, quantity);
      p.setLong(3, ingredientId);
      p.setLong(4, productId);
      p.setLong(5, tenant);
      if (p.executeUpdate() != 1)
        throw new SQLException("Món hoặc nguyên liệu không thuộc nhà hàng hiện tại.");
    }
  }

  public void delete(User actor, long productId, long ingredientId) throws SQLException {

    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "DELETE FROM recipes WHERE restaurant_id=? AND product_id=? AND ingredient_id=?")) {
      p.setLong(1, tenant(actor));
      p.setLong(2, productId);
      p.setLong(3, ingredientId);
      p.executeUpdate();
    }
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || !actor.hasPermission("recipes.manage"))
      throw new SecurityException("Tài khoản không được quản lý định mức nhà hàng.");
    return actor.restaurantId();
  }
}
