package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class PermissionService {
    public record Grant(String code, String name, String module, boolean granted) {}
    private static final Set<String> STAFF_FORBIDDEN = Set.of(
            "menu.manage", "inventory.manage", "recipes.manage", "employees.manage", "accounts.manage",
            "suppliers.manage", "purchases.manage", "reports.view", "settings.manage", "assets.manage", "promotions.manage");

    public List<Grant> listForRole(User actor, String roleCode) throws SQLException {
        requireAdmin(actor);
        if (!Set.of("MANAGER", "STAFF").contains(roleCode)) throw new IllegalArgumentException("Chỉ cấu hình quyền cho MANAGER hoặc STAFF.");
        String sql = "SELECT p.code,p.name,p.module_name,rp.permission_code IS NOT NULL "
                + "FROM permissions p JOIN roles r ON r.code=? LEFT JOIN role_permissions rp "
                + "ON rp.role_id=r.id AND rp.permission_code=p.code AND rp.restaurant_id=? WHERE p.code<>'restaurants.manage' ORDER BY p.module_name,p.name";
        List<Grant> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setString(1, roleCode);
            p.setLong(2,tenant(actor));
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) rows.add(new Grant(r.getString(1), r.getString(2), r.getString(3), r.getBoolean(4)));
            }
        }
        return rows;
    }

    public void save(User actor, String roleCode, Set<String> codes) throws SQLException {
        requireAdmin(actor);
        if (!Set.of("MANAGER", "STAFF").contains(roleCode)) throw new IllegalArgumentException("Không thể thay đổi quyền ADMIN.");
        if (codes == null) throw new IllegalArgumentException("Danh sách quyền không hợp lệ.");
        if (codes.contains("restaurants.manage")) throw new IllegalArgumentException("Quyền quản lý nhà hàng chỉ dành cho SUPER ADMIN.");
        if ("STAFF".equals(roleCode) && codes.stream().anyMatch(STAFF_FORBIDDEN::contains))
            throw new IllegalArgumentException("STAFF không thể được cấp quyền quản lý menu, kho, cung ứng, nhân sự, cài đặt hoặc báo cáo tài chính.");
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                long roleId;
                try (PreparedStatement p = c.prepareStatement("SELECT id FROM roles WHERE code=? FOR UPDATE")) {
                    p.setString(1, roleCode);
                    try (ResultSet r = p.executeQuery()) {
                        if (!r.next()) throw new SQLException("Không tìm thấy vai trò.");
                        roleId = r.getLong(1);
                    }
                }
                if (!codes.isEmpty()) {
                    String marks = String.join(",", java.util.Collections.nCopies(codes.size(), "?"));
                    try (PreparedStatement p = c.prepareStatement("SELECT COUNT(*) FROM permissions WHERE code IN (" + marks + ")")) {
                        int i = 1;
                        for (String code : codes) p.setString(i++, code);
                        try (ResultSet r = p.executeQuery()) {
                            r.next();
                            if (r.getInt(1) != codes.size()) throw new IllegalArgumentException("Có quyền không tồn tại trong hệ thống.");
                        }
                    }
                }
                try (PreparedStatement p = c.prepareStatement("DELETE FROM role_permissions WHERE restaurant_id=? AND role_id=?")) {
                    p.setLong(1,tenant(actor));p.setLong(2, roleId);
                    p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO role_permissions(restaurant_id,role_id,permission_code) VALUES(?,?,?)")) {
                    for (String code : codes) {
                        p.setLong(1,tenant(actor));p.setLong(2, roleId);
                        p.setString(3, code);
                        p.addBatch();
                    }
                    p.executeBatch();
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    private void requireAdmin(User actor) {
        if (actor == null || actor.restaurantId()==null || actor.isSuperAdmin() || !"ADMIN".equals(actor.role()) || !actor.hasPermission("settings.manage"))
            throw new SecurityException("Chỉ ADMIN được cấu hình quyền vai trò.");
    }
    private long tenant(User actor){return actor.restaurantId();}
}
