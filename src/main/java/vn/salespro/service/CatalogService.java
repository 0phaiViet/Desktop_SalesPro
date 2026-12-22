package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;

import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

/** Tenant-scoped catalog operations. SQL identifiers come only from this whitelist. */
public class CatalogService {
    private record Spec(String table, String id, String[] fields, String[] labels, String query) {}
    private static final Map<String, Spec> SPECS = Map.of(
            "customers", new Spec("customers", "id", new String[]{"full_name", "phone", "address"}, new String[]{"Họ tên", "Điện thoại", "Địa chỉ"}, "SELECT id,full_name,phone,address,loyalty_points FROM customers WHERE restaurant_id=? AND active=1 ORDER BY id DESC"),
            "suppliers", new Spec("suppliers", "id", new String[]{"name", "phone", "address"}, new String[]{"Nhà cung cấp", "Điện thoại", "Địa chỉ"}, "SELECT id,name,phone,address FROM suppliers WHERE restaurant_id=? AND active=1 ORDER BY name"),
            "ingredients", new Spec("ingredients", "id", new String[]{"name", "unit", "quantity", "minimum_quantity"}, new String[]{"Nguyên liệu", "Đơn vị", "Tồn kho", "Tồn tối thiểu"}, "SELECT id,name,unit,quantity,minimum_quantity FROM ingredients WHERE restaurant_id=? AND active=1 ORDER BY name"),
            "employees", new Spec("employees", "id", new String[]{"full_name", "phone", "position"}, new String[]{"Họ tên", "Điện thoại", "Chức vụ"}, "SELECT id,full_name,phone,position FROM employees WHERE restaurant_id=? AND active=1 ORDER BY id DESC"),
            "tables", new Spec("dining_tables", "id", new String[]{"table_code", "area", "status"}, new String[]{"Mã bàn", "Khu vực", "Trạng thái"}, "SELECT id,table_code,area,status FROM dining_tables WHERE restaurant_id=? AND active=1 ORDER BY area,table_code"),
            "inventory_history", new Spec("inventory_transactions", "id", new String[]{}, new String[]{"ID", "Nguyên liệu", "Loại", "Số lượng", "Tham chiếu", "Ngày ghi nhận", "Nhân viên"}, "SELECT t.id,i.name,t.kind,t.quantity,CONCAT(COALESCE(t.reference_type,''),' ',COALESCE(t.reference_id,'')),t.created_at,u.full_name FROM inventory_transactions t JOIN ingredients i ON i.id=t.ingredient_id AND i.restaurant_id=t.restaurant_id JOIN users u ON u.id=t.user_id AND u.restaurant_id=t.restaurant_id WHERE t.restaurant_id=? ORDER BY t.id DESC LIMIT 1000"),
            "orders", new Spec("orders", "id", new String[]{}, new String[]{"Mã", "Mã đơn hàng", "Trạng thái", "Tổng tiền", "Thanh toán lúc", "Nhân viên"}, "SELECT o.id,o.order_code,o.status,o.total,o.paid_at,u.full_name FROM orders o JOIN users u ON u.id=o.user_id AND u.restaurant_id=o.restaurant_id WHERE o.restaurant_id=? ORDER BY o.id DESC LIMIT 500"),
            "invoices", new Spec("invoices", "id", new String[]{}, new String[]{"Mã", "Mã hóa đơn", "Đơn hàng", "Tổng tiền", "Ngày phát hành", "Trạng thái", "Order ID"}, "SELECT i.id,i.invoice_code,o.order_code,o.total,i.issued_at,o.status,o.id FROM invoices i JOIN orders o ON o.id=i.order_id AND o.restaurant_id=i.restaurant_id WHERE i.restaurant_id=? ORDER BY i.id DESC LIMIT 500")
    );

    public List<String> columns(String key) { return List.of(spec(key).labels()); }

    public List<List<Object>> list(User actor, String key) {
        requireRead(actor,key);
        long tenant = tenant(actor);
        Spec spec = spec(key);
        List<List<Object>> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(spec.query())) {
            p.setLong(1, tenant);
            try (ResultSet r = p.executeQuery()) {
                int count = r.getMetaData().getColumnCount();
                while (r.next()) { List<Object> row = new ArrayList<>(); for (int i = 1; i <= count; i++) row.add(r.getObject(i)); rows.add(row); }
            }
            return rows;
        } catch (SQLException e) { throw new IllegalStateException("Không tải được dữ liệu: " + e.getMessage(), e); }
    }

    public List<List<Object>> customerHistory(User actor, long customerId) throws SQLException {
        require(actor, "customers.manage");
        List<List<Object>> rows = new ArrayList<>();
        String sql = "SELECT o.order_code,o.status,o.total,o.paid_at FROM orders o JOIN customers c ON c.id=o.customer_id AND c.restaurant_id=o.restaurant_id WHERE o.customer_id=? AND o.restaurant_id=? ORDER BY o.id DESC";
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, customerId); p.setLong(2, tenant(actor));
            try (ResultSet r = p.executeQuery()) { while (r.next()) rows.add(List.of(r.getString(1), r.getString(2), r.getBigDecimal(3), r.getTimestamp(4) == null ? "" : r.getTimestamp(4))); }
        }
        return rows;
    }

    public void setTableStatus(User actor, long tableId, String status) throws SQLException {
        require(actor, "tables.manage");
        if (!Set.of("FREE", "SERVING", "RESERVED").contains(status)) throw new IllegalArgumentException("Trạng thái bàn không hợp lệ.");
        String sql="UPDATE dining_tables t SET status=? WHERE id=? AND restaurant_id=? AND active=1 AND (?<>'FREE' OR (NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=t.id AND o.restaurant_id=t.restaurant_id AND o.status='OPEN') AND NOT EXISTS(SELECT 1 FROM reservations r WHERE r.table_id=t.id AND r.restaurant_id=t.restaurant_id AND r.status='SEATED')))";
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, status); p.setLong(2, tableId); p.setLong(3, tenant(actor));p.setString(4,status);
            if (p.executeUpdate() != 1) throw new SQLException("Không tìm thấy bàn trong nhà hàng này hoặc bàn đang có đơn/khách.");
        }
    }

    public void save(User actor, String key, long id, List<String> values) throws SQLException {
        require(actor, permissionFor(key)); Spec s = spec(key); long tenant = tenant(actor);
        if (s.fields().length == 0) throw new IllegalArgumentException("Danh sách này chỉ xem được.");
        if (values.size() != s.fields().length) throw new IllegalArgumentException("Thiếu dữ liệu.");
        String sql;
        if (id == 0) sql = "INSERT INTO " + s.table() + "(restaurant_id," + String.join(",", s.fields()) + ") VALUES(" + String.join(",", Collections.nCopies(s.fields().length + 1, "?")) + ")";
        else { List<String> setters = Arrays.stream(s.fields()).map(f -> f + "=?").toList(); sql = "UPDATE " + s.table() + " SET " + String.join(",", setters) + " WHERE " + s.id() + "=? AND restaurant_id=?"; }
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            int offset = id == 0 ? 2 : 1;
            if (id == 0) p.setLong(1, tenant);
            for (int i = 0; i < values.size(); i++) p.setString(i + offset, values.get(i));
            if (id != 0) { p.setLong(values.size() + 1, id); p.setLong(values.size() + 2, tenant); }
            if (p.executeUpdate() != 1) throw new SQLException("Không tìm thấy bản ghi trong nhà hàng này.");
        }
    }

    public void delete(User actor, String key, long id) throws SQLException {
        require(actor, permissionFor(key)); Spec s = spec(key);
        if (s.fields().length == 0) throw new IllegalArgumentException("Danh sách này chỉ xem được.");
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement("UPDATE " + s.table() + " SET active=0 WHERE " + s.id() + "=? AND restaurant_id=?")) {
            p.setLong(1, id); p.setLong(2, tenant(actor)); if (p.executeUpdate() != 1) throw new SQLException("Không tìm thấy bản ghi trong nhà hàng này.");
        }
    }

    public void receiveStock(User actor, long ingredientId, BigDecimal quantity) throws SQLException {
        require(actor, "inventory.manage"); long tenant = tenant(actor);
        if (quantity == null || quantity.signum() <= 0) throw new IllegalArgumentException("Số lượng nhập phải lớn hơn 0.");
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement p = c.prepareStatement("UPDATE ingredients SET quantity=quantity+? WHERE id=? AND restaurant_id=? AND active=1")) { p.setBigDecimal(1, quantity); p.setLong(2, ingredientId); p.setLong(3, tenant); if (p.executeUpdate() != 1) throw new SQLException("Không tìm thấy nguyên liệu trong nhà hàng này."); }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO inventory_transactions(restaurant_id,ingredient_id,kind,quantity,reference_type,user_id) VALUES(?,?,'IN',?,'MANUAL',?)")) { p.setLong(1, tenant); p.setLong(2, ingredientId); p.setBigDecimal(3, quantity); p.setLong(4, actor.id()); p.executeUpdate(); }
                c.commit();
            } catch (SQLException e) { c.rollback(); throw e; } finally { c.setAutoCommit(true); }
        }
    }

    private long tenant(User actor) { if (actor == null || actor.restaurantId() == null) throw new SecurityException("Tài khoản chưa được gắn với nhà hàng."); return actor.restaurantId(); }
    private void requireRead(User actor,String key){String code=switch(key){case "customers"->"customers.manage";case "suppliers"->"suppliers.manage";case "ingredients"->"inventory.manage";case "employees"->"employees.manage";case "tables"->"tables.manage";case "inventory_history"->"inventory.manage";case "orders"->"orders.view";case "invoices"->"invoices.view";default->throw new IllegalArgumentException("Module không hỗ trợ.");};if(actor==null||(!actor.hasPermission(code)&&!("tables".equals(key)&&actor.hasPermission("pos.use"))&&!("customers".equals(key)&&actor.hasPermission("pos.use"))))throw new SecurityException("Tài khoản không được xem module này.");}
    private String permissionFor(String key) { return switch (key) { case "customers" -> "customers.manage"; case "suppliers" -> "suppliers.manage"; case "ingredients", "inventory_history" -> "inventory.manage"; case "employees" -> "employees.manage"; case "tables" -> "tables.manage"; default -> throw new IllegalArgumentException("Module không có quyền cập nhật."); }; }
    private void require(User actor, String code) { if (actor == null || !actor.hasPermission(code)) throw new SecurityException("Tài khoản không có quyền: " + code); }
    private Spec spec(String key) { Spec s = SPECS.get(key); if (s == null) throw new IllegalArgumentException("Module không hỗ trợ"); return s; }
}
