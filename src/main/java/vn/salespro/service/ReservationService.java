package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;

public class ReservationService {
    public record Reservation(long id, String table, String guest, String phone, int partySize,
                              LocalDateTime startsAt, LocalDateTime endsAt, String status, String note) {}

    public List<Reservation> list(User actor) throws SQLException {
        require(actor);
        String sql = "SELECT r.id,t.table_code,r.guest_name,r.phone,r.party_size,r.reserved_at,"
                + "DATE_ADD(r.reserved_at,INTERVAL r.duration_minutes MINUTE),r.status,COALESCE(r.note,'') "
                + "FROM reservations r JOIN dining_tables t ON t.id=r.table_id "
                + "ORDER BY r.reserved_at DESC,r.id DESC";
        List<Reservation> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) rows.add(new Reservation(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                    r.getInt(5), r.getTimestamp(6).toLocalDateTime(), r.getTimestamp(7).toLocalDateTime(),
                    r.getString(8), r.getString(9)));
        }
        return rows;
    }

    public Set<Long> checkedInTables(User actor) throws SQLException {
        if(actor==null||(!actor.hasPermission("pos.use")&&!actor.hasPermission("reservations.manage")))throw new SecurityException("Tài khoản không được xem trạng thái đặt bàn.");
        Set<Long> ids = new LinkedHashSet<>();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT DISTINCT table_id FROM reservations WHERE status='SEATED'")) {
            while (r.next()) ids.add(r.getLong(1));
        }
        return ids;
    }

    public Set<Long> bookedSoonTables(User actor) throws SQLException {
        if(actor==null||(!actor.hasPermission("pos.use")&&!actor.hasPermission("reservations.manage")))throw new SecurityException("Tài khoản không được xem trạng thái đặt bàn.");
        Set<Long> ids = new LinkedHashSet<>();
        String sql = "SELECT DISTINCT table_id FROM reservations WHERE status='BOOKED' "
                + "AND reserved_at < DATE_ADD(NOW(),INTERVAL 120 MINUTE) "
                + "AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>NOW()";
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) ids.add(r.getLong(1));
        }
        return ids;
    }

    public long create(User user, long tableId, String guestName, String phone, int partySize,
                       LocalDateTime startsAt, String note) throws SQLException {
        require(user);
        if (guestName == null || guestName.isBlank()) throw new IllegalArgumentException("Tên khách đặt bàn là bắt buộc.");
        if (phone == null || phone.isBlank()) throw new IllegalArgumentException("Số điện thoại liên hệ là bắt buộc.");
        if (partySize < 1 || partySize > 50) throw new IllegalArgumentException("Số khách phải từ 1 đến 50.");
        if (startsAt == null || startsAt.isBefore(LocalDateTime.now().minusMinutes(5)))
            throw new IllegalArgumentException("Thời gian đặt bàn không được ở quá khứ.");

        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                String tableStatus;
                try (PreparedStatement p = c.prepareStatement("SELECT status FROM dining_tables WHERE id=? AND active=1 FOR UPDATE")) {
                    p.setLong(1, tableId);
                    try (ResultSet r = p.executeQuery()) {
                        if (!r.next()) throw new SQLException("Bàn đã bị xóa hoặc không còn hoạt động.");
                        tableStatus = r.getString(1);
                    }
                }
                if ("SERVING".equals(tableStatus) && startsAt.isBefore(LocalDateTime.now().plusMinutes(120)))
                    throw new SQLException("Bàn đang phục vụ; không thể đặt vào hai giờ tới.");
                String conflict = "SELECT id FROM reservations WHERE table_id=? AND status IN ('BOOKED','SEATED') "
                        + "AND reserved_at < DATE_ADD(?,INTERVAL 120 MINUTE) "
                        + "AND DATE_ADD(reserved_at,INTERVAL duration_minutes MINUTE)>? LIMIT 1";
                try (PreparedStatement p = c.prepareStatement(conflict)) {
                    Timestamp start = Timestamp.valueOf(startsAt);
                    p.setLong(1, tableId);
                    p.setTimestamp(2, start);
                    p.setTimestamp(3, start);
                    try (ResultSet r = p.executeQuery()) {
                        if (r.next()) throw new SQLException("Bàn này đã có lịch đặt giao với khung giờ đã chọn.");
                    }
                }
                String insert = "INSERT INTO reservations(table_id,created_by,guest_name,phone,party_size,reserved_at,duration_minutes,note) "
                        + "VALUES(?,?,?,?,?,?,120,?)";
                try (PreparedStatement p = c.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
                    p.setLong(1, tableId);
                    p.setLong(2, user.id());
                    p.setString(3, guestName.trim());
                    p.setString(4, phone.trim());
                    p.setInt(5, partySize);
                    p.setTimestamp(6, Timestamp.valueOf(startsAt));
                    if (note == null || note.isBlank()) p.setNull(7, Types.VARCHAR); else p.setString(7, note.trim());
                    p.executeUpdate();
                    try (ResultSet keys = p.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("Không lấy được mã đặt bàn vừa tạo.");
                        long id = keys.getLong(1);
                        c.commit();
                        return id;
                    }
                }
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    public void cancel(User actor,long reservationId) throws SQLException {
        require(actor);
        transition(reservationId, "CANCELLED");
    }

    public void seat(User actor,long reservationId) throws SQLException {
        require(actor);
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                long tableId = transitionInTransaction(c, reservationId, "SEATED", "BOOKED");
                try (PreparedStatement p = c.prepareStatement("UPDATE dining_tables SET status='RESERVED' WHERE id=? AND active=1 AND status IN ('FREE','RESERVED')")) {
                    p.setLong(1, tableId);
                    if (p.executeUpdate() != 1) throw new SQLException("Bàn hiện không thể nhận khách; kiểm tra đơn đang phục vụ.");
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

    public void complete(User actor,long reservationId) throws SQLException {
        require(actor);
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                long tableId = transitionInTransaction(c, reservationId, "COMPLETED", "SEATED");
                try (PreparedStatement p = c.prepareStatement("UPDATE dining_tables SET status='FREE' WHERE id=? "
                        + "AND NOT EXISTS(SELECT 1 FROM orders WHERE table_id=? AND status='OPEN') "
                        + "AND NOT EXISTS(SELECT 1 FROM reservations WHERE table_id=? AND status='SEATED')")) {
                    p.setLong(1, tableId);
                    p.setLong(2, tableId);
                    p.setLong(3, tableId);
                    p.executeUpdate();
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

    private void transition(long reservationId, String next) throws SQLException {
        try (Connection c = Database.getConnection()) {
            c.setAutoCommit(false);
            try {
                transitionInTransaction(c, reservationId, next, "BOOKED");
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    private long transitionInTransaction(Connection c, long reservationId, String next, String expected) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("UPDATE reservations SET status=? WHERE id=? AND status=?")) {
            p.setString(1, next);
            p.setLong(2, reservationId);
            p.setString(3, expected);
            if (p.executeUpdate() != 1) throw new SQLException("Đặt bàn không tồn tại hoặc đã được xử lý.");
        }
        try (PreparedStatement p = c.prepareStatement("SELECT table_id FROM reservations WHERE id=?")) {
            p.setLong(1, reservationId);
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) throw new SQLException("Không tìm thấy bàn của đặt chỗ.");
                return r.getLong(1);
            }
        }
    }

    private void require(User actor){if(actor==null||!actor.hasPermission("reservations.manage"))throw new SecurityException("Tài khoản không được quản lý đặt bàn.");}
}
