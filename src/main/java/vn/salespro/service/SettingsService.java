package vn.salespro.service;

import vn.salespro.config.Database;
import vn.salespro.model.User;
import java.math.BigDecimal;
import java.sql.*;

public class SettingsService {
    public BigDecimal taxRate() throws SQLException {
        try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement("SELECT setting_value FROM app_settings WHERE setting_key='tax_percent'")){
            try(ResultSet r=p.executeQuery()){if(!r.next())return BigDecimal.ZERO;return new BigDecimal(r.getString(1));}
        }
    }
    public void setTaxRate(User actor,BigDecimal rate)throws SQLException{
        if(actor==null||!actor.hasPermission("settings.manage"))throw new SecurityException("Tài khoản không được thay đổi thuế.");
        if(rate==null||rate.signum()<0||rate.compareTo(BigDecimal.valueOf(100))>0)throw new IllegalArgumentException("Thuế suất phải nằm trong khoảng 0–100%.");
        try(Connection c=Database.getConnection();PreparedStatement p=c.prepareStatement("INSERT INTO app_settings(setting_key,setting_value) VALUES('tax_percent',?) ON DUPLICATE KEY UPDATE setting_value=VALUES(setting_value)")){p.setString(1,rate.stripTrailingZeros().toPlainString());p.executeUpdate();}
    }
}
