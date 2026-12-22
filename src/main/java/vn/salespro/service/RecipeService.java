package vn.salespro.service;

import vn.salespro.config.Database;
import java.math.BigDecimal;
import java.sql.*;
import java.util.*;

public class RecipeService {
    public List<List<Object>> list(long productId)throws SQLException{
        List<List<Object>> rows=new ArrayList<>();String sql="SELECT r.ingredient_id,i.name,i.unit,r.quantity FROM recipes r JOIN ingredients i ON i.id=r.ingredient_id WHERE r.product_id=? AND i.active=1 ORDER BY i.name";
        try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,productId);try(ResultSet r=p.executeQuery()){while(r.next())rows.add(List.of(r.getLong(1),r.getString(2),r.getString(3),r.getBigDecimal(4)));}}return rows;
    }
    public void save(long productId,long ingredientId,BigDecimal quantity)throws SQLException{
        if(quantity==null||quantity.signum()<=0)throw new IllegalArgumentException("Định mức phải lớn hơn 0.");
        String sql="INSERT INTO recipes(product_id,ingredient_id,quantity) VALUES(?,?,?) ON DUPLICATE KEY UPDATE quantity=VALUES(quantity)";
        try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement(sql)){p.setLong(1,productId);p.setLong(2,ingredientId);p.setBigDecimal(3,quantity);p.executeUpdate();}
    }
    public void delete(long productId,long ingredientId)throws SQLException{try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement("DELETE FROM recipes WHERE product_id=? AND ingredient_id=?")){p.setLong(1,productId);p.setLong(2,ingredientId);p.executeUpdate();}}
}
