package vn.salespro.service;
import vn.salespro.config.Database;import vn.salespro.model.User;import java.sql.*;import java.util.*;

/** Whitelisted catalog operations; controllers never construct SQL. */
public class CatalogService {
 private record Spec(String table,String id,String[] fields,String[] labels,String query){}
 private static final Map<String,Spec> SPECS=Map.of(
  "customers",new Spec("customers","id",new String[]{"full_name","phone","address"},new String[]{"Họ tên","Điện thoại","Địa chỉ"},"SELECT id,full_name,phone,address,loyalty_points FROM customers WHERE active=1 ORDER BY id DESC"),
  "suppliers",new Spec("suppliers","id",new String[]{"name","phone","address"},new String[]{"Nhà cung cấp","Điện thoại","Địa chỉ"},"SELECT id,name,phone,address FROM suppliers WHERE active=1 ORDER BY name"),
  "ingredients",new Spec("ingredients","id",new String[]{"name","unit","quantity","minimum_quantity"},new String[]{"Nguyên liệu","Đơn vị","Tồn kho","Tồn tối thiểu"},"SELECT id,name,unit,quantity,minimum_quantity FROM ingredients WHERE active=1 ORDER BY name"),
  "employees",new Spec("employees","id",new String[]{"full_name","phone","position"},new String[]{"Họ tên","Điện thoại","Chức vụ"},"SELECT id,full_name,phone,position FROM employees WHERE active=1 ORDER BY id DESC"),
  "tables",new Spec("dining_tables","id",new String[]{"table_code","area","status"},new String[]{"Mã bàn","Khu vực","Trạng thái"},"SELECT id,table_code,area,status FROM dining_tables WHERE active=1 ORDER BY area,table_code"),
  "inventory_history",new Spec("inventory_transactions","id",new String[]{},new String[]{"ID","Nguyên liệu","Loại","Số lượng","Tham chiếu","Ngày ghi nhận","Nhân viên"},"SELECT t.id,i.name,t.kind,t.quantity,CONCAT(COALESCE(t.reference_type,''),' ',COALESCE(t.reference_id,'')),t.created_at,u.full_name FROM inventory_transactions t JOIN ingredients i ON i.id=t.ingredient_id JOIN users u ON u.id=t.user_id ORDER BY t.id DESC LIMIT 1000"),
  "orders",new Spec("orders","id",new String[]{},new String[]{"Mã","Mã đơn hàng","Trạng thái","Tổng tiền","Thanh toán lúc","Nhân viên"},"SELECT o.id,o.order_code,o.status,o.total,o.paid_at,u.full_name FROM orders o JOIN users u ON u.id=o.user_id ORDER BY o.id DESC LIMIT 500"),
  "invoices",new Spec("invoices","id",new String[]{},new String[]{"Mã","Mã hóa đơn","Đơn hàng","Tổng tiền","Ngày phát hành","Trạng thái","Order ID"},"SELECT i.id,i.invoice_code,o.order_code,o.total,i.issued_at,o.status,o.id FROM invoices i JOIN orders o ON o.id=i.order_id ORDER BY i.id DESC LIMIT 500")
 );
 public List<String> columns(String key)throws SQLException{return List.of(SPECS.get(key).labels());}
 public List<List<Object>> list(String key){Spec s=spec(key);List<List<Object>> rows=new ArrayList<>();try(Connection c=Database.getConnection();Statement st=c.createStatement();ResultSet r=st.executeQuery(s.query)){ResultSetMetaData md=r.getMetaData();while(r.next()){List<Object> row=new ArrayList<>();for(int i=1;i<=md.getColumnCount();i++)row.add(r.getObject(i));rows.add(row);}}catch(SQLException e){throw new IllegalStateException("Không tải được dữ liệu: "+e.getMessage(),e);}return rows;}
 public List<List<Object>> customerHistory(User actor,long customerId)throws SQLException{require(actor,"customers.manage");List<List<Object>> rows=new ArrayList<>();String sql="SELECT o.order_code,o.status,o.total,o.paid_at FROM orders o WHERE o.customer_id=? ORDER BY o.id DESC";try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,customerId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(List.of(r.getString(1),r.getString(2),r.getBigDecimal(3),r.getTimestamp(4)==null?"":r.getTimestamp(4)));}}return rows;}
 public void setTableStatus(User actor,long tableId,String status)throws SQLException{require(actor,"tables.manage");if(!Set.of("FREE","SERVING","RESERVED").contains(status))throw new IllegalArgumentException("Trạng thái bàn không hợp lệ.");try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement("UPDATE dining_tables SET status=? WHERE id=? AND active=1")){p.setString(1,status);p.setLong(2,tableId);if(p.executeUpdate()!=1)throw new SQLException("Không tìm thấy bàn.");}}
 public void save(User actor,String key,long id,List<String> values)throws SQLException{require(actor,permissionFor(key));Spec s=spec(key);if(s.fields.length==0)throw new IllegalArgumentException("Danh sách này chỉ xem được.");if(values.size()!=s.fields.length)throw new IllegalArgumentException("Thiếu dữ liệu.");String sql;if(id==0)sql="INSERT INTO "+s.table+"("+String.join(",",s.fields)+") VALUES("+String.join(",",Collections.nCopies(s.fields.length,"?"))+")";else{List<String> setters=Arrays.stream(s.fields).map(f->f+"=?").toList();sql="UPDATE "+s.table+" SET "+String.join(",",setters)+" WHERE "+s.id+"=?";}try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement(sql)){for(int i=0;i<values.size();i++)p.setString(i+1,values.get(i));if(id!=0)p.setLong(values.size()+1,id);p.executeUpdate();}}
 public void delete(User actor,String key,long id)throws SQLException{require(actor,permissionFor(key));Spec s=spec(key);if(s.fields.length==0)throw new IllegalArgumentException("Danh sách này chỉ xem được.");try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement("UPDATE "+s.table+" SET active=0 WHERE "+s.id+"=?")){p.setLong(1,id);p.executeUpdate();}}
  public void receiveStock(User actor,long ingredientId,java.math.BigDecimal quantity)throws SQLException{
   require(actor,"inventory.manage");
   if(quantity.signum()<=0)throw new IllegalArgumentException("Số lượng nhập phải lớn hơn 0.");
   try(Connection c=Database.getConnection()){
    c.setAutoCommit(false);
    try{
     try(PreparedStatement p=c.prepareStatement("UPDATE ingredients SET quantity=quantity+? WHERE id=? AND active=1")){p.setBigDecimal(1,quantity);p.setLong(2,ingredientId);if(p.executeUpdate()!=1)throw new SQLException("Không tìm thấy nguyên liệu.");}
     try(PreparedStatement p=c.prepareStatement("INSERT INTO inventory_transactions(ingredient_id,kind,quantity,reference_type,user_id) VALUES(?,'IN',?,'MANUAL',?)")){p.setLong(1,ingredientId);p.setBigDecimal(2,quantity);p.setLong(3,actor.id());p.executeUpdate();}
     c.commit();
    }catch(SQLException e){c.rollback();throw e;}finally{c.setAutoCommit(true);}
   }
  }
 private String permissionFor(String key){return switch(key){case "customers"->"customers.manage";case "suppliers"->"suppliers.manage";case "ingredients","inventory_history"->"inventory.manage";case "employees"->"employees.manage";case "tables"->"tables.manage";default->throw new IllegalArgumentException("Module không có quyền cập nhật.");};}
 private void require(User actor,String code){if(actor==null||!actor.hasPermission(code))throw new SecurityException("Tài khoản không có quyền: "+code);}
 private Spec spec(String k){Spec s=SPECS.get(k);if(s==null)throw new IllegalArgumentException("Module không hỗ trợ");return s;}
}
