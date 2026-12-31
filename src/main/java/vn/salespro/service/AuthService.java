package vn.salespro.service;

import java.sql.SQLException;
import vn.salespro.dao.UserDao;
import vn.salespro.model.User;

public class AuthService {
  private final UserDao dao = new UserDao();

  public User login(String username, String password) throws SQLException {
    if (username == null || username.isBlank() || password == null || password.isEmpty())
      throw new IllegalArgumentException("Vui lòng nhập tên đăng nhập và mật khẩu.");
    return dao.authenticate(username, password);
  }
}
