package vn.salespro;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import vn.salespro.config.Database;
import vn.salespro.controller.LoginController;

public class SalesProApp extends Application {

  @Override
  public void start(Stage stage) throws Exception {

    FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));

    Scene scene = new Scene(loader.load(), 1120, 720);

    scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());

    stage.setTitle("SalesPro | Quản lý bán hàng");
    stage.setMinWidth(980);
    stage.setMinHeight(640);
    stage.setScene(scene);
    stage.show();

    loader.<LoginController>getController().setStage(stage);

    try {
      Database.ping();

    } catch (Exception ex) {
      loader.<LoginController>getController().showDatabaseHint(ex.getMessage());
    }
  }

  public static void main(String[] args) {
    launch(args);
  }
}
