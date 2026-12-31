package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import vn.salespro.dao.ProductDao;
import vn.salespro.model.Product;
import vn.salespro.model.User;

public class MenuService {
  private final ProductDao dao = new ProductDao();

  public List<Product> find(User actor, String q) throws SQLException {
    return dao.find(tenant(actor), q);
  }

  public List<String> categories(User actor) throws SQLException {
    return dao.categories(tenant(actor));
  }

  public List<ProductDao.Category> categoryList(User actor) throws SQLException {
    return dao.categoryList(tenant(actor));
  }

  public void saveCategory(User actor, long id, String name) throws SQLException {
    requireManager(actor);
    if (name == null || name.isBlank() || name.trim().length() > 80)
      throw new IllegalArgumentException("Tên danh mục là bắt buộc và tối đa 80 ký tự.");
    dao.saveCategory(tenant(actor), id, name);
  }

  public void deleteCategory(User actor, long id) throws SQLException {
    requireManager(actor);
    dao.deleteCategory(tenant(actor), id);
  }

  public void save(
      User actor,
      long id,
      String name,
      String category,
      BigDecimal price,
      String description,
      String imagePath,
      boolean available)
      throws SQLException {
    requireManager(actor);
    if (name == null
        || name.isBlank()
        || name.length() > 140
        || category == null
        || category.isBlank()
        || price == null
        || price.signum() < 0)
      throw new IllegalArgumentException("Tên món, danh mục và giá bán hợp lệ là bắt buộc.");
    if (description != null && description.length() > 500)
      throw new IllegalArgumentException("Mô tả tối đa 500 ký tự.");
    if (imagePath != null && imagePath.length() > 500)
      throw new IllegalArgumentException("Đường dẫn ảnh tối đa 500 ký tự.");
    dao.save(tenant(actor), id, name.trim(), category, price, description, imagePath, available);
  }

  public void delete(User actor, long id) throws SQLException {
    requireManager(actor);
    dao.delete(tenant(actor), id);
  }

  private long tenant(User actor) {
    if (actor == null
        || actor.restaurantId() == null
        || actor.isSuperAdmin()
        || (!actor.hasPermission("menu.manage")
            && !actor.hasPermission("pos.use")
            && !actor.hasPermission("recipes.manage")))
      throw new SecurityException("Tài khoản chưa được cấp quyền thực đơn trong nhà hàng.");
    return actor.restaurantId();
  }

  private void requireManager(User actor) {
    if (actor == null || !actor.hasPermission("menu.manage"))
      throw new SecurityException("Tài khoản không được quản lý thực đơn.");
  }
}
