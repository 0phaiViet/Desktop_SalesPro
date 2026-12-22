package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Tenant-scoped table locations used by the interactive floor plan. */
public class TableLayoutService {
    public record TableSpot(long id, String code, String area, String status, Double x, Double y) {}

    public List<TableSpot> list(User actor) throws SQLException {
        long tenant = tenant(actor, false);
        List<TableSpot> spots = new ArrayList<>();
        String sql = "SELECT id,table_code,area,status,layout_x,layout_y FROM dining_tables WHERE restaurant_id=? AND active=1 ORDER BY area,table_code";
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, tenant);
            try (ResultSet r = p.executeQuery()) {
                while (r.next()) {
                    double x = r.getDouble(5); Double px = r.wasNull() ? null : x;
                    double y = r.getDouble(6); Double py = r.wasNull() ? null : y;
                    spots.add(new TableSpot(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), px, py));
                }
            }
        }
        return spots;
    }

    public void move(User actor, long tableId, double x, double y) throws SQLException {
        long tenant = tenant(actor, true);
        validatePosition(x, y);
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(
                "UPDATE dining_tables SET layout_x=?,layout_y=? WHERE id=? AND restaurant_id=? AND active=1")) {
            p.setDouble(1, x); p.setDouble(2, y); p.setLong(3, tableId); p.setLong(4, tenant);
            if (p.executeUpdate() != 1) throw new SQLException("Không tìm thấy bàn trong nhà hàng hiện tại.");
        }
    }

    public static void validatePosition(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y) || x < 8 || y < 8 || x > 3900 || y > 3900)
            throw new IllegalArgumentException("Vị trí bàn không hợp lệ.");
    }

    private long tenant(User actor, boolean manage) {
        boolean allowed = actor != null && (manage ? actor.hasPermission("tables.manage")
                : (actor.hasPermission("tables.manage") || actor.hasPermission("pos.use")));
        if (!allowed || actor.restaurantId() == null || actor.isSuperAdmin())
            throw new SecurityException("Tài khoản không được xem hoặc sắp xếp sơ đồ bàn.");
        return actor.restaurantId();
    }
}
