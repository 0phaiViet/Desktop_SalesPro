package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.CartLine;
import vn.salespro.model.User;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class SalesService {
    public long checkout(User user, List<CartLine> lines, String paymentMethod,
                         long customerId, long tableId) throws SQLException {
        return checkout(user, lines, paymentMethod, customerId, tableId, BigDecimal.ZERO);
    }

    public long checkout(User user, List<CartLine> lines, String paymentMethod,
                         long customerId, long tableId, BigDecimal discountPercent) throws SQLException {
        return checkout(user,lines,paymentMethod,customerId,tableId,discountPercent,BigDecimal.ZERO);
    }

    public long checkout(User user, List<CartLine> lines, String paymentMethod,
                         long customerId, long tableId, BigDecimal discountPercent,BigDecimal taxPercent) throws SQLException {
        return checkout(user,lines,paymentMethod,customerId,tableId,discountPercent,taxPercent,0);
    }

    public long checkout(User user, List<CartLine> lines, String paymentMethod,
                         long customerId, long tableId, BigDecimal discountPercent,BigDecimal taxPercent,int redeemPoints) throws SQLException {
        if (user == null) throw new IllegalArgumentException("Phiên đăng nhập không hợp lệ.");
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("Không thể thanh toán đơn hàng rỗng.");
        if (!Set.of("CASH", "TRANSFER").contains(paymentMethod)) throw new IllegalArgumentException("Phương thức thanh toán không hợp lệ.");
        if (discountPercent == null || discountPercent.signum() < 0 || discountPercent.compareTo(BigDecimal.valueOf(100)) > 0)
            throw new IllegalArgumentException("Giảm giá phải nằm trong khoảng 0–100%.");
        if (discountPercent.signum() > 0 && !user.hasPermission("discount.apply"))
            throw new SecurityException("Tài khoản không được áp dụng giảm giá.");
        if (taxPercent == null || taxPercent.signum() < 0 || taxPercent.compareTo(BigDecimal.valueOf(100)) > 0)
            throw new IllegalArgumentException("Thuế suất phải nằm trong khoảng 0–100%.");
        if(redeemPoints<0)throw new IllegalArgumentException("Điểm đổi không được âm.");
        if(redeemPoints>0&&customerId==0)throw new IllegalArgumentException("Chọn khách hàng trước khi đổi điểm.");

        BigDecimal subtotal = BigDecimal.ZERO;
        for (CartLine line : lines) {
            if (line.quantity() < 1) throw new IllegalArgumentException("Số lượng món phải lớn hơn 0.");
            subtotal = subtotal.add(line.total());
        }
        BigDecimal discount = subtotal.multiply(discountPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP).add(BigDecimal.valueOf(redeemPoints).multiply(BigDecimal.valueOf(100)));
        if(discount.compareTo(subtotal)>0)throw new IllegalArgumentException("Giảm giá và điểm đổi vượt quá tạm tính.");
        BigDecimal taxable = subtotal.subtract(discount);
        BigDecimal tax = taxable.multiply(taxPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax);

        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                if(tableId!=0)validateCheckoutTable(c,tableId);
                if(redeemPoints>0)reserveLoyalty(c,customerId,redeemPoints);
                long orderId = createPaidOrder(c, user, customerId, tableId, subtotal, discount, tax, total);
                for (CartLine line : lines) {
                    insertOrderLine(c, orderId, line);
                    consumeRecipe(c, user.id(), orderId, line);
                }
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO payments(order_id,method,amount,status,paid_at) VALUES(?,?,?,'PAID',NOW())")) {
                    p.setLong(1, orderId); p.setString(2, paymentMethod); p.setBigDecimal(3, total); p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO invoices(order_id,invoice_code,issued_at) VALUES(?,?,NOW())")) {
                    p.setLong(1, orderId); p.setString(2, "HD-" + orderId); p.executeUpdate();
                }
                if(redeemPoints>0)recordRedeemedPoints(c,customerId,orderId,redeemPoints);
                if (customerId != 0) awardLoyalty(c, customerId, orderId, total);
                if (tableId != 0) try (PreparedStatement p = c.prepareStatement("UPDATE dining_tables SET status='FREE' WHERE id=? AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND status='SEATED')")) {
                    p.setLong(1, tableId); p.setLong(2, tableId); p.executeUpdate();
                }
                c.commit();
                return orderId;
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof SQLException sql) throw sql;
                if (ex instanceof RuntimeException runtime) throw runtime;
                throw new SQLException(ex);
            } finally { c.setAutoCommit(true); }
        }
    }

    private long createPaidOrder(Connection c, User user, long customerId, long tableId,
                                 BigDecimal subtotal, BigDecimal discount,BigDecimal tax, BigDecimal total) throws SQLException {
        String sql = "INSERT INTO orders(order_code,user_id,customer_id,table_id,status,subtotal,discount,tax_amount,total,paid_at) VALUES(?,?,?,?, 'PAID',?,?,?, ?,NOW())";
        try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.setString(1, "SP-" + UUID.randomUUID().toString().substring(0,12).toUpperCase(java.util.Locale.ROOT)); p.setLong(2, user.id());
            if (customerId == 0) p.setNull(3, Types.BIGINT); else p.setLong(3, customerId);
            if (tableId == 0) p.setNull(4, Types.BIGINT); else p.setLong(4, tableId);
            p.setBigDecimal(5, subtotal); p.setBigDecimal(6, discount); p.setBigDecimal(7,tax);p.setBigDecimal(8, total); p.executeUpdate();
            try (ResultSet keys = p.getGeneratedKeys()) { if (!keys.next()) throw new SQLException("Không tạo được mã đơn hàng."); return keys.getLong(1); }
        }
    }

    private void validateCheckoutTable(Connection c,long tableId)throws SQLException{
        String status;try(PreparedStatement p=c.prepareStatement("SELECT status FROM dining_tables WHERE id=? AND active=1 FOR UPDATE")){p.setLong(1,tableId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Bàn không tồn tại hoặc đã ngừng hoạt động.");status=r.getString(1);}}
        if("FREE".equals(status)){try(PreparedStatement p=c.prepareStatement("SELECT id FROM reservations WHERE table_id=? AND status='BOOKED' AND reserved_at<DATE_ADD(NOW(),INTERVAL 120 MINUTE) AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>NOW() LIMIT 1")){p.setLong(1,tableId);try(ResultSet r=p.executeQuery()){if(r.next())throw new SQLException("Bàn sắp có lịch đặt; hãy chọn bàn khác.");}}return;}
        if("RESERVED".equals(status)){try(PreparedStatement p=c.prepareStatement("SELECT id FROM reservations r WHERE r.table_id=? AND r.status='SEATED' AND NOT EXISTS(SELECT 1 FROM orders o WHERE o.table_id=r.table_id AND o.status='OPEN') LIMIT 1")){p.setLong(1,tableId);try(ResultSet r=p.executeQuery()){if(r.next())return;}}}
        throw new SQLException("Bàn hiện không thể nhận đơn.");
    }

    private void insertOrderLine(Connection c, long orderId, CartLine line) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO order_details(order_id,product_id,quantity,unit_price,note) VALUES(?,?,?,?,?)")) {
            p.setLong(1, orderId); p.setLong(2, line.product().id()); p.setInt(3, line.quantity());
            p.setBigDecimal(4, line.product().price()); p.setString(5, line.note()); p.executeUpdate();
        }
    }

    private void consumeRecipe(Connection c, long userId, long orderId, CartLine line) throws SQLException {
        String recipeSql = "SELECT ingredient_id,quantity FROM recipes WHERE product_id=?";
        try (PreparedStatement recipe = c.prepareStatement(recipeSql)) {
            recipe.setLong(1, line.product().id());
            try (ResultSet r = recipe.executeQuery()) {
                while (r.next()) {
                    BigDecimal amount = r.getBigDecimal(2).multiply(BigDecimal.valueOf(line.quantity()));
                    try (PreparedStatement update = c.prepareStatement("UPDATE ingredients SET quantity=quantity-? WHERE id=? AND quantity>=? AND active=1")) {
                        update.setBigDecimal(1, amount); update.setLong(2, r.getLong(1)); update.setBigDecimal(3, amount);
                        if (update.executeUpdate() != 1) throw new SQLException("Không đủ tồn kho nguyên liệu để thanh toán.");
                    }
                    inventoryEntry(c, r.getLong(1), "OUT", amount, "ORDER", orderId, userId);
                }
            }
        }
    }

    private void awardLoyalty(Connection c, long customerId, long orderId, BigDecimal total) throws SQLException {
        int points = total.divideToIntegralValue(BigDecimal.valueOf(10_000)).intValue();
        if (points <= 0) return;
        try (PreparedStatement p = c.prepareStatement("UPDATE customers SET loyalty_points=loyalty_points+? WHERE id=? AND active=1")) {
            p.setInt(1, points); p.setLong(2, customerId);
            if (p.executeUpdate() != 1) throw new SQLException("Khách hàng không còn hoạt động.");
        }
        try (PreparedStatement p = c.prepareStatement("INSERT INTO loyalty_transactions(customer_id,order_id,points) VALUES(?,?,?)")) {
            p.setLong(1, customerId); p.setLong(2, orderId); p.setInt(3, points); p.executeUpdate();
        }
    }

    private void reserveLoyalty(Connection c,long customerId,int points)throws SQLException{
        try(PreparedStatement p=c.prepareStatement("SELECT loyalty_points FROM customers WHERE id=? AND active=1 FOR UPDATE")){p.setLong(1,customerId);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Không tìm thấy khách hàng.");if(r.getInt(1)<points)throw new SQLException("Khách hàng không đủ điểm để đổi.");}}
        try(PreparedStatement p=c.prepareStatement("UPDATE customers SET loyalty_points=loyalty_points-? WHERE id=?")){p.setInt(1,points);p.setLong(2,customerId);p.executeUpdate();}
    }
    private void recordRedeemedPoints(Connection c,long customerId,long orderId,int points)throws SQLException{
        try(PreparedStatement p=c.prepareStatement("INSERT INTO loyalty_transactions(customer_id,order_id,points) VALUES(?,?,?)")){p.setLong(1,customerId);p.setLong(2,orderId);p.setInt(3,-points);p.executeUpdate();}
    }

    public void refund(User actor, long orderId, String reason) throws SQLException {
        if (actor == null || !actor.hasPermission("refunds.manage")) throw new SecurityException("Tài khoản không được hoàn tiền.");
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Cần nhập lý do hoàn tiền.");
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                Long customerId = null;
                BigDecimal refundAmount;
                try (PreparedStatement lock = c.prepareStatement("SELECT status,customer_id,total FROM orders WHERE id=? FOR UPDATE")) {
                    lock.setLong(1, orderId);
                    try (ResultSet r = lock.executeQuery()) {
                        if (!r.next()) throw new SQLException("Không tìm thấy đơn hàng.");
                        if (!"PAID".equals(r.getString(1))) throw new SQLException("Đơn hàng này không còn ở trạng thái đã thanh toán.");
                        long customer = r.getLong(2); if (!r.wasNull()) customerId = customer;
                        refundAmount = r.getBigDecimal(3);
                    }
                }
                String q = "SELECT d.product_id,d.quantity,r.ingredient_id,r.quantity FROM order_details d LEFT JOIN recipes r ON r.product_id=d.product_id WHERE d.order_id=?";
                try (PreparedStatement p = c.prepareStatement(q)) {
                    p.setLong(1, orderId);
                    try (ResultSet r = p.executeQuery()) {
                        while (r.next()) if (r.getObject(3) != null) {
                            long ingredientId = r.getLong(3);
                            BigDecimal amount = r.getBigDecimal(4).multiply(BigDecimal.valueOf(r.getInt(2)));
                            try (PreparedStatement update = c.prepareStatement("UPDATE ingredients SET quantity=quantity+? WHERE id=?")) {
                                update.setBigDecimal(1, amount); update.setLong(2, ingredientId); update.executeUpdate();
                            }
                            inventoryEntry(c, ingredientId, "IN", amount, "REFUND", orderId, actor.id());
                        }
                    }
                }
                try (PreparedStatement p = c.prepareStatement("UPDATE orders SET status='REFUNDED' WHERE id=? AND status='PAID'")) {
                    p.setLong(1, orderId); if (p.executeUpdate() != 1) throw new SQLException("Đơn đã được xử lý ở nơi khác.");
                }
                try (PreparedStatement p = c.prepareStatement("UPDATE payments SET status='REFUNDED' WHERE order_id=? AND status='PAID'")) {
                    p.setLong(1, orderId); p.executeUpdate();
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO refunds(order_id,user_id,amount,reason,refunded_at) VALUES(?,?,?,?,NOW())")) {
                    p.setLong(1, orderId); p.setLong(2, actor.id()); p.setBigDecimal(3, refundAmount); p.setString(4, reason.trim()); p.executeUpdate();
                }
                if (customerId != null) reverseLoyalty(c, orderId, customerId);
                try (PreparedStatement p = c.prepareStatement("UPDATE dining_tables t JOIN orders o ON o.table_id=t.id SET t.status='FREE' WHERE o.id=?")) {
                    p.setLong(1, orderId); p.executeUpdate();
                }
                c.commit();
            } catch (Exception ex) {
                c.rollback();
                if (ex instanceof SQLException sql) throw sql;
                if (ex instanceof RuntimeException runtime) throw runtime;
                throw new SQLException(ex);
            } finally { c.setAutoCommit(true); }
        }
    }

    private void reverseLoyalty(Connection c, long orderId, long customerId) throws SQLException {
        try (PreparedStatement q = c.prepareStatement("SELECT COALESCE(SUM(points),0) FROM loyalty_transactions WHERE order_id=?")) {
            q.setLong(1, orderId);
            try (ResultSet r = q.executeQuery()) { r.next(); int points = r.getInt(1);
                if (points != 0) {
                    try (PreparedStatement update = c.prepareStatement("UPDATE customers SET loyalty_points=GREATEST(0,loyalty_points-?) WHERE id=?")) { update.setInt(1, points); update.setLong(2, customerId); update.executeUpdate(); }
                    try (PreparedStatement insert = c.prepareStatement("INSERT INTO loyalty_transactions(customer_id,order_id,points) VALUES(?,?,?)")) { insert.setLong(1, customerId); insert.setLong(2, orderId); insert.setInt(3, -points); insert.executeUpdate(); }
                }
            }
        }
    }

    private void inventoryEntry(Connection c, long ingredientId, String kind, BigDecimal amount,
                                String reference, long referenceId, long userId) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO inventory_transactions(ingredient_id,kind,quantity,reference_type,reference_id,user_id) VALUES(?,?,?,?,?,?)")) {
            p.setLong(1, ingredientId); p.setString(2, kind); p.setBigDecimal(3, amount); p.setString(4, reference);
            p.setLong(5, referenceId); p.setLong(6, userId); p.executeUpdate();
        }
    }
}
