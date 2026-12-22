package vn.salespro.service;

import vn.salespro.config.Database;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class ReportService {
    public record Report(List<String> columns, List<List<Object>> rows) {}

    public List<List<Object>> revenue(LocalDate from, LocalDate to) throws SQLException {
        return query("SELECT DATE(paid_at),COUNT(*),SUM(total),AVG(total) FROM orders WHERE status='PAID' AND DATE(paid_at) BETWEEN ? AND ? GROUP BY DATE(paid_at) ORDER BY DATE(paid_at)", from, to);
    }

    public Report report(String kind, LocalDate from, LocalDate to) throws SQLException {
        String sql;
        List<String> columns;
        switch (kind) {
            case "revenue" -> { columns=List.of("Ngày","Đơn hàng","Doanh thu","Giá trị TB");sql="SELECT DATE(paid_at),COUNT(*),SUM(total),AVG(total) FROM orders WHERE status='PAID' AND DATE(paid_at) BETWEEN ? AND ? GROUP BY DATE(paid_at) ORDER BY DATE(paid_at)"; }
            case "products" -> { columns=List.of("Món","Số lượng","Doanh thu","Lợi nhuận ước tính");sql="SELECT p.name,COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity ELSE 0 END),0),COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity*d.unit_price ELSE 0 END),0),COALESCE(SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity*(d.unit_price-COALESCE((SELECT SUM(r.quantity*i.unit_cost) FROM recipes r JOIN ingredients i ON i.id=r.ingredient_id WHERE r.product_id=p.id),0)) ELSE 0 END),0) FROM products p LEFT JOIN order_details d ON d.product_id=p.id LEFT JOIN orders o ON o.id=d.order_id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? WHERE p.active=1 GROUP BY p.id,p.name ORDER BY SUM(CASE WHEN o.id IS NOT NULL THEN d.quantity*d.unit_price ELSE 0 END) DESC"; }
            case "customers" -> { columns=List.of("Khách hàng","Điện thoại","Số đơn","Tổng chi tiêu");sql="SELECT c.full_name,c.phone,COUNT(o.id),COALESCE(SUM(o.total),0) FROM customers c LEFT JOIN orders o ON o.customer_id=c.id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? WHERE c.active=1 GROUP BY c.id,c.full_name,c.phone ORDER BY SUM(o.total) DESC"; }
            case "peak" -> { columns=List.of("Khung giờ","Đơn hàng","Doanh thu");sql="SELECT HOUR(paid_at),COUNT(*),SUM(total) FROM orders WHERE status='PAID' AND DATE(paid_at) BETWEEN ? AND ? GROUP BY HOUR(paid_at) ORDER BY COUNT(*) DESC"; }
            case "employees" -> { columns=List.of("Nhân viên","Số đơn","Doanh thu");sql="SELECT u.full_name,COUNT(o.id),COALESCE(SUM(o.total),0) FROM users u LEFT JOIN orders o ON o.user_id=u.id AND o.status='PAID' AND DATE(o.paid_at) BETWEEN ? AND ? GROUP BY u.id,u.full_name ORDER BY SUM(o.total) DESC"; }
            case "inventory" -> { columns=List.of("Nguyên liệu","Đơn vị","Tồn kho","Mức tối thiểu","Giá trị tồn");sql="SELECT name,unit,quantity,minimum_quantity,quantity*unit_cost FROM ingredients WHERE active=1 ORDER BY quantity<=minimum_quantity DESC,name"; }
            default -> throw new IllegalArgumentException("Loại báo cáo không hợp lệ.");
        }
        return new Report(columns, "inventory".equals(kind)?query(sql):query(sql,from,to));
    }

    private List<List<Object>> query(String sql, LocalDate from, LocalDate to) throws SQLException {
        try (Connection c=Database.getConnection(); PreparedStatement p=c.prepareStatement(sql)) {
            p.setDate(1,java.sql.Date.valueOf(from));p.setDate(2,java.sql.Date.valueOf(to));return collect(p);
        }
    }
    private List<List<Object>> query(String sql) throws SQLException {
        try (Connection c=Database.getConnection(); Statement s=c.createStatement(); ResultSet r=s.executeQuery(sql)) { return collect(r); }
    }
    private List<List<Object>> collect(PreparedStatement p) throws SQLException { try(ResultSet r=p.executeQuery()){return collect(r);} }
    private List<List<Object>> collect(ResultSet r) throws SQLException {
        List<List<Object>> rows=new ArrayList<>();int count=r.getMetaData().getColumnCount();
        while(r.next()){List<Object> row=new ArrayList<>();for(int i=1;i<=count;i++)row.add(r.getObject(i));rows.add(row);}return rows;
    }
    public BigDecimal inventoryValue() throws SQLException {
        try(Connection c=Database.getConnection();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT COALESCE(SUM(quantity*unit_cost),0) FROM ingredients WHERE active=1")){r.next();return r.getBigDecimal(1);}
    }
}
