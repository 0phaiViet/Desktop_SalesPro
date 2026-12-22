package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;

public class PromotionService {
    public record Promotion(String code, String name, BigDecimal percent, BigDecimal minimumOrder) {}

    public Promotion validate(User actor, String code, BigDecimal subtotal) throws SQLException {
        if (actor == null || !actor.hasPermission("pos.use") || actor.restaurantId() == null || actor.isSuperAdmin())
            throw new SecurityException("Tài khoản không được áp dụng khuyến mãi tại nhà hàng.");
        if (code == null || code.isBlank()) throw new IllegalArgumentException("Nhập mã khuyến mãi.");
        if (subtotal == null || subtotal.signum() < 0) throw new IllegalArgumentException("Giá trị đơn hàng không hợp lệ.");
        String sql = "SELECT code,name,discount_percent,minimum_order FROM promotions WHERE restaurant_id=? AND UPPER(code)=? AND active=1 AND starts_at<=NOW() AND ends_at>=NOW()";
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, actor.restaurantId()); p.setString(2, code.trim().toUpperCase(Locale.ROOT));
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Mã khuyến mãi không tồn tại hoặc đã hết hạn.");
                BigDecimal minimum = r.getBigDecimal(4);
                if (subtotal.compareTo(minimum) < 0) throw new IllegalArgumentException("Đơn chưa đạt giá trị tối thiểu của mã.");
                return new Promotion(r.getString(1), r.getString(2), r.getBigDecimal(3), minimum);
            }
        }
    }

    public Promotion validate(Connection c, long restaurantId, String code, BigDecimal subtotal) throws SQLException {
        if (code == null || code.isBlank()) throw new IllegalArgumentException("Mã khuyến mãi không hợp lệ.");
        String sql = "SELECT code,name,discount_percent,minimum_order FROM promotions WHERE restaurant_id=? AND UPPER(code)=? AND active=1 AND starts_at<=NOW() AND ends_at>=NOW() FOR UPDATE";
        try (PreparedStatement p = c.prepareStatement(sql)) {
            p.setLong(1, restaurantId); p.setString(2, code.trim().toUpperCase(Locale.ROOT));
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new IllegalArgumentException("Mã khuyến mãi không tồn tại hoặc đã hết hạn.");
                BigDecimal minimum = r.getBigDecimal(4);
                if (subtotal.compareTo(minimum) < 0) throw new IllegalArgumentException("Đơn chưa đạt giá trị tối thiểu của mã.");
                return new Promotion(r.getString(1), r.getString(2), r.getBigDecimal(3), minimum);
            }
        }
    }
}
