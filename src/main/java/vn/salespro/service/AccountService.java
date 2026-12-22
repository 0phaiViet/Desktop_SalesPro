package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;
import vn.salespro.util.PasswordHasher;
import java.sql.*;
import java.util.*;

public class AccountService {
    public record Account(long id,String username,String fullName,String role,Long employeeId,boolean active){}
    public record Employee(long id,String name){}
    public List<Account> list() throws SQLException {
        List<Account> rows=new ArrayList<>();String sql="SELECT u.id,u.username,u.full_name,r.code,u.employee_id,u.active FROM users u JOIN roles r ON r.id=u.role_id ORDER BY u.id";
        try(Connection c=Database.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){while(r.next()){long emp=r.getLong(5);boolean noEmployee=r.wasNull();rows.add(new Account(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),noEmployee?null:emp,r.getBoolean(6)));}}return rows;
    }
    public List<Employee> employees() throws SQLException {List<Employee> rows=new ArrayList<>();try(Connection c=Database.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT id,full_name FROM employees WHERE active=1 ORDER BY full_name")){while(r.next())rows.add(new Employee(r.getLong(1),r.getString(2)));}return rows;}
    public void save(User actor,long id,String username,String fullName,String password,String role,Long employeeId,boolean active)throws SQLException{
        if(actor==null||!actor.hasPermission("accounts.manage"))throw new SecurityException("Tài khoản không được quản lý tài khoản.");
        if(username==null||username.isBlank()||fullName==null||fullName.isBlank())throw new IllegalArgumentException("Tên đăng nhập và họ tên là bắt buộc.");
        if(id==0&&(password==null||password.length()<8))throw new IllegalArgumentException("Mật khẩu mới cần ít nhất 8 ký tự.");
        if(password!=null&&!password.isBlank()&&password.length()<8)throw new IllegalArgumentException("Mật khẩu cần ít nhất 8 ký tự.");
        if(!Set.of("ADMIN","MANAGER","STAFF").contains(role))throw new IllegalArgumentException("Vai trò không hợp lệ.");
        try(Connection c=Database.getConnection()){
            long roleId;try(PreparedStatement p=c.prepareStatement("SELECT id FROM roles WHERE code=?")){p.setString(1,role);try(ResultSet r=p.executeQuery()){if(!r.next())throw new SQLException("Vai trò chưa được khởi tạo.");roleId=r.getLong(1);}}
            String sql=id==0?"INSERT INTO users(employee_id,role_id,username,password_hash,full_name,active) VALUES(?,?,?,?,?,?)":
                    (password==null||password.isBlank()?"UPDATE users SET employee_id=?,role_id=?,username=?,full_name=?,active=? WHERE id=?":"UPDATE users SET employee_id=?,role_id=?,username=?,full_name=?,active=?,password_hash=? WHERE id=?");
            try(PreparedStatement p=c.prepareStatement(sql)){int i=1;if(employeeId==null)p.setNull(i++,Types.BIGINT);else p.setLong(i++,employeeId);p.setLong(i++,roleId);p.setString(i++,username.trim());
                if(id==0){p.setString(i++,PasswordHasher.hash(password));p.setString(i++,fullName.trim());p.setBoolean(i++,active);}
                else{p.setString(i++,fullName.trim());p.setBoolean(i++,active);if(password!=null&&!password.isBlank())p.setString(i++,PasswordHasher.hash(password));p.setLong(i++,id);}p.executeUpdate();}
        }
    }
}
