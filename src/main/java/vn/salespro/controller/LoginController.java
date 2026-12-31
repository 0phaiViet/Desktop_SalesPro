package vn.salespro.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.stage.Stage;
import vn.salespro.model.User;
import vn.salespro.service.AuthService;

public class LoginController {

  @FXML private TextField username;
  @FXML private PasswordField password;
  @FXML private Label hint;
  @FXML private Button loginButton;
  private Stage stage;
  private final AuthService auth = new AuthService();

  @FXML
  private void initialize() {
    Canvas icon = new Canvas(24, 24);
    GraphicsContext g = icon.getGraphicsContext2D();
    g.setStroke(Color.WHITE);
    g.setLineWidth(1.9);
    g.setLineCap(StrokeLineCap.ROUND);
    g.setLineJoin(StrokeLineJoin.ROUND);
    g.strokeRoundRect(2.5, 2.5, 10, 19, 2, 2);
    g.strokeLine(9, 12, 22, 12);
    g.strokeLine(17.5, 7.5, 22, 12);
    g.strokeLine(22, 12, 17.5, 16.5);
    loginButton.setGraphic(icon);
    loginButton.setContentDisplay(ContentDisplay.LEFT);
    loginButton.setGraphicTextGap(10);
    loginButton.setAccessibleText("Đăng nhập");
    loginButton.getStyleClass().add("login-submit-button");
  }

  public void setStage(Stage stage) {
    this.stage = stage;
  }

  @FXML
  private void login() {
    try {
      User user = auth.login(username.getText(), password.getText());
      if (user == null) {
        hint.setText("Tên đăng nhập hoặc mật khẩu chưa đúng.");
        return;
      }
      Scene currentScene = stage.getScene();
      FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/shell.fxml"));
      Parent root = loader.load();
      Scene scene = new Scene(root, currentScene.getWidth(), currentScene.getHeight());
      scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());
      stage.setScene(scene);
      stage.setTitle("SalesPro | " + user.fullName());
      loader.<MainController>getController().initializeUser(user);

    } catch (Exception e) {
      e.printStackTrace();
      Throwable cause = e;
      while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
      hint.setText(
          "Không thể đăng nhập: "
              + cause.getClass().getSimpleName()
              + ": "
              + String.valueOf(cause.getMessage()));
    }
  }

  public void showDatabaseHint(String message) {
    hint.setText("Chưa kết nối MySQL. Kiểm tra cấu hình rồi thử lại.");
  }
}
