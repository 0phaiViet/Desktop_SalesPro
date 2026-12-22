package vn.salespro.service;

import vn.salespro.config.Database;
import java.math.BigDecimal;
import java.sql.*;
import java.util.Locale;

public class InvoiceService {
    public String text(long orderId) throws SQLException {
        StringBuilder out=new StringBuilder();String header="SELECT o.order_code,o.status,o.subtotal,o.discount,o.tax_amount,o.total,o.paid_at,u.full_name,COALESCE(c.full_name,'Khách lẻ'),COALESCE(p.method,'') FROM orders o JOIN users u ON u.id=o.user_id LEFT JOIN customers c ON c.id=o.customer_id LEFT JOIN payments p ON p.order_id=o.id WHERE o.id=?";
        try(Connection c=Database.getConnection();PreparedStatement q=c.prepareStatement(header)){
            q.setLong(1,orderId);try(ResultSet r=q.executeQuery()){
                if(!r.next())throw new SQLException("Không tìm thấy hóa đơn.");
                out.append("SALES PRO\nHÓA ĐƠN ").append(r.getString(1)).append("\n");out.append("Thời gian: ").append(r.getTimestamp(7)).append("\nNhân viên: ").append(r.getString(8)).append("\nKhách hàng: ").append(r.getString(9)).append("\n");
                out.append("----------------------------------------\n");
                try(PreparedStatement lines=c.prepareStatement("SELECT p.name,d.quantity,d.unit_price,d.note FROM order_details d JOIN products p ON p.id=d.product_id WHERE d.order_id=? ORDER BY d.id")){
                    lines.setLong(1,orderId);try(ResultSet item=lines.executeQuery()){while(item.next()){BigDecimal line=item.getBigDecimal(3).multiply(BigDecimal.valueOf(item.getInt(2)));out.append(String.format(Locale.US,"%s  x%d  %,.0f = %,.0f%n",item.getString(1),item.getInt(2),item.getBigDecimal(3),line));if(item.getString(4)!=null&&!item.getString(4).isBlank())out.append("  Ghi chú: ").append(item.getString(4)).append('\n');}}
                }
                out.append("----------------------------------------\nTạm tính: ").append(String.format(Locale.US,"%,.0f",r.getBigDecimal(3))).append(" ₫\nGiảm giá: ").append(String.format(Locale.US,"%,.0f",r.getBigDecimal(4))).append(" ₫\nThuế: ").append(String.format(Locale.US,"%,.0f",r.getBigDecimal(5))).append(" ₫\nTỔNG CỘNG: ").append(String.format(Locale.US,"%,.0f",r.getBigDecimal(6))).append(" ₫\nThanh toán: ").append(r.getString(10)).append("\nTrạng thái: ").append(r.getString(2));
            }
        }
        return out.toString();
    }
}
