package vn.salespro.dao;

import java.sql.*;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.Product;

public class ProductDao {

  public record Category(long id, String name) {}

  public List<Product> find(long tenant, String search) throws SQLException {
    String q =
        "SELECT p.id,p.name,c.name,p.price,p.available,COALESCE(p.description,''),COALESCE(p.image_path,'') FROM products p JOIN categories c ON c.id=p.category_id AND c.restaurant_id=p.restaurant_id WHERE p.restaurant_id=? AND p.active=1 AND (p.name LIKE ? OR COALESCE(p.description,'') LIKE ?) ORDER BY p.name";
    List<Product> out = new ArrayList<>();
    try (Connection x = Database.getConnection();
        PreparedStatement s = x.prepareStatement(q)) {
      String term = "%" + (search == null ? "" : search.trim()) + "%";
      s.setLong(1, tenant);
      s.setString(2, term);
      s.setString(3, term);
      try (ResultSet r = s.executeQuery()) {
        while (r.next())
          out.add(
              new Product(
                  r.getLong(1),
                  r.getString(2),
                  r.getString(3),
                  r.getBigDecimal(4),
                  r.getBoolean(5),
                  r.getString(6),
                  r.getString(7)));
      }
    }
    return out;
  }

  public List<String> categories(long tenant) throws SQLException {
    List<String> a = new ArrayList<>();
    try (Connection c = Database.getConnection();
        PreparedStatement s =
            c.prepareStatement(
                "SELECT name FROM categories WHERE restaurant_id=? AND active=1 ORDER BY name")) {
      s.setLong(1, tenant);
      try (ResultSet r = s.executeQuery()) {
        while (r.next()) a.add(r.getString(1));
      }
    }
    return a;
  }

  public List<Category> categoryList(long tenant) throws SQLException {
    List<Category> a = new ArrayList<>();
    try (Connection c = Database.getConnection();
        PreparedStatement s =
            c.prepareStatement(
                "SELECT id,name FROM categories WHERE restaurant_id=? AND active=1 ORDER BY name")) {
      s.setLong(1, tenant);
      try (ResultSet r = s.executeQuery()) {
        while (r.next()) a.add(new Category(r.getLong(1), r.getString(2)));
      }
    }
    return a;
  }

  public void saveCategory(long tenant, long id, String name) throws SQLException {
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                id == 0
                    ? "INSERT INTO categories(restaurant_id,name) VALUES(?,?)"
                    : "UPDATE categories SET name=? WHERE id=? AND restaurant_id=? AND active=1")) {
      if (id == 0) {
        p.setLong(1, tenant);
        p.setString(2, name.trim());

      } else {
        p.setString(1, name.trim());
        p.setLong(2, id);
        p.setLong(3, tenant);
      }
      if (p.executeUpdate() != 1)
        throw new SQLException("Không lưu được danh mục trong nhà hàng hiện tại.");
    }
  }

  public void deleteCategory(long tenant, long id) throws SQLException {
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement(
                "UPDATE categories SET active=0 WHERE id=? AND restaurant_id=? AND active=1 AND NOT EXISTS(SELECT 1 FROM products WHERE category_id=categories.id AND restaurant_id=categories.restaurant_id AND active=1)")) {
      p.setLong(1, id);
      p.setLong(2, tenant);
      if (p.executeUpdate() != 1)
        throw new SQLException("Danh mục đang có món hoạt động hoặc không thuộc nhà hàng này.");
    }
  }

  public void save(
      long tenant,
      long id,
      String name,
      String category,
      java.math.BigDecimal price,
      String description,
      String imagePath,
      boolean available)
      throws SQLException {
    try (Connection c = Database.getConnection()) {
      long cid;
      try (PreparedStatement q =
          c.prepareStatement(
              "SELECT id FROM categories WHERE restaurant_id=? AND name=? AND active=1")) {
        q.setLong(1, tenant);
        q.setString(2, category);
        try (ResultSet r = q.executeQuery()) {
          if (!r.next())
            throw new SQLException(
                "Danh mục không tồn tại trong nhà hàng này hoặc đã ngừng hoạt động.");
          cid = r.getLong(1);
        }
      }
      String sql =
          id == 0
              ? "INSERT INTO products(restaurant_id,category_id,name,description,image_path,price,available) VALUES(?,?,?,?,?,?,?)"
              : "UPDATE products SET category_id=?,name=?,description=?,image_path=?,price=?,available=? WHERE id=? AND restaurant_id=? AND active=1";
      try (PreparedStatement p = c.prepareStatement(sql)) {
        if (id == 0) {
          p.setLong(1, tenant);
          p.setLong(2, cid);
          p.setString(3, name);
          p.setString(4, description == null || description.isBlank() ? null : description.trim());
          p.setString(5, imagePath == null || imagePath.isBlank() ? null : imagePath.trim());
          p.setBigDecimal(6, price);
          p.setBoolean(7, available);

        } else {
          p.setLong(1, cid);
          p.setString(2, name);
          p.setString(3, description == null || description.isBlank() ? null : description.trim());
          p.setString(4, imagePath == null || imagePath.isBlank() ? null : imagePath.trim());
          p.setBigDecimal(5, price);
          p.setBoolean(6, available);
          p.setLong(7, id);
          p.setLong(8, tenant);
        }
        if (p.executeUpdate() != 1) throw new SQLException("Không lưu được món ăn.");
      }
    }
  }

  public void delete(long tenant, long id) throws SQLException {
    try (Connection c = Database.getConnection();
        PreparedStatement p =
            c.prepareStatement("UPDATE products SET active=0 WHERE id=? AND restaurant_id=?")) {
      p.setLong(1, id);
      p.setLong(2, tenant);
      p.executeUpdate();
    }
  }
}
