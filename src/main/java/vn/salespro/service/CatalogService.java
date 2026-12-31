package vn.salespro.service;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;
import vn.salespro.config.Database;
import vn.salespro.model.User;

/** Tenant-scoped catalog operations. SQL identifiers come only from this whitelist. */
public class CatalogService {

  private record Spec(String table, String id, String[] fields, String[] labels, String query) {}

  private static final Map<String, Spec> SPECS =
      Map.ofEntries(
          Map.entry(
              "areas",
              new Spec(
                  "restaurant_areas",
                  "id",
                  new String[] {"name", "area_type", "capacity", "notes"},
                  new String[] {
                    "T\u00ean khu v\u1ef1c/ph\u00f2ng",
                    "Lo\u1ea1i (ZONE/ROOM)",
                    "S\u1ee9c ch\u1ee9a",
                    "Ghi ch\u00fa"
                  },
                  "SELECT id,name,area_type,capacity,notes FROM restaurant_areas WHERE restaurant_id=? AND active=1 ORDER BY area_type,name")),
          Map.entry(
              "assets",
              new Spec(
                  "restaurant_assets",
                  "id",
                  new String[] {"name", "asset_type", "location", "status", "notes"},
                  new String[] {
                    "T\u00ean t\u00e0i s\u1ea3n",
                    "Lo\u1ea1i",
                    "V\u1ecb tr\u00ed",
                    "Tr\u1ea1ng th\u00e1i",
                    "Ghi ch\u00fa"
                  },
                  "SELECT id,name,asset_type,location,status,notes FROM restaurant_assets WHERE restaurant_id=? AND active=1 ORDER BY name")),
          Map.entry(
              "promotions",
              new Spec(
                  "promotions",
                  "id",
                  new String[] {
                    "code",
                    "name",
                    "discount_percent",
                    "minimum_order",
                    "starts_at",
                    "ends_at",
                    "active"
                  },
                  new String[] {
                    "M\u00e3",
                    "T\u00ean ch\u01b0\u01a1ng tr\u00ecnh",
                    "Gi\u1ea3m (%)",
                    "\u0110\u01a1n t\u1ed1i thi\u1ec3u",
                    "B\u1eaft \u0111\u1ea7u",
                    "K\u1ebft th\u00fac",
                    "Ho\u1ea1t \u0111\u1ed9ng"
                  },
                  "SELECT id,code,name,discount_percent,minimum_order,starts_at,ends_at,active FROM promotions WHERE restaurant_id=? ORDER BY starts_at DESC")),
          Map.entry(
              "customers",
              new Spec(
                  "customers",
                  "id",
                  new String[] {"full_name", "phone", "address"},
                  new String[] {"Họ tên", "Điện thoại", "Địa chỉ"},
                  "SELECT id,full_name,phone,address,loyalty_points FROM customers WHERE restaurant_id=? AND active=1 ORDER BY id DESC")),
          Map.entry(
              "suppliers",
              new Spec(
                  "suppliers",
                  "id",
                  new String[] {"name", "phone", "address"},
                  new String[] {"Nhà cung cấp", "Điện thoại", "Địa chỉ"},
                  "SELECT id,name,phone,address FROM suppliers WHERE restaurant_id=? AND active=1 ORDER BY name")),
          Map.entry(
              "ingredients",
              new Spec(
                  "ingredients",
                  "id",
                  new String[] {"name", "unit", "quantity", "minimum_quantity", "expiry_date"},
                  new String[] {
                    "Nguy\u00ean li\u1ec7u",
                    "\u0110\u01a1n v\u1ecb",
                    "T\u1ed3n kho",
                    "M\u1ee9c t\u1ed1i thi\u1ec3u",
                    "H\u1ea1n s\u1eed d\u1ee5ng (YYYY-MM-DD)"
                  },
                  "SELECT id,name,unit,quantity,minimum_quantity,expiry_date FROM ingredients WHERE restaurant_id=? AND active=1 ORDER BY name")),
          Map.entry(
              "employees",
              new Spec(
                  "employees",
                  "id",
                  new String[] {"full_name", "phone", "position", "salary"},
                  new String[] {"Họ tên", "Điện thoại", "Chức vụ", "Lương cơ bản (₫)"},
                  "SELECT id,full_name,phone,position,salary FROM employees WHERE restaurant_id=? AND active=1 ORDER BY id DESC")),
          Map.entry(
              "tables",
              new Spec(
                  "dining_tables",
                  "id",
                  new String[] {"table_code", "area"},
                  new String[] {"Mã bàn", "Khu vực"},
                  "SELECT id,table_code,area,status FROM dining_tables WHERE restaurant_id=? AND active=1 ORDER BY area,table_code")),
          Map.entry(
              "inventory_history",
              new Spec(
                  "inventory_transactions",
                  "id",
                  new String[] {},
                  new String[] {
                    "ID",
                    "Nguyên liệu",
                    "Loại",
                    "Số lượng",
                    "Tham chiếu",
                    "Ngày ghi nhận",
                    "Nhân viên"
                  },
                  "SELECT t.id,i.name,t.kind,t.quantity,CONCAT(COALESCE(t.reference_type,''),' ',COALESCE(t.reference_id,'')),t.created_at,u.full_name FROM inventory_transactions t JOIN ingredients i ON i.id=t.ingredient_id AND i.restaurant_id=t.restaurant_id JOIN users u ON u.id=t.user_id AND u.restaurant_id=t.restaurant_id WHERE t.restaurant_id=? ORDER BY t.id DESC LIMIT 1000")),
          Map.entry(
              "order_events",
              new Spec(
                  "order_events",
                  "id",
                  new String[] {},
                  new String[] {
                    "ID",
                    "M\u00e3 \u0111\u01a1n",
                    "Nh\u00e2n vi\u00ean",
                    "Thao t\u00e1c",
                    "Chi ti\u1ebft",
                    "Th\u1eddi gian"
                  },
                  "SELECT e.id,o.order_code,u.full_name,e.event_type,e.details,e.created_at FROM order_events e JOIN orders o ON o.id=e.order_id AND o.restaurant_id=e.restaurant_id JOIN users u ON u.id=e.user_id AND u.restaurant_id=e.restaurant_id WHERE e.restaurant_id=? ORDER BY e.id DESC LIMIT 1000")),
          Map.entry(
              "orders",
              new Spec(
                  "orders",
                  "id",
                  new String[] {},
                  new String[] {
                    "Mã",
                    "Mã đơn hàng",
                    "Trạng thái",
                    "Tổng tiền",
                    "Thanh toán lúc",
                    "Nhân viên",
                    "Hình thức thanh toán"
                  },
                  "SELECT o.id,o.order_code,o.status,o.total,o.paid_at,u.full_name,COALESCE((SELECT p.method FROM payments p WHERE p.order_id=o.id AND p.restaurant_id=o.restaurant_id ORDER BY p.id DESC LIMIT 1),'') FROM orders o JOIN users u ON u.id=o.user_id AND u.restaurant_id=o.restaurant_id WHERE o.restaurant_id=? ORDER BY o.id DESC LIMIT 500")),
          Map.entry(
              "invoices",
              new Spec(
                  "invoices",
                  "id",
                  new String[] {},
                  new String[] {
                    "Mã",
                    "Mã hóa đơn",
                    "Đơn hàng",
                    "Tổng tiền",
                    "Ngày phát hành",
                    "Trạng thái",
                    "Order ID",
                    "Hình thức thanh toán"
                  },
                  "SELECT i.id,i.invoice_code,o.order_code,o.total,i.issued_at,o.status,o.id,COALESCE((SELECT p.method FROM payments p WHERE p.order_id=o.id AND p.restaurant_id=o.restaurant_id ORDER BY p.id DESC LIMIT 1),'') FROM invoices i JOIN orders o ON o.id=i.order_id AND o.restaurant_id=i.restaurant_id WHERE i.restaurant_id=? ORDER BY i.id DESC LIMIT 500")));

  public List<String> columns(String key) {
    return List.of(spec(key).labels());
  }

  /** Editable catalog queries include the database ID before their displayed fields. */
  public int displayValueOffset(String key) {
    return spec(key).fields().length == 0 ? 0 : 1;
  }

  public List<List<Object>> list(User actor, String key) {

    requireRead(actor, key);

    long tenant = tenant(actor);

    Spec spec = spec(key);

    List<List<Object>> rows = new ArrayList<>();

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(spec.query())) {

      p.setLong(1, tenant);

      try (ResultSet r = p.executeQuery()) {

        int count = r.getMetaData().getColumnCount();

        while (r.next()) {
          List<Object> row = new ArrayList<>();
          for (int i = 1; i <= count; i++) row.add(r.getObject(i));
          rows.add(row);
        }
      }

      return rows;

    } catch (SQLException e) {
      throw new IllegalStateException("Không tải được dữ liệu: " + e.getMessage(), e);
    }
  }

  public List<List<Object>> customerHistory(User actor, long customerId) throws SQLException {

    if (actor == null
        || (!actor.hasPermission("customers.manage") && !actor.hasPermission("pos.use")))
      throw new SecurityException("Account cannot view customer history.");

    List<List<Object>> rows = new ArrayList<>();

    String sql =
        "SELECT o.order_code,o.status,o.total,o.paid_at FROM orders o JOIN customers c ON c.id=o.customer_id AND c.restaurant_id=o.restaurant_id WHERE o.customer_id=? AND o.restaurant_id=? ORDER BY o.id DESC";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, customerId);
      p.setLong(2, tenant(actor));

      try (ResultSet r = p.executeQuery()) {
        while (r.next())
          rows.add(
              List.of(
                  r.getString(1),
                  r.getString(2),
                  r.getBigDecimal(3),
                  r.getTimestamp(4) == null ? "" : r.getTimestamp(4)));
      }
    }

    return rows;
  }

  public void setTableStatus(User actor, long tableId, String status) throws SQLException {

    require(actor, "tables.manage");

    if (!Set.of("FREE", "SERVING", "RESERVED").contains(status))
      throw new IllegalArgumentException("Trạng thái bàn không hợp lệ.");

    String sql =
        "UPDATE dining_tables t SET status=? WHERE id=? AND restaurant_id=? AND active=1 AND (?<>'FREE' OR (NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=t.id AND o.restaurant_id=t.restaurant_id AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL))) AND NOT EXISTS(SELECT 1 FROM reservations r WHERE r.table_id=t.id AND r.restaurant_id=t.restaurant_id AND r.status='SEATED')))";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setString(1, status);
      p.setLong(2, tableId);
      p.setLong(3, tenant(actor));
      p.setString(4, status);

      if (p.executeUpdate() != 1)
        throw new SQLException("Không tìm thấy bàn trong nhà hàng này hoặc bàn đang có đơn/khách.");
    }
  }

  public void save(User actor, String key, long id, List<String> values) throws SQLException {

    if ("customers".equals(key)
        && actor != null
        && actor.hasPermission("pos.use")
        && !actor.hasPermission("customers.manage")) {

      if (id != 0)
        throw new SecurityException("STAFF chỉ được thêm khách hàng, không được sửa hồ sơ đã lưu.");

    } else require(actor, permissionFor(key));

    if ("promotions".equals(key)) values = validatePromotion(values);

    if ("ingredients".equals(key)
        && values != null
        && values.size() == 5
        && values.get(4) != null
        && !values.get(4).isBlank()) java.time.LocalDate.parse(values.get(4).trim());

    if ("employees".equals(key) && values != null && values.size() == 4) {

      List<String> normalized = new ArrayList<>(values);

      BigDecimal salary =
          normalized.get(3) == null || normalized.get(3).isBlank()
              ? BigDecimal.ZERO
              : new BigDecimal(normalized.get(3).trim());

      if (salary.signum() < 0) throw new IllegalArgumentException("Lương không được âm.");

      normalized.set(3, salary.toPlainString());

      values = normalized;
    }

    Spec s = spec(key);
    long tenant = tenant(actor);

    if (s.fields().length == 0) throw new IllegalArgumentException("Danh sách này chỉ xem được.");

    if (values.size() != s.fields().length) throw new IllegalArgumentException("Thiếu dữ liệu.");

    String sql;

    if (id == 0)
      sql =
          "INSERT INTO "
              + s.table()
              + "(restaurant_id,"
              + String.join(",", s.fields())
              + ") VALUES("
              + String.join(",", Collections.nCopies(s.fields().length + 1, "?"))
              + ")";
    else {
      List<String> setters = Arrays.stream(s.fields()).map(f -> f + "=?").toList();
      sql =
          "UPDATE "
              + s.table()
              + " SET "
              + String.join(",", setters)
              + " WHERE "
              + s.id()
              + "=? AND restaurant_id=?";
    }

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      int offset = id == 0 ? 2 : 1;

      if (id == 0) p.setLong(1, tenant);

      for (int i = 0; i < values.size(); i++) {
        String value = values.get(i);
        if ("ingredients".equals(key)
            && "expiry_date".equals(s.fields()[i])
            && (value == null || value.isBlank())) p.setNull(i + offset, Types.DATE);
        else p.setString(i + offset, value);
      }

      if (id != 0) {
        p.setLong(values.size() + 1, id);
        p.setLong(values.size() + 2, tenant);
      }

      if (p.executeUpdate() != 1)
        throw new SQLException("Không tìm thấy bản ghi trong nhà hàng này.");
    }
  }

  public void delete(User actor, String key, long id) throws SQLException {

    require(actor, permissionFor(key));
    Spec s = spec(key);

    if (s.fields().length == 0) throw new IllegalArgumentException("Danh sách này chỉ xem được.");

    String sql = "UPDATE " + s.table() + " SET active=0 WHERE " + s.id() + "=? AND restaurant_id=?";

    if ("tables".equals(key))
      sql =
          "UPDATE dining_tables t SET active=0 WHERE t.id=? AND t.restaurant_id=? AND t.active=1"
              + " AND NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=t.id AND o.restaurant_id=t.restaurant_id AND (o.status='OPEN' OR (o.status='PAID' AND o.completed_at IS NULL)))"
              + " AND NOT EXISTS(SELECT 1 FROM reservations r WHERE r.table_id=t.id AND r.restaurant_id=t.restaurant_id AND r.status IN ('BOOKED','SEATED'))";

    try (Connection c = Database.getConnection();
        PreparedStatement p = c.prepareStatement(sql)) {

      p.setLong(1, id);
      p.setLong(2, tenant(actor));

      if (p.executeUpdate() != 1)
        throw new SQLException(
            "tables".equals(key)
                ? "Không thể xóa bàn đang có đơn hoặc lịch đặt; hãy xử lý các mục này trước."
                : "Không tìm thấy bản ghi trong nhà hàng này.");
    }
  }

  public void receiveStock(User actor, long ingredientId, BigDecimal quantity) throws SQLException {

    require(actor, "inventory.manage");
    long tenant = tenant(actor);

    if (quantity == null || quantity.signum() <= 0)
      throw new IllegalArgumentException("Số lượng nhập phải lớn hơn 0.");

    try (Connection c = Database.getConnection()) {

      c.setAutoCommit(false);

      try {

        try (PreparedStatement p =
            c.prepareStatement(
                "UPDATE ingredients SET quantity=quantity+? WHERE id=? AND restaurant_id=? AND active=1")) {
          p.setBigDecimal(1, quantity);
          p.setLong(2, ingredientId);
          p.setLong(3, tenant);
          if (p.executeUpdate() != 1)
            throw new SQLException("Không tìm thấy nguyên liệu trong nhà hàng này.");
        }

        try (PreparedStatement p =
            c.prepareStatement(
                "INSERT INTO inventory_transactions(restaurant_id,ingredient_id,kind,quantity,reference_type,user_id) VALUES(?,?,'IN',?,'MANUAL',?)")) {
          p.setLong(1, tenant);
          p.setLong(2, ingredientId);
          p.setBigDecimal(3, quantity);
          p.setLong(4, actor.id());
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

  private long tenant(User actor) {
    if (actor == null || actor.restaurantId() == null)
      throw new SecurityException("Tài khoản chưa được gắn với nhà hàng.");
    return actor.restaurantId();
  }

  private void requireRead(User actor, String key) {
    String code =
        switch (key) {
          case "customers" -> "customers.manage";
          case "areas", "assets" -> "assets.manage";
          case "promotions" -> "promotions.manage";
          case "suppliers" -> "suppliers.manage";
          case "ingredients" -> "inventory.manage";
          case "employees" -> "employees.manage";
          case "tables" -> "tables.manage";
          case "inventory_history" -> "inventory.manage";
          case "orders" -> "orders.view";
          case "order_events" -> "orders.view";
          case "invoices" -> "invoices.view";
          default -> throw new IllegalArgumentException("Module không hỗ trợ.");
        };
    if (actor == null
        || (!actor.hasPermission(code)
            && !("tables".equals(key) && actor.hasPermission("pos.use"))
            && !("customers".equals(key) && actor.hasPermission("pos.use"))))
      throw new SecurityException("Tài khoản không được xem module này.");
  }

  private String permissionFor(String key) {
    return switch (key) {
      case "customers" -> "customers.manage";
      case "areas", "assets" -> "assets.manage";
      case "promotions" -> "promotions.manage";
      case "suppliers" -> "suppliers.manage";
      case "ingredients", "inventory_history" -> "inventory.manage";
      case "employees" -> "employees.manage";
      case "tables" -> "tables.manage";
      default -> throw new IllegalArgumentException("Module không có quyền cập nhật.");
    };
  }

  private List<String> validatePromotion(List<String> values) {

    if (values == null || values.size() != 7)
      throw new IllegalArgumentException("Thông tin khuyến mãi không đầy đủ.");

    List<String> normalized = new ArrayList<>(values);

    String code =
        normalized.get(0) == null ? "" : normalized.get(0).trim().toUpperCase(Locale.ROOT);

    if (!code.matches("[A-Z0-9_-]{3,40}"))
      throw new IllegalArgumentException(
          "Mã khuyến mãi chỉ dùng chữ, số, gạch ngang hoặc gạch dưới (3–40 ký tự).");

    normalized.set(0, code);

    BigDecimal percent = new BigDecimal(normalized.get(2).trim());

    BigDecimal minimum = new BigDecimal(normalized.get(3).trim());

    if (percent.signum() <= 0
        || percent.compareTo(BigDecimal.valueOf(100)) > 0
        || minimum.signum() < 0)
      throw new IllegalArgumentException(
          "Phần trăm giảm phải từ 0 đến 100 và giá trị tối thiểu không được âm.");

    LocalDateTime start = LocalDateTime.parse(normalized.get(4).trim().replace(' ', 'T'));

    LocalDateTime end = LocalDateTime.parse(normalized.get(5).trim().replace(' ', 'T'));

    if (!start.isBefore(end))
      throw new IllegalArgumentException("Thời điểm kết thúc phải sau thời điểm bắt đầu.");

    normalized.set(
        6,
        ("1".equals(normalized.get(6).trim()) || Boolean.parseBoolean(normalized.get(6).trim()))
            ? "1"
            : "0");

    return normalized;
  }

  private void require(User actor, String code) {
    if (actor == null || !actor.hasPermission(code))
      throw new SecurityException("Tài khoản không có quyền: " + code);
  }

  private Spec spec(String key) {
    Spec s = SPECS.get(key);
    if (s == null) throw new IllegalArgumentException("Module không hỗ trợ");
    return s;
  }
}
