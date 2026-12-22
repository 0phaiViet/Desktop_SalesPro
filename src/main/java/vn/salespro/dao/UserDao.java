package vn.salespro.dao;

import vn.salespro.config.Database;
import vn.salespro.model.User;
import vn.salespro.util.PasswordHasher;

import java.sql.*;
import java.util.LinkedHashSet;
import java.util.Set;

public class UserDao {
    public User authenticate(String username, String password) throws SQLException {
        long userId;
        long roleId;
        String login;
        String fullName;
        String role;
        String passwordHash;
        Long restaurantId;
        try (Connection c = Database.getConnection(); PreparedStatement p = c.prepareStatement(
                "SELECT u.id,u.username,u.full_name,r.id,r.code,u.password_hash,u.restaurant_id FROM users u JOIN roles r ON r.id=u.role_id LEFT JOIN restaurants t ON t.id=u.restaurant_id WHERE u.username=? AND u.active=1 AND (r.code='SUPER_ADMIN' OR t.active=1)")) {
            p.setString(1, username.trim());
            try (ResultSet r = p.executeQuery()) {
                if (!r.next()) return null;
                userId = r.getLong(1);
                login = r.getString(2);
                fullName = r.getString(3);
                roleId = r.getLong(4);
                role = r.getString(5);
                passwordHash = r.getString(6);
                long tenant = r.getLong(7);
                restaurantId = r.wasNull() ? null : tenant;
            }
            if (!PasswordHasher.verify(password, passwordHash)) return null;
            Set<String> permissions = new LinkedHashSet<>();
            try (PreparedStatement grants = c.prepareStatement("SELECT permission_code FROM role_permissions WHERE role_id=? AND restaurant_id=COALESCE(?,1) ORDER BY permission_code")) {
                grants.setLong(1, roleId);
                if(restaurantId==null)grants.setNull(2,Types.BIGINT);else grants.setLong(2,restaurantId);
                try (ResultSet r = grants.executeQuery()) { while (r.next()) permissions.add(r.getString(1)); }
            }
            return new User(userId, login, fullName, role, permissions, restaurantId);
        }
    }
}
