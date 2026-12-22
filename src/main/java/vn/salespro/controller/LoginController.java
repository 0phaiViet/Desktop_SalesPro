package vn.salespro.controller;
import javafx.fxml.FXML;import javafx.fxml.FXMLLoader;import javafx.scene.*;import javafx.scene.control.*;import javafx.stage.Stage;import vn.salespro.model.User;import vn.salespro.service.AuthService;
public class LoginController {
 @FXML private TextField username;@FXML private PasswordField password;@FXML private Label hint;private Stage stage;private final AuthService auth=new AuthService();
 public void setStage(Stage stage){this.stage=stage;}
 @FXML private void login(){try{User user=auth.login(username.getText(),password.getText());if(user==null){hint.setText("Tên đăng nhập hoặc mật khẩu chưa đúng.");return;}FXMLLoader loader=new FXMLLoader(getClass().getResource("/fxml/shell.fxml"));Parent root=loader.load();Scene scene=new Scene(root,1280,800);scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());stage.setScene(scene);stage.setTitle("SalesPro | "+user.fullName());loader.<MainController>getController().initializeUser(user);}catch(Exception e){hint.setText("Không thể đăng nhập: "+e.getMessage());}}
 public void showDatabaseHint(String message){hint.setText("Chưa kết nối MySQL. Kiểm tra cấu hình rồi thử lại.");}
}
