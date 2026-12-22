package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;
import java.sql.*;

public class ShiftService {
    public boolean isOpen(User user) throws SQLException {
        requirePermission(user);
        try (Connection c=Database.getConnection(); PreparedStatement p=c.prepareStatement(
                "SELECT COUNT(*) FROM work_shifts w JOIN users u ON u.employee_id=w.employee_id AND u.restaurant_id=w.restaurant_id WHERE u.id=? AND u.restaurant_id=? AND w.restaurant_id=? AND w.status='OPEN'")) {
            p.setLong(1,user.id());p.setLong(2,tenant(user));p.setLong(3,tenant(user)); try(ResultSet r=p.executeQuery()){r.next();return r.getInt(1)>0;}
        }
    }
    public void start(User user) throws SQLException {
        requirePermission(user);
        try(Connection c=Database.getConnection()){
            c.setAutoCommit(false);
            try{
                long employeeId;
                try(PreparedStatement p=c.prepareStatement("SELECT employee_id FROM users WHERE id=? AND restaurant_id=? FOR UPDATE")){
                    p.setLong(1,user.id());p.setLong(2,tenant(user));try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Không tìm thấy tài khoản.");employeeId=r.getLong(1);if(r.wasNull())throw new SQLException("Tài khoản chưa được gắn với hồ sơ nhân viên.");}
                }
                try(PreparedStatement p=c.prepareStatement("SELECT id FROM work_shifts WHERE employee_id=? AND restaurant_id=? AND status='OPEN'")){
                    p.setLong(1,employeeId);p.setLong(2,tenant(user));try(ResultSet r=p.executeQuery()){if(r.next())throw new SQLException("Bạn đang có ca làm đang mở.");}
                }
                try(PreparedStatement p=c.prepareStatement("INSERT INTO work_shifts(restaurant_id,employee_id,started_at,status) VALUES(?,?,NOW(),'OPEN')")){p.setLong(1,tenant(user));p.setLong(2,employeeId);p.executeUpdate();}
                c.commit();
            }catch(SQLException e){c.rollback();throw e;}finally{c.setAutoCommit(true);}
        }
    }
    public void end(User user) throws SQLException {
        requirePermission(user);
        try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement(
                "UPDATE work_shifts w JOIN users u ON u.employee_id=w.employee_id AND u.restaurant_id=w.restaurant_id SET w.ended_at=NOW(),w.status='CLOSED' WHERE u.id=? AND u.restaurant_id=? AND w.restaurant_id=? AND w.status='OPEN'")){
            p.setLong(1,user.id());p.setLong(2,tenant(user));p.setLong(3,tenant(user));if(p.executeUpdate()!=1)throw new SQLException("Không có ca làm đang mở để kết thúc.");
        }
    }

    private void requirePermission(User user) {
        if (user == null || !user.hasPermission("shifts.manage")) throw new SecurityException("Tài khoản không được quản lý ca làm.");
    }
    private long tenant(User user){if(user==null||user.restaurantId()==null||user.isSuperAdmin())throw new SecurityException("Ca làm phải thuộc nhà hàng.");return user.restaurantId();}
}
