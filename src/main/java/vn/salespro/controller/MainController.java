package vn.salespro.controller;

import java.io.File;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.*;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.text.*;
import javafx.stage.FileChooser;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import vn.salespro.dao.*;
import vn.salespro.model.*;
import vn.salespro.service.*;

public class MainController {

  @FXML private VBox sidebar;
  @FXML private HBox topbar;
  @FXML private StackPane content;
  private Button activeNav;

  private User user;
  private final MenuService menu = new MenuService();
  private final CatalogService catalog = new CatalogService();
  private final DashboardDao dashboard = new DashboardDao();
  private final ReportService reports = new ReportService();
  private final SalesService sales = new SalesService();
  private final OpenOrderService openOrders = new OpenOrderService();
  private final ReservationService reservations = new ReservationService();
  private final PurchaseService purchases = new PurchaseService();
  private final ShiftService shifts = new ShiftService();
  private final AccountService accounts = new AccountService();
  private final InvoiceService invoices = new InvoiceService();
  private final RecipeService recipes = new RecipeService();
  private final SettingsService settings = new SettingsService();
  private final PermissionService permissionService = new PermissionService();
  private final RestaurantService restaurantService = new RestaurantService();
  private final TableLayoutService tableLayout = new TableLayoutService();
  private final KitchenService kitchen = new KitchenService();
  private final PromotionService promotions = new PromotionService();
  private final List<CartLine> cart = new ArrayList<>();
  private List<TableLayoutService.TableSpot> floorTables = List.of();
  private long selectedTable = 0;

  private int navGroupCount = 0;

  private record NavItem(String permission, String icon, String label, Runnable action) {}

  private record PurchaseDraft(
      long ingredientId, String ingredient, BigDecimal quantity, BigDecimal unitCost) {}

  public void initializeUser(User user) {
    this.user = user;
    buildShell();
    if (user.isSuperAdmin()) {
      showRestaurants();
      return;
    }
    if (user.hasPermission("dashboard.view")) {
      showDashboard();
      return;
    }
    if (user.hasPermission("pos.use")) {
      showPos();
      return;
    }
    if (user.hasPermission("orders.view")) {
      showOpenOrders();
      return;
    }
    if (user.hasPermission("invoices.view")) {
      showCatalog("invoices");
      return;
    }
    if (user.hasPermission("employees.manage")) {
      showCatalog("employees");
      return;
    }
    showProfile();
  }

  private void buildShell() {
    sidebar.getChildren().clear();
    activeNav = null;
    navGroupCount = 0;
    StackPane brandIcon = new StackPane();
    Canvas brandGlyph = new Canvas(26, 26);
    drawNavIcon(brandGlyph, "store", Color.WHITE);
    brandIcon.getChildren().add(brandGlyph);
    brandIcon.getStyleClass().add("sidebar-brand-icon");
    Label brand = new Label("SALESPRO");
    brand.getStyleClass().add("sidebar-brand-name");
    Label roleBadge =
        new Label(
            switch (user.role()) {
              case "SUPER_ADMIN" -> "SUPER ADMIN";
              case "ADMIN" -> "ADMIN";
              case "MANAGER" -> "MANAGER";
              default -> "STAFF";
            });
    roleBadge
        .getStyleClass()
        .addAll(
            "sidebar-role-badge",
            user.isSuperAdmin()
                ? "role-super-admin"
                : "ADMIN".equals(user.role()) ? "role-admin" : "role-staff");
    HBox brandRow = new HBox(12, brandIcon, brand, new Region(), roleBadge);
    brandRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    HBox.setHgrow(brandRow.getChildren().get(2), Priority.ALWAYS);
    brandRow.getStyleClass().add("sidebar-brand-row");
    sidebar.getChildren().addAll(brandRow, new Separator());

    List<NavItem> business =
        new ArrayList<>(
            List.of(
                new NavItem("pos.use", "cart", "Bán hàng POS", this::showPos),
                new NavItem(
                    "tables.view",
                    "table",
                    "Khu v\u1ef1c & s\u01a1 \u0111\u1ed3 b\u00e0n",
                    this::showTables),
                new NavItem("orders.view", "receipt", "Đơn hàng", this::showOpenOrders),
                new NavItem(
                    "orders.view",
                    "receipt",
                    "Theo d\u00f5i ch\u1ebf bi\u1ebfn",
                    this::showKitchen),
                new NavItem(
                    "reservations.manage",
                    "calendar",
                    "\u0110\u1eb7t b\u00e0n",
                    this::showReservations),
                new NavItem(
                    "customers.view", "people", "Khách hàng", () -> showCatalog("customers"))));
    if ("STAFF".equals(user.role())) {
      business.add(0, new NavItem("dashboard.view", "dashboard", "Dashboard", this::showDashboard));
      addNavGroup("CÔNG VIỆC", business.toArray(NavItem[]::new));

    } else {
      addNavGroup(
          user.isSuperAdmin() ? "NỀN TẢNG" : "TỔNG QUAN",
          new NavItem("restaurants.manage", "store", "Nhà hàng", this::showRestaurants),
          new NavItem("dashboard.view", "dashboard", "Dashboard", this::showDashboard));
      addNavGroup("KINH DOANH", business.toArray(NavItem[]::new));
    }

    if ("STAFF".equals(user.role()))
      addNavGroup(
          "GIAO D\u1ecaCH",
          new NavItem(
              "invoices.view", "receipt", "H\u00f3a \u0111\u01a1n", () -> showCatalog("invoices")),
          new NavItem(
              "orders.view",
              "chart",
              "L\u1ecbch s\u1eed giao d\u1ecbch",
              () -> showCatalog("orders")));

    List<NavItem> management =
        new ArrayList<>(
            List.of(
                new NavItem("menu.manage", "menu", "Thực đơn", () -> showCatalog("menu")),
                new NavItem(
                    "inventory.manage",
                    "inventory",
                    "Kho nguyên liệu",
                    () -> showCatalog("ingredients")),
                new NavItem(
                    "recipes.manage",
                    "menu",
                    "\u0110\u1ecbnh m\u1ee9c m\u00f3n",
                    this::showRecipes),
                new NavItem(
                    "inventory.manage",
                    "receipt",
                    "L\u1ecbch s\u1eed kho",
                    () -> showCatalog("inventory_history")),
                new NavItem(
                    "suppliers.manage", "truck", "Nhà cung cấp", () -> showCatalog("suppliers")),
                new NavItem("purchases.manage", "receipt", "Nhập hàng", this::showPurchases),
                new NavItem(
                    "assets.manage",
                    "inventory",
                    "C\u01a1 s\u1edf v\u1eadt ch\u1ea5t & t\u00e0i s\u1ea3n",
                    () -> showCatalog("assets")),
                new NavItem(
                    "assets.manage",
                    "table",
                    "Khu v\u1ef1c & ph\u00f2ng",
                    () -> showCatalog("areas")),
                new NavItem(
                    "promotions.manage",
                    "chart",
                    "Khuy\u1ebfn m\u00e3i",
                    () -> showCatalog("promotions")),
                new NavItem(
                    "employees.manage", "people", "Nhân viên", () -> showCatalog("employees")),
                new NavItem(
                    "accounts.manage",
                    "people-gear",
                    "Tài khoản & phân quyền",
                    this::showAccounts)));
    if (!"STAFF".equals(user.role()))
      management.add(new NavItem("shifts.manage", "calendar", "Ca làm việc", this::showShift));
    addNavGroup("QUẢN LÝ", management.toArray(NavItem[]::new));
    if (!"STAFF".equals(user.role()))
      addNavGroup(
          "GIAO D\u1ecaCH",
          new NavItem(
              "orders.view",
              "receipt",
              "To\u00e0n b\u1ed9 \u0111\u01a1n h\u00e0ng",
              () -> showCatalog("orders")),
          new NavItem(
              "invoices.view", "receipt", "H\u00f3a \u0111\u01a1n", () -> showCatalog("invoices")));
    addNavGroup(
        "KI\u1ec2M TO\u00c1N",
        new NavItem(
            "orders.view",
            "receipt",
            "L\u1ecbch s\u1eed thao t\u00e1c",
            () -> showCatalog("order_events")));

    addNavGroup(
        "PHÂN TÍCH",
        new NavItem("reports.view", "chart", "Báo cáo doanh thu", this::showRevenueReport),
        new NavItem(
            "reports.view", "analytics", "Phân tích kinh doanh", this::showBusinessAnalysis),
        new NavItem("reports.view", "cube", "Báo cáo kho", this::showInventoryReport));

    if ("STAFF".equals(user.role())) {
      addNavGroup(
          "HỆ THỐNG", new NavItem("settings.manage", "settings", "Cài đặt", this::showSettings));
      addNavGroup(
          "CÁ NHÂN",
          new NavItem("shifts.manage", "calendar-clock", "Ca làm việc", this::showShift),
          new NavItem(null, "user", "Hồ sơ cá nhân", this::showProfile));

    } else
      addNavGroup(
          "HỆ THỐNG",
          new NavItem("settings.manage", "settings", "Cài đặt", this::showSettings),
          new NavItem(null, "user", "Hồ sơ cá nhân", this::showProfile));

    Region push = new Region();
    VBox.setVgrow(push, Priority.ALWAYS);
    sidebar.getChildren().add(push);
    Button logout = new Button();
    Canvas logoutGlyph = new Canvas(22, 22);
    drawNavIcon(logoutGlyph, "logout");
    Label logoutLabel = new Label("Đăng xuất");
    logoutLabel.getStyleClass().add("nav-label");
    HBox logoutContent = new HBox(13, logoutGlyph, logoutLabel);
    logoutContent.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    logout.setGraphic(logoutContent);
    logout.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    logout.setMaxWidth(Double.MAX_VALUE);
    logout.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    logout.getStyleClass().addAll("nav-button", "logout-button");
    logout.setOnAction(e -> logout());
    sidebar.getChildren().add(logout);

    topbar.getChildren().clear();
    Label title = new Label("Không gian quản lý");
    title.getStyleClass().add("topbar-title");
    Region r = new Region();
    HBox.setHgrow(r, Priority.ALWAYS);
    Label date =
        new Label(
            LocalDate.now()
                .format(DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy", new Locale("vi"))));
    date.getStyleClass().add("muted");
    Label restaurantName;
    try {
      restaurantName = new Label(restaurantService.displayName(user));

    } catch (Exception ex) {
      restaurantName =
          new Label(user.isSuperAdmin() ? "SalesPro Platform" : "Nhà hàng chưa được gán");
    }
    restaurantName.getStyleClass().add("topbar-title");
    Label avatar = new Label(user.fullName().substring(0, 1).toUpperCase());
    avatar.getStyleClass().add("avatar");
    Label role =
        new Label(
            switch (user.role()) {
              case "SUPER_ADMIN" -> "SUPER ADMIN";
              case "ADMIN" -> "ADMIN";
              case "MANAGER" -> "MANAGER";
              default -> "STAFF";
            });
    role.getStyleClass().add("muted");
    topbar
        .getChildren()
        .addAll(
            title, r, restaurantName, date, avatar, new VBox(2, new Label(user.fullName()), role));
  }

  private void logout() {
    try {
      javafx.stage.Stage stage = (javafx.stage.Stage) content.getScene().getWindow();
      Scene currentScene = stage.getScene();
      javafx.fxml.FXMLLoader loader =
          new javafx.fxml.FXMLLoader(getClass().getResource("/fxml/login.fxml"));
      Scene scene = new Scene(loader.load(), currentScene.getWidth(), currentScene.getHeight());
      scene.getStylesheets().add(getClass().getResource("/css/app.css").toExternalForm());
      stage.setScene(scene);
      stage.setTitle("SalesPro | Quản lý bán hàng");
      loader.<LoginController>getController().setStage(stage);

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private boolean canNavigate(String permission) {
    if ("tables.view".equals(permission))
      return user.hasPermission("tables.manage") || user.hasPermission("pos.use");
    if ("customers.view".equals(permission))
      return user.hasPermission("customers.manage") || user.hasPermission("pos.use");
    return permission == null || user.hasPermission(permission);
  }

  private void addNavGroup(String title, NavItem... candidates) {
    List<NavItem> items =
        Arrays.stream(candidates).filter(x -> canNavigate(x.permission())).toList();
    if (items.isEmpty()) return;
    if (navGroupCount++ > 0) sidebar.getChildren().add(new Separator());
    if (title != null && !title.isBlank()) {
      Label heading = new Label(title);
      heading.getStyleClass().add("nav-caption");
      sidebar.getChildren().add(heading);
    }
    for (NavItem item : items) nav(item.icon(), item.label(), item.action());
  }

  private void nav(String icon, String label, Runnable action) {
    Button b = new Button();
    Canvas glyph = new Canvas(24, 24);
    drawNavIcon(glyph, icon);
    Label caption = new Label(label);
    caption.getStyleClass().add("nav-label");
    HBox graphic = new HBox(13, glyph, caption);
    graphic.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    b.setGraphic(graphic);
    b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    b.setMaxWidth(Double.MAX_VALUE);
    b.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    b.getStyleClass().add("nav-button");
    if (activeNav == null) {
      activeNav = b;
      b.getStyleClass().add("nav-active");
    }
    b.setOnAction(
        e -> {
          if (activeNav != null) activeNav.getStyleClass().remove("nav-active");
          activeNav = b;
          b.getStyleClass().add("nav-active");
          action.run();
        });
    sidebar.getChildren().add(b);
  }

  private void drawNavIcon(Canvas canvas, String name) {
    drawNavIcon(canvas, name, Color.web("#52627a"));
  }

  private void drawNavIcon(Canvas canvas, String name, Color color) {
    GraphicsContext g = canvas.getGraphicsContext2D();
    g.setStroke(color);
    g.setLineWidth(1.8);
    g.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
    g.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
    switch (name) {
      case "dashboard" -> {
        g.strokeRoundRect(2, 2, 8, 8, 2, 2);
        g.strokeRoundRect(14, 2, 8, 8, 2, 2);
        g.strokeRoundRect(2, 14, 8, 8, 2, 2);
        g.strokeRoundRect(14, 14, 8, 8, 2, 2);
      }

      case "cart" -> {
        g.strokeLine(2, 4, 5, 4);
        g.strokeLine(5, 4, 8, 16);
        g.strokeLine(8, 16, 19, 16);
        g.strokeLine(19, 16, 22, 8);
        g.strokeLine(6, 8, 21, 8);
        g.strokeOval(8, 19, 3, 3);
        g.strokeOval(17, 19, 3, 3);
      }

      case "table" -> {
        g.strokeRoundRect(3, 4, 18, 14, 2, 2);
        g.strokeLine(12, 4, 12, 18);
        g.strokeLine(3, 11, 21, 11);
        g.strokeLine(6, 18, 5, 22);
        g.strokeLine(18, 18, 19, 22);
      }

      case "receipt" -> {
        g.strokeLine(5, 2, 19, 2);
        g.strokeLine(5, 2, 5, 21);
        g.strokeLine(19, 2, 19, 21);
        g.strokeLine(5, 21, 8, 19);
        g.strokeLine(8, 19, 11, 21);
        g.strokeLine(11, 21, 14, 19);
        g.strokeLine(14, 19, 17, 21);
        g.strokeLine(17, 21, 19, 20);
        g.strokeLine(8, 7, 16, 7);
        g.strokeLine(8, 11, 16, 11);
        g.strokeLine(8, 15, 14, 15);
      }

      case "people" -> {
        g.strokeOval(7, 3, 7, 7);
        g.strokeArc(3, 11, 15, 12, 0, 180, ArcType.OPEN);
        g.strokeOval(16, 5, 5, 5);
        g.strokeArc(15, 12, 8, 9, 0, 180, ArcType.OPEN);
      }

      case "calendar", "calendar-clock" -> {
        g.strokeRoundRect(3, 4, 18, 17, 2, 2);
        g.strokeLine(3, 9, 21, 9);
        g.strokeLine(8, 2, 8, 6);
        g.strokeLine(16, 2, 16, 6);
        if (name.equals("calendar-clock")) {
          g.strokeOval(12, 11, 9, 9);
          g.strokeLine(16.5, 12.5, 16.5, 15.5);
          g.strokeLine(16.5, 15.5, 19, 17);
        }
      }

      case "user" -> {
        g.strokeOval(8, 3, 8, 8);
        g.strokeArc(3, 12, 18, 12, 0, 180, ArcType.OPEN);
      }

      case "store" -> {
        g.strokeLine(3, 9, 6, 4);
        g.strokeLine(6, 4, 18, 4);
        g.strokeLine(18, 4, 21, 9);
        g.strokeRoundRect(4, 9, 16, 11, 2, 2);
        g.strokeLine(4, 9, 20, 9);
        g.strokeLine(9, 20, 9, 14);
        g.strokeLine(9, 14, 14, 14);
        g.strokeLine(14, 14, 14, 20);
        g.strokeLine(5, 9, 8, 12);
        g.strokeLine(8, 12, 11, 9);
        g.strokeLine(11, 9, 14, 12);
        g.strokeLine(14, 12, 17, 9);
        g.strokeLine(17, 9, 20, 12);
      }

      case "menu" -> {
        g.strokeLine(6, 3, 6, 11);
        g.strokeLine(3, 3, 3, 7);
        g.strokeLine(9, 3, 9, 7);
        g.strokeArc(3, 4, 6, 8, 180, 180, ArcType.OPEN);
        g.strokeLine(6, 11, 6, 21);
        g.strokeLine(16, 3, 16, 21);
        g.strokeArc(14, 3, 5, 11, 270, 180, ArcType.OPEN);
      }

      case "inventory", "cube" -> {
        g.strokeLine(3, 7, 12, 2);
        g.strokeLine(12, 2, 21, 7);
        g.strokeLine(21, 7, 21, 17);
        g.strokeLine(21, 17, 12, 22);
        g.strokeLine(12, 22, 3, 17);
        g.strokeLine(3, 17, 3, 7);
        g.strokeLine(3, 7, 12, 12);
        g.strokeLine(21, 7, 12, 12);
        g.strokeLine(12, 12, 12, 22);
        if (name.equals("inventory")) {
          g.strokeLine(8, 5, 16, 5);
          g.strokeLine(8, 8, 16, 8);
        }
      }

      case "truck" -> {
        g.strokeRoundRect(2, 5, 13, 12, 2, 2);
        g.strokeLine(15, 9, 19, 9);
        g.strokeLine(19, 9, 22, 13);
        g.strokeLine(22, 13, 22, 17);
        g.strokeLine(15, 17, 22, 17);
        g.strokeOval(5, 15, 4, 4);
        g.strokeOval(17, 15, 4, 4);
      }

      case "people-gear" -> {
        g.strokeOval(3, 3, 7, 7);
        g.strokeArc(1, 12, 12, 10, 0, 180, ArcType.OPEN);
        g.strokeOval(15, 8, 4, 4);
        g.strokeArc(13, 14, 9, 7, 0, 180, ArcType.OPEN);
        g.strokeOval(15, 2, 5, 5);
        g.strokeLine(17.5, 0, 17.5, 2);
        g.strokeLine(17.5, 7, 17.5, 9);
        g.strokeLine(13, 4.5, 15, 4.5);
        g.strokeLine(20, 4.5, 22, 4.5);
      }

      case "chart" -> {
        g.strokeLine(3, 21, 3, 14);
        g.strokeLine(8, 21, 8, 11);
        g.strokeLine(13, 21, 13, 8);
        g.strokeLine(18, 21, 18, 4);
        g.strokePolyline(new double[] {2, 8, 13, 20}, new double[] {10, 7, 9, 2}, 4);
      }

      case "analytics" -> {
        g.beginPath();
        g.moveTo(11.5, 3);
        g.bezierCurveTo(6.1, 3, 2, 7.4, 2, 12.8);
        g.bezierCurveTo(2, 18.1, 6.4, 22, 11.7, 22);
        g.bezierCurveTo(17.1, 22, 21.5, 18, 21.5, 12.8);
        g.stroke();
        g.strokeLine(11.5, 12.8, 11.5, 3);
        g.strokeLine(11.5, 12.8, 21.5, 12.8);
        g.beginPath();
        g.moveTo(13.6, 2);
        g.bezierCurveTo(18.3, 2, 22, 5.8, 22, 10.4);
        g.stroke();
        g.strokeLine(13.6, 2, 13.6, 10.4);
        g.strokeLine(13.6, 10.4, 22, 10.4);
      }

      case "settings" -> {
        double[] x = new double[32], y = new double[32];
        for (int i = 0; i < 32; i++) {
          int tooth = i % 4;
          double radius = (tooth == 1 || tooth == 2) ? 10 : 7.6;
          double a = -Math.PI / 2 + i * Math.PI / 16;
          x[i] = 12 + radius * Math.cos(a);
          y[i] = 12 + radius * Math.sin(a);
        }
        g.strokePolyline(x, y, 32);
        g.strokeLine(x[31], y[31], x[0], y[0]);
        g.strokeOval(9, 9, 6, 6);
      }

      case "logout" -> {
        g.strokeRoundRect(3, 3, 10, 18, 2, 2);
        g.strokeOval(5, 11, 1.5, 1.5);
        g.strokeLine(11, 12, 22, 12);
        g.strokeLine(18, 8, 22, 12);
        g.strokeLine(22, 12, 18, 16);
      }

      default -> g.strokeOval(3, 3, 18, 18);
    }
  }

  private VBox page(String eyebrow, String heading, String sub) {
    VBox box = new VBox(18);
    box.getStyleClass().add("page");
    Label e = new Label(eyebrow.toUpperCase(Locale.ROOT));
    e.getStyleClass().add("page-kicker");
    Label h = new Label(heading);
    h.getStyleClass().add("page-title");
    h.setWrapText(true);
    Label s = new Label(sub);
    s.getStyleClass().add("page-subtitle");
    s.setWrapText(true);
    VBox copy = new VBox(7, e, h, s);
    copy.getStyleClass().add("page-header-copy");
    HBox header = new HBox(copy);
    header.getStyleClass().add("page-header");
    header.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    box.getChildren().add(header);
    return box;
  }

  private void show(Node n) {
    content
        .getChildren()
        .setAll(
            new ScrollPane(n) {
              {
                setFitToWidth(true);
                setHbarPolicy(ScrollBarPolicy.NEVER);
                getStyleClass().add("page-scroll");
              }
            });
  }

  private String money(Object x) {
    return String.format("%,.0f ₫", x instanceof Number ? ((Number) x).doubleValue() : 0);
  }

  private void showDashboard() {
    if ("STAFF".equals(user.role())) {
      showStaffDashboard();
      return;
    }
    try {
      Map<String, Object> m = dashboard.summary(user);
      VBox p =
          page(
              "TỔNG QUAN",
              "Xin chào, "
                  + user.fullName().split(" ")[user.fullName().split(" ").length - 1]
                  + " 👋",
              "Đây là tình hình kinh doanh trong ngày hôm nay.");
      HBox cards = new HBox(14);
      cards
          .getChildren()
          .addAll(
              stat("Doanh thu hôm nay", money(m.get("revenue")), "chart", "green"),
              stat("Đơn hàng", m.get("orders"), "receipt", "blue"),
              stat("Sản phẩm đã bán", m.get("items"), "menu", "orange"),
              stat("Lợi nhuận ước tính", money(m.get("profit")), "analytics", "purple"),
              stat("Khách hàng", m.get("customers"), "people", "blue"));
      p.getChildren().add(cards);

      HBox lower = new HBox(18);
      VBox chartCard = panel("Doanh thu 7 ngày gần nhất");
      CategoryAxis x = new CategoryAxis();
      NumberAxis y = new NumberAxis();
      LineChart<String, Number> chart = new LineChart<>(x, y);
      chart.setLegendVisible(false);
      chart.setAnimated(false);
      chart.setPrefHeight(290);
      XYChart.Series<String, Number> series = new XYChart.Series<>();
      dashboard
          .revenueSeries(user)
          .forEach((day, val) -> series.getData().add(new XYChart.Data<>(day, val.doubleValue())));
      chart.getData().add(series);
      chartCard.getChildren().add(chart);
      VBox best = panel("Món bán chạy tuần này");
      for (String row : (List<String>) m.get("best")) best.getChildren().add(rowLabel("✦", row));
      if (((List<?>) m.get("best")).isEmpty())
        best.getChildren().add(new Label("Chưa có giao dịch"));
      lower.getChildren().addAll(chartCard, best);
      HBox.setHgrow(chartCard, Priority.ALWAYS);
      p.getChildren().add(lower);

      VBox recent = panel("Đơn hàng gần đây");
      List<String> recentRows = dashboard.recentOrders(user);
      if (recentRows.isEmpty()) recent.getChildren().add(new Label("Chưa có giao dịch"));
      else recentRows.forEach(v -> recent.getChildren().add(rowLabel("▣", v)));
      p.getChildren().add(recent);

      VBox low = panel("Cảnh báo tồn kho thấp");
      List<String> lows = (List<String>) m.get("low");
      if (lows.isEmpty())
        low.getChildren().add(rowLabel("✓", "Tất cả nguyên liệu trên mức tối thiểu"));
      else lows.forEach(s -> low.getChildren().add(rowLabel("!", s)));
      p.getChildren().add(low);
      VBox expiry = panel("Nguy\u00ean li\u1ec7u s\u1eafp h\u1ebft h\u1ea1n (14 ng\u00e0y)");
      List<String> expiring = (List<String>) m.get("expiring");
      if (expiring.isEmpty())
        expiry
            .getChildren()
            .add(
                rowLabel(
                    "\u2713",
                    "Kh\u00f4ng c\u00f3 nguy\u00ean li\u1ec7u s\u1eafp h\u1ebft h\u1ea1n"));
      else expiring.forEach(s -> expiry.getChildren().add(rowLabel("!", s)));
      p.getChildren().add(expiry);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void showStaffDashboard() {

    try {

      Map<String, Object> m = dashboard.staffSummary(user);

      String fullName = user.fullName().trim();
      String shortName = fullName.substring(fullName.lastIndexOf(' ') + 1);

      VBox p =
          page(
              "CA L\u00c0M VI\u1ec6C",
              "Xin ch\u00e0o, " + shortName,
              "T\u00ecnh h\u00ecnh ph\u1ee5c v\u1ee5 v\u00e0 c\u00e1c \u0111\u01a1n h\u00e0ng do b\u1ea1n x\u1eed l\u00fd h\u00f4m nay.");

      HBox cards = new HBox(14);

      cards
          .getChildren()
          .addAll(
              stat(
                  "\u0110\u01a1n \u0111\u00e3 thanh to\u00e1n h\u00f4m nay",
                  m.get("orders"),
                  "receipt",
                  "blue"),
              stat(
                  "Doanh thu \u0111\u01a1n c\u1ee7a t\u00f4i",
                  money(m.get("revenue")),
                  "chart",
                  "green"),
              stat(
                  "\u0110\u01a1n \u0111ang ph\u1ee5c v\u1ee5",
                  m.get("openOrders"),
                  "cart",
                  "orange"),
              stat(
                  "B\u00e0n \u0111ang ph\u1ee5c v\u1ee5",
                  m.get("tables_serving"),
                  "table",
                  "purple"));

      p.getChildren().add(cards);

      HBox lower = new HBox(16);

      if (user.hasPermission("tables.manage") || user.hasPermission("pos.use")) {
        VBox floor = panel("T\u00ecnh tr\u1ea1ng b\u00e0n trong nh\u00e0 h\u00e0ng");
        floor
            .getChildren()
            .addAll(
                rowLabel("F", "B\u00e0n tr\u1ed1ng: " + m.get("tables_free")),
                rowLabel("S", "B\u00e0n \u0111ang ph\u1ee5c v\u1ee5: " + m.get("tables_serving")),
                rowLabel("R", "B\u00e0n \u0111\u00e3 \u0111\u1eb7t: " + m.get("tables_reserved")));
        lower.getChildren().add(floor);
        HBox.setHgrow(floor, Priority.ALWAYS);
      }

      if (user.hasPermission("shifts.manage")) {
        ShiftService.CashSummary cash = shifts.cashSummary(user);
        ShiftService.CashShift current = cash.current();
        VBox shift = panel("Ca l\u00e0m vi\u1ec7c v\u00e0 ti\u1ec1n trong k\u00e9t");
        boolean open = current != null;
        shift
            .getChildren()
            .add(
                rowLabel(
                    open ? "ON" : "OFF",
                    open
                        ? "B\u1ea1n \u0111ang trong ca l\u00e0m vi\u1ec7c."
                        : "B\u1ea1n ch\u01b0a b\u1eaft \u0111\u1ea7u ca l\u00e0m vi\u1ec7c."));
        if (open) {
          shift
              .getChildren()
              .addAll(
                  rowLabel("$", "Ti\u1ec1n \u0111\u1ea7u ca: " + money(current.openingCash())),
                  rowLabel("+", "Thu ti\u1ec1n m\u1eb7t trong ca: " + money(current.cashSales())),
                  rowLabel(
                      "−",
                      "Ho\u00e0n ti\u1ec1n m\u1eb7t trong ca: " + money(current.cashRefunds())),
                  rowLabel(
                      "=", "D\u1ef1 ki\u1ebfn trong k\u00e9t: " + money(current.expectedCash())));

        } else if (!cash.recent().isEmpty()) {
          ShiftService.CashShift previous = cash.recent().get(0);
          shift
              .getChildren()
              .add(
                  rowLabel(
                      "$",
                      "Cu\u1ed1i ca g\u1ea7n nh\u1ea5t: "
                          + (previous.closingCash() == null
                              ? "—"
                              : money(previous.closingCash()))));
        }

        Button shiftAction =
            new Button(open ? "K\u1ebft th\u00fac ca" : "B\u1eaft \u0111\u1ea7u ca");
        shiftAction.getStyleClass().add("primary-button");
        shiftAction.setOnAction(
            e -> {
              if (open) endShiftFromUi(this::showStaffDashboard);
              else startShiftFromUi(this::showStaffDashboard);
            });
        shift.getChildren().add(shiftAction);

        if (!cash.recent().isEmpty()) {
          TableView<ShiftService.CashShift> history = new TableView<>();
          history.setPrefHeight(190);
          String[] headers = {"Ca", "\u0110\u1ea7u ca", "Thu ti\u1ec1n m\u1eb7t", "Cu\u1ed1i ca"};
          for (int i = 0; i < headers.length; i++) {
            final int col = i;
            TableColumn<ShiftService.CashShift, String> column = new TableColumn<>(headers[i]);
            column.setCellValueFactory(
                cell -> {
                  ShiftService.CashShift item = cell.getValue();
                  return new ReadOnlyObjectWrapper<>(
                      switch (col) {
                        case 0 ->
                            item.startedAt().format(DateTimeFormatter.ofPattern("dd/MM HH:mm"));
                        case 1 -> money(item.openingCash());
                        case 2 -> money(item.cashSales().subtract(item.cashRefunds()));
                        default ->
                            item.closingCash() == null ? "Đang mở" : money(item.closingCash());
                      });
                });
            history.getColumns().add(column);
          }
          history.setItems(FXCollections.observableArrayList(cash.recent()));
          history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
          shift.getChildren().add(history);
        }

        lower.getChildren().add(shift);
        HBox.setHgrow(shift, Priority.ALWAYS);
      }

      if (!lower.getChildren().isEmpty()) p.getChildren().add(lower);

      if (user.hasPermission("orders.view")) {
        Button openOrdersButton =
            new Button("M\u1edf danh s\u00e1ch \u0111\u01a1n \u0111ang ph\u1ee5c v\u1ee5");
        openOrdersButton.getStyleClass().add("secondary-button");
        openOrdersButton.setDisable(!user.hasPermission("pos.use"));
        openOrdersButton.setOnAction(e -> showOpenOrders());
        p.getChildren().add(openOrdersButton);
      }
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private VBox stat(String title, Object value, String icon, String color) {
    VBox b = new VBox(14);
    b.getStyleClass().add("stat-card");
    HBox top = new HBox();
    Label t = new Label(title);
    t.setWrapText(true);
    t.getStyleClass().add("muted");
    Region r = new Region();
    HBox.setHgrow(r, Priority.ALWAYS);
    Color tint =
        switch (color) {
          case "green" -> Color.web("#238452");
          case "orange" -> Color.web("#ad6b12");
          case "purple" -> Color.web("#7350af");
          default -> Color.web("#3865bd");
        };
    Canvas glyph = new Canvas(21, 21);
    drawNavIcon(glyph, icon, tint);
    StackPane i = new StackPane(glyph);
    i.getStyleClass().addAll("stat-icon", color);
    top.getChildren().addAll(t, r, i);
    Label v = new Label(String.valueOf(value));
    v.setWrapText(true);
    v.getStyleClass().add("stat-value");
    b.getChildren().addAll(top, v);
    HBox.setHgrow(b, Priority.ALWAYS);
    return b;
  }

  private HBox formRow(String caption, Node field) {
    Label label = new Label(caption);
    label.getStyleClass().add("form-label");
    if (field instanceof Region region) {
      region.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(region, Priority.ALWAYS);
    }
    if (field instanceof Label value) value.getStyleClass().add("form-value");
    HBox row = new HBox(12, label, field);
    row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    row.getStyleClass().add("form-row");
    return row;
  }

  private HBox formActions(Node... controls) {
    Region spacer = new Region();
    spacer.setMinWidth(180);
    spacer.setPrefWidth(180);
    HBox row = new HBox(10);
    row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    row.getChildren().add(spacer);
    row.getChildren().addAll(controls);
    row.getStyleClass().add("form-actions");
    return row;
  }

  private VBox panel(String title) {
    VBox b = new VBox(14);
    b.getStyleClass().add("panel");
    Label h = new Label(title);
    h.getStyleClass().add("panel-title");
    b.getChildren().add(h);
    return b;
  }

  private HBox rowLabel(String icon, String text) {
    Label l = new Label(icon);
    l.getStyleClass().add("row-icon");
    Label t = new Label(text);
    HBox h = new HBox(12, l, t);
    h.getStyleClass().add("data-row");
    return h;
  }

  private void showPos() {

    VBox p =
        page(
            "BÁN HÀNG",
            "Quầy bán hàng",
            "Tìm món trong thực đơn, tạo hóa đơn và thanh toán ngay tại quầy.");
    BigDecimal taxPercent = readTaxRate();

    HBox layout = new HBox(18);
    VBox left = panel("Thực đơn");
    TextField search = new TextField();
    search.setPromptText("⌕  Tìm món ăn, đồ uống...");
    HBox.setHgrow(search, Priority.ALWAYS);

    Runnable[] refreshProducts = {() -> {}};

    FlowPane categoryBar = new FlowPane(8, 8);
    categoryBar.getStyleClass().add("pos-category-bar");
    List<Button> categoryButtons = new ArrayList<>();
    String[] selectedCategory = {"Tất cả món"};
    List<String> categoryNames = new ArrayList<>(List.of("Tất cả món"));
    try {
      categoryNames.addAll(menu.categories(user));

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
    for (String categoryName : categoryNames) {
      Button chip = new Button(categoryName);
      chip.getStyleClass().add("pos-category-chip");
      if (categoryName.equals(selectedCategory[0]))
        chip.getStyleClass().add("pos-category-selected");
      chip.setOnAction(
          e -> {
            selectedCategory[0] = categoryName;
            for (Button item : categoryButtons)
              item.getStyleClass().remove("pos-category-selected");
            chip.getStyleClass().add("pos-category-selected");
            refreshProducts[0].run();
          });
      categoryButtons.add(chip);
      categoryBar.getChildren().add(chip);
    }

    FlowPane products = new FlowPane(14, 14);
    products.setPrefWrapLength(700);
    products.setColumnHalignment(javafx.geometry.HPos.LEFT);

    refreshProducts[0] =
        () -> {
          try {
            products.getChildren().clear();
            String currentCategory = selectedCategory[0];
            for (Product item : menu.find(user, search.getText())) {
              if (currentCategory != null
                  && !currentCategory.equals("Tất cả món")
                  && !currentCategory.equals(item.category())) continue;

              VBox tileContent = new VBox(7);
              tileContent.setAlignment(javafx.geometry.Pos.TOP_LEFT);
              tileContent.setMinSize(174, 204);
              tileContent.setPrefSize(174, 204);
              tileContent.setMaxSize(174, 204);
              javafx.scene.image.ImageView view = new javafx.scene.image.ImageView();
              view.setFitWidth(174);
              view.setFitHeight(112);
              view.setPreserveRatio(false);
              view.setSmooth(true);
              view.getStyleClass().add("pos-product-image");

              if (item.imagePath() != null && !item.imagePath().isBlank()) {
                File imageFile = new File(item.imagePath());
                if (imageFile.isFile())
                  try {
                    view.setImage(
                        new javafx.scene.image.Image(
                            imageFile.toURI().toString(), 174, 112, false, true, true));

                  } catch (RuntimeException ignored) {

                  }
              }

              StackPane imageBox = new StackPane(view);
              imageBox.setMinHeight(112);
              imageBox.setPrefHeight(112);
              imageBox.setMaxWidth(Double.MAX_VALUE);
              imageBox.getStyleClass().add("pos-product-image-box");
              if (view.getImage() == null) {
                Label placeholder = new Label("◇");
                placeholder.getStyleClass().add("pos-image-placeholder");
                imageBox.getChildren().add(placeholder);
              }

              Label productName = new Label(item.name());
              productName.getStyleClass().add("pos-product-name");
              productName.setWrapText(true);
              productName.setMinHeight(34);
              productName.setPrefHeight(34);
              productName.setMaxHeight(34);
              productName.setTextOverrun(OverrunStyle.ELLIPSIS);
              Label productCategory = new Label(Objects.toString(item.category(), "Món ăn"));
              productCategory.getStyleClass().add("muted");
              productCategory.setMaxWidth(Double.MAX_VALUE);
              productCategory.setTextOverrun(OverrunStyle.ELLIPSIS);
              Label productPrice = new Label(money(item.price()));
              productPrice.getStyleClass().add("pos-product-price");
              tileContent
                  .getChildren()
                  .addAll(imageBox, productName, productCategory, productPrice);

              Button b = new Button();
              b.setGraphic(tileContent);
              b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
              b.setAlignment(javafx.geometry.Pos.TOP_LEFT);
              b.setMinSize(194, 230);
              b.setPrefSize(194, 230);
              b.setMaxSize(194, 230);
              if (item.description() != null && !item.description().isBlank())
                b.setTooltip(new Tooltip(item.description()));
              b.getStyleClass().add("product-tile");
              b.setDisable(!item.available());
              b.setOnAction(
                  e -> {
                    CartLine found =
                        cart.stream()
                            .filter(z -> z.product().id() == item.id())
                            .findFirst()
                            .orElse(null);
                    if (found == null) cart.add(new CartLine(item, 1, ""));
                    else {
                      cart.remove(found);
                      cart.add(new CartLine(item, found.quantity() + 1, found.note()));
                    }
                    refreshCart();
                  });
              products.getChildren().add(b);
            }
            if (products.getChildren().isEmpty()) {
              Label empty = new Label("Không tìm thấy món phù hợp.");
              empty.getStyleClass().add("muted");
              products.getChildren().add(empty);
            }

          } catch (Exception ex) {
            alert(ex.getMessage());
          }
        };

    search.textProperty().addListener((o, a, b) -> refreshProducts[0].run());
    refreshProducts[0].run();
    left.getChildren().addAll(search, categoryBar, products);
    VBox.setVgrow(products, Priority.ALWAYS);

    VBox right = panel("Hóa đơn hiện tại");
    right.setMinWidth(320);
    right.setPrefWidth(365);
    right.getStyleClass().add("pos-order-panel");

    ComboBox<String> tables = new ComboBox<>();
    tables.setMaxWidth(Double.MAX_VALUE);
    tables.getItems().add("Mang đi");

    try {
      Set<Long> checkedTables = reservations.checkedInTables(user),
          bookedSoon = reservations.bookedSoonTables(user);
      for (List<Object> row : catalog.list(user, "tables")) {
        long tableId = ((Number) row.get(0)).longValue();
        String state = String.valueOf(row.get(3));
        if (("FREE".equals(state) && !bookedSoon.contains(tableId))
            || ("RESERVED".equals(state) && checkedTables.contains(tableId)))
          tables.getItems().add(row.get(0) + " · " + row.get(1));
      }

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
    tables.getSelectionModel().selectFirst();
    if (selectedTable > 0) {
      String prefix = selectedTable + " ·";
      for (String item : tables.getItems())
        if (item.startsWith(prefix)) {
          tables.getSelectionModel().select(item);
          break;
        }
      selectedTable = 0;
    }

    ComboBox<String> customers = new ComboBox<>();
    customers.setMaxWidth(Double.MAX_VALUE);
    customers.getItems().add("Khách lẻ");

    try {
      for (List<Object> row : catalog.list(user, "customers"))
        customers.getItems().add(row.get(0) + " · " + row.get(1) + " · " + row.get(4) + " điểm");

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
    customers.getSelectionModel().selectFirst();

    TextField discount = new TextField("0");
    discount.setPromptText("Giảm giá 0–100%");
    discount.setDisable(!user.hasPermission("discount.apply"));
    TextField redeem = new TextField("0");
    redeem.setPromptText("Điểm đổi (100 điểm = 10.000 ₫)");

    TextField promoCode = new TextField();
    promoCode.setPromptText("M\u00e3 khuy\u1ebfn m\u00e3i");
    Button applyPromo = new Button("\u00c1p m\u00e3");
    applyPromo.getStyleClass().add("secondary-button");

    applyPromo.setOnAction(
        e -> {
          try {
            BigDecimal subtotal =
                cart.stream().map(CartLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            PromotionService.Promotion promo =
                promotions.validate(user, promoCode.getText(), subtotal);
            discount.setText(promo.percent().stripTrailingZeros().toPlainString());
            discount.setDisable(true);
            alert("\u0110\u00e3 \u00e1p d\u1ee5ng " + promo.name());
          } catch (Exception ex) {
            alert(ex.getMessage());
          }
        });

    List<String> configuredMethods = new ArrayList<>();
    try {
      configuredMethods.addAll(
          Arrays.stream(settings.setting(user, "payment_methods").split(","))
              .map(String::trim)
              .filter(v -> v.equalsIgnoreCase("CASH") || v.equalsIgnoreCase("TRANSFER"))
              .map(
                  v -> v.equalsIgnoreCase("CASH") ? "Ti\u1ec1n m\u1eb7t" : "Chuy\u1ec3n kho\u1ea3n")
              .distinct()
              .toList());

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
    if (configuredMethods.isEmpty()) configuredMethods.add("Ti\u1ec1n m\u1eb7t");
    ComboBox<String> method = new ComboBox<>(FXCollections.observableArrayList(configuredMethods));
    method.getSelectionModel().selectFirst();
    method.setMaxWidth(Double.MAX_VALUE);

    VBox lines = new VBox(8);
    Label taxLine = new Label();
    Label total = new Label();
    total.getStyleClass().add("stat-value");

    Button saveDraft = new Button("Lưu tạm tại bàn");
    saveDraft.getStyleClass().add("secondary-button");
    saveDraft.setMaxWidth(Double.MAX_VALUE);
    saveDraft.setOnAction(
        e -> {
          try {
            if (cart.isEmpty()) throw new IllegalArgumentException("Không thể lưu đơn rỗng.");
            if (tables.getSelectionModel().getSelectedIndex() <= 0)
              throw new IllegalArgumentException("Chọn một bàn trống để lưu đơn chờ.");
            int points = Integer.parseInt(redeem.getText().trim());
            if (points != 0)
              throw new IllegalArgumentException(
                  "Đổi điểm sẽ áp dụng khi thanh toán đơn, không áp dụng khi lưu tạm.");
            long customerId =
                customers.getSelectionModel().getSelectedIndex() <= 0
                    ? 0
                    : Long.parseLong(customers.getValue().split(" ·")[0]);
            long tableId = Long.parseLong(tables.getValue().split(" ·")[0]);
            long id =
                openOrders.saveDraft(
                    user,
                    cart,
                    customerId,
                    tableId,
                    new BigDecimal(discount.getText().trim()),
                    taxPercent,
                    promoCode.getText().trim());
            cart.clear();
            promoCode.clear();
            discount.setText("0");
            discount.setDisable(!user.hasPermission("discount.apply"));
            refreshCart();
            alert("Đã lưu đơn chờ #" + id + ".");
          } catch (Exception ex) {
            alert(ex.getMessage());
          }
        });

    Button checkout = new Button("Thanh toán đơn hàng  →");
    checkout.getStyleClass().addAll("primary-button", "pos-checkout-button");
    checkout.setMaxWidth(Double.MAX_VALUE);

    checkout.setOnAction(
        e -> {
          try {

            if (cart.isEmpty()) {
              alert("Không thể thanh toán đơn hàng rỗng.");
              return;
            }

            BigDecimal pct = new BigDecimal(discount.getText().trim());
            if (pct.signum() < 0 || pct.compareTo(BigDecimal.valueOf(100)) > 0) {
              alert("Giảm giá phải từ 0 đến 100%.");
              return;
            }
            int redeemPoints = Integer.parseInt(redeem.getText().trim());
            if (redeemPoints < 0) {
              alert("Điểm đổi không được âm.");
              return;
            }

            long customerId =
                customers.getSelectionModel().getSelectedIndex() <= 0
                    ? 0
                    : Long.parseLong(customers.getValue().split(" ·")[0]);
            long tableId =
                tables.getSelectionModel().getSelectedIndex() <= 0
                    ? 0
                    : Long.parseLong(tables.getValue().split(" ·")[0]);
            BigDecimal subtotal =
                cart.stream().map(CartLine::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal amount =
                subtotal
                    .multiply(pct)
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP)
                    .add(BigDecimal.valueOf(redeemPoints).multiply(BigDecimal.valueOf(100)));
            if (amount.compareTo(subtotal) > 0) {
              alert("Giảm giá và điểm đổi vượt quá tạm tính.");
              return;
            }
            BigDecimal tax =
                subtotal
                    .subtract(amount)
                    .multiply(taxPercent)
                    .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            BigDecimal payable = subtotal.subtract(amount).add(tax);
            boolean transfer = method.getValue().equals("Chuyển khoản");
            String paymentReference =
                transfer
                    ? "SP-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT)
                    : null;
            if (transfer) {
              if (!showTransferQr(payable, paymentReference)) return;
            } else if (!confirm(
                "Xác nhận thanh toán "
                    + money(payable)
                    + " (đã giảm "
                    + money(amount)
                    + ", thuế "
                    + money(tax)
                    + ")?")) return;
            long id =
                sales.checkout(
                    user,
                    cart,
                    transfer ? "TRANSFER" : "CASH",
                    customerId,
                    tableId,
                    pct,
                    taxPercent,
                    redeemPoints,
                    promoCode.getText().trim(),
                    paymentReference);
            cart.clear();
            promoCode.clear();
            discount.setText("0");
            discount.setDisable(!user.hasPermission("discount.apply"));
            refreshCart();
            alert("Thanh toán thành công. Mã đơn: SP-" + id);

          } catch (Exception ex) {
            alert("Thanh toán thất bại: " + ex.getMessage());
          }
        });

    Label cartHeading = new Label("MÓN TRONG ĐƠN");
    cartHeading.getStyleClass().add("eyebrow");
    right
        .getChildren()
        .addAll(
            tables,
            customers,
            new HBox(8, new Label("Giảm %"), discount),
            new HBox(8, promoCode, applyPromo),
            redeem,
            cartHeading,
            lines,
            new Separator(),
            taxLine,
            total,
            method,
            saveDraft,
            checkout);

    cartRefresh =
        () -> {
          lines.getChildren().clear();
          BigDecimal subtotal = BigDecimal.ZERO;
          for (CartLine l : new ArrayList<>(cart)) {
            subtotal = subtotal.add(l.total());
            HBox row = new HBox(8);
            row.getStyleClass().add("pos-cart-row");
            Label name = new Label(l.product().name() + "\n" + money(l.product().price()));
            name.getStyleClass().add("pos-cart-name");
            name.setWrapText(true);
            HBox.setHgrow(name, Priority.ALWAYS);
            Button minus = new Button("−"),
                qty = new Button("" + l.quantity()),
                plus = new Button("+"),
                note = new Button(l.note().isBlank() ? "Ghi chú" : "✎"),
                del = new Button("×");
            minus.getStyleClass().add("pos-qty-button");
            qty.getStyleClass().add("pos-qty-value");
            plus.getStyleClass().add("pos-qty-button");
            note.setOnAction(e -> editNote(l));
            minus.setOnAction(
                e -> {
                  change(l, -1);
                  refreshCart();
                });
            plus.setOnAction(
                e -> {
                  change(l, 1);
                  refreshCart();
                });
            del.getStyleClass().add("pos-remove-button");
            del.setOnAction(
                e -> {
                  cart.remove(l);
                  refreshCart();
                });
            row.getChildren().addAll(name, minus, qty, plus, note, del);
            lines.getChildren().add(row);
          }
          if (cart.isEmpty()) {
            Label empty = new Label("Chọn món từ thực đơn để bắt đầu hóa đơn.");
            empty.setWrapText(true);
            empty.getStyleClass().add("muted");
            lines.getChildren().add(empty);
          }
          BigDecimal pct;
          try {
            pct = new BigDecimal(discount.getText().trim());

          } catch (Exception ignored) {
            pct = BigDecimal.ZERO;
          }
          if (pct.signum() < 0 || pct.compareTo(BigDecimal.valueOf(100)) > 0) pct = BigDecimal.ZERO;
          int points;
          try {
            points = Integer.parseInt(redeem.getText().trim());

          } catch (Exception ignored) {
            points = 0;
          }
          if (points < 0) points = 0;
          BigDecimal amount =
              subtotal
                  .multiply(pct)
                  .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP)
                  .add(BigDecimal.valueOf(points).multiply(BigDecimal.valueOf(100)));
          if (amount.compareTo(subtotal) > 0) amount = subtotal;
          BigDecimal tax =
              subtotal
                  .subtract(amount)
                  .multiply(taxPercent)
                  .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
          taxLine.setText(
              "Thuế (" + taxPercent.stripTrailingZeros().toPlainString() + "%): " + money(tax));
          total.setText("Tổng  " + money(subtotal.subtract(amount).add(tax)));
        };

    discount.textProperty().addListener((o, a, b) -> refreshCart());
    redeem.textProperty().addListener((o, a, b) -> refreshCart());
    refreshCart();
    layout.getChildren().addAll(left, right);
    HBox.setHgrow(left, Priority.ALWAYS);
    p.getChildren().add(layout);
    show(p);
  }

  private boolean showTransferQr(BigDecimal amount, String reference) {

    try {

      javafx.scene.image.WritableImage qr =
          VietQrService.createImage(settings.bankQrConfig(user), amount, reference);
      javafx.scene.image.ImageView image = new javafx.scene.image.ImageView(qr);
      image.setFitWidth(320);
      image.setFitHeight(320);
      image.setPreserveRatio(true);
      image.setSmooth(false);

      Label status = new Label("Mở ứng dụng ngân hàng và quét mã để chuyển khoản.");
      status.getStyleClass().add("muted");

      Label totalLabel = new Label("Số tiền: " + money(amount));
      totalLabel.getStyleClass().add("stat-value");
      Label refLabel = new Label("Nội dung chuyển khoản: " + reference);
      refLabel.setWrapText(true);

      VBox body = new VBox(12, totalLabel, image, refLabel, status);
      body.setAlignment(javafx.geometry.Pos.CENTER);
      body.setPadding(new Insets(10));

      ButtonType received = new ButtonType("Đã nhận tiền", ButtonBar.ButtonData.OK_DONE);
      ButtonType cancel = new ButtonType("Hủy", ButtonBar.ButtonData.CANCEL_CLOSE);
      Dialog<ButtonType> dialog = new Dialog<>();
      dialog.setTitle("Thanh toán chuyển khoản");
      dialog.setHeaderText("Yêu cầu khách chuyển đúng số tiền và nội dung bên dưới");
      dialog.getDialogPane().getButtonTypes().addAll(received, cancel);
      dialog.getDialogPane().setContent(body);
      dialog.getDialogPane().setPrefWidth(390);

      return dialog.showAndWait().orElse(cancel) == received;

    } catch (Exception ex) {
      alert("Không thể tạo mã QR: " + ex.getMessage());
      return false;
    }
  }

  private void editNote(CartLine line) {
    TextInputDialog d = new TextInputDialog(line.note());
    d.setTitle("Ghi chú món");
    d.setHeaderText("Ghi chú cho " + line.product().name());
    d.showAndWait()
        .ifPresent(
            value -> {
              int index = cart.indexOf(line);
              if (index >= 0)
                cart.set(index, new CartLine(line.product(), line.quantity(), value.trim()));
              refreshCart();
            });
  }

  private void showReservations() {

    try {

      VBox p =
          page(
              "V\u1eacN H\u00c0NH",
              "\u0110\u1eb7t b\u00e0n",
              "Ti\u1ebfp nh\u1eadn, c\u1eadp nh\u1eadt v\u00e0 theo d\u00f5i l\u1ecbch \u0111\u1eb7t b\u00e0n trong nh\u00e0 h\u00e0ng.");
      TextField search = new TextField();
      search.setPromptText(
          "T\u00ecm kh\u00e1ch, s\u1ed1 \u0111i\u1ec7n tho\u1ea1i ho\u1eb7c b\u00e0n...");
      Button add = new Button("\uFF0B T\u1ea1o \u0111\u1eb7t b\u00e0n");
      add.getStyleClass().add("primary-button");

      TableView<ReservationService.Reservation> table = new TableView<>();
      table.getStyleClass().add("data-table");
      String[] headings = {
        "M\u00e3",
        "B\u00e0n",
        "Kh\u00e1ch \u0111\u1eb7t",
        "\u0110i\u1ec7n tho\u1ea1i",
        "S\u1ed1 kh\u00e1ch",
        "B\u1eaft \u0111\u1ea7u",
        "K\u1ebft th\u00fac",
        "Tr\u1ea1ng th\u00e1i",
        "Ghi ch\u00fa"
      };
      DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

      for (int i = 0; i < headings.length; i++) {
        int col = i;
        TableColumn<ReservationService.Reservation, String> c = new TableColumn<>(headings[i]);
        c.setCellValueFactory(
            x -> {
              ReservationService.Reservation r = x.getValue();
              String value =
                  switch (col) {
                    case 0 -> String.valueOf(r.id());
                    case 1 -> r.table();
                    case 2 -> r.guest();
                    case 3 -> r.phone();
                    case 4 -> String.valueOf(r.partySize());
                    case 5 -> r.startsAt().format(fmt);
                    case 6 -> r.endsAt().format(fmt);
                    case 7 ->
                        switch (r.status()) {
                          case "BOOKED" -> "\u0110\u00e3 \u0111\u1eb7t";
                          case "SEATED" -> "\u0110ang ph\u1ee5c v\u1ee5";
                          case "CANCELLED" -> "\u0110\u00e3 h\u1ee7y";
                          default -> "Ho\u00e0n t\u1ea5t";
                        };
                    default -> r.note();
                  };
              return new ReadOnlyObjectWrapper<>(value);
            });
        table.getColumns().add(c);
      }

      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      Runnable reload =
          () -> {
            try {
              List<ReservationService.Reservation> rows = reservations.list(user);
              String q =
                  search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
              table.setItems(
                  FXCollections.observableArrayList(
                      rows.stream()
                          .filter(
                              r ->
                                  q.isEmpty()
                                      || r.table().toLowerCase(Locale.ROOT).contains(q)
                                      || r.guest().toLowerCase(Locale.ROOT).contains(q)
                                      || r.phone().contains(q))
                          .toList()));

            } catch (Exception ex) {
              showError(ex);
            }
          };
      search.textProperty().addListener((o, a, b) -> reload.run());
      reload.run();

      Button edit = new Button("Ch\u1ec9nh s\u1eeda l\u1ecbch");
      edit.getStyleClass().add("secondary-button");
      Button seat = new Button("Kh\u00e1ch \u0111\u00e3 \u0111\u1ebfn");
      seat.getStyleClass().add("secondary-button");
      Button cancel = new Button("H\u1ee7y \u0111\u1eb7t b\u00e0n");
      cancel.getStyleClass().add("secondary-button");
      Button finish = new Button("Ho\u00e0n t\u1ea5t ph\u1ee5c v\u1ee5");
      finish.getStyleClass().add("secondary-button");
      edit.setDisable(true);
      seat.setDisable(true);
      cancel.setDisable(true);
      finish.setDisable(true);

      table
          .getSelectionModel()
          .selectedItemProperty()
          .addListener(
              (o, a, r) -> {
                edit.setDisable(r == null || !"BOOKED".equals(r.status()));
                seat.setDisable(r == null || !"BOOKED".equals(r.status()));
                cancel.setDisable(r == null || !"BOOKED".equals(r.status()));
                finish.setDisable(r == null || !"SEATED".equals(r.status()));
              });

      add.setOnAction(e -> editReservation(null, reload));
      edit.setOnAction(
          e -> {
            ReservationService.Reservation r = table.getSelectionModel().getSelectedItem();
            if (r != null) editReservation(r, reload);
          });

      seat.setOnAction(
          e -> {
            ReservationService.Reservation r = table.getSelectionModel().getSelectedItem();
            if (r == null) return;
            try {
              reservations.seat(user, r.id());
              reload.run();
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      cancel.setOnAction(
          e -> {
            ReservationService.Reservation r = table.getSelectionModel().getSelectedItem();
            if (r == null) return;
            if (confirm(
                "H\u1ee7y l\u1ecbch \u0111\u1eb7t c\u1ee7a "
                    + r.guest()
                    + " t\u1ea1i b\u00e0n "
                    + r.table()
                    + "?"))
              try {
                reservations.cancel(user, r.id());
                reload.run();
              } catch (Exception ex) {
                alert(ex.getMessage());
              }
          });

      finish.setOnAction(
          e -> {
            ReservationService.Reservation r = table.getSelectionModel().getSelectedItem();
            if (r == null) return;
            if (confirm(
                "\u0110\u00e1nh d\u1ea5u kh\u00e1ch "
                    + r.guest()
                    + " \u0111\u00e3 ho\u00e0n t\u1ea5t?"))
              try {
                reservations.complete(user, r.id());
                reload.run();
              } catch (Exception ex) {
                alert(ex.getMessage());
              }
          });

      p.getChildren()
          .addAll(new HBox(10, search, add), new HBox(10, edit, seat, cancel, finish), table);
      show(p);

    } catch (Exception ex) {
      showError(ex);
    }
  }

  private void editReservation(ReservationService.Reservation existing, Runnable reload) {

    try {
      List<List<Object>> tableRows = catalog.list(user, "tables");
      if (tableRows.isEmpty()) {
        alert(
            "Ch\u01b0a c\u00f3 b\u00e0n ho\u1ea1t \u0111\u1ed9ng. H\u00e3y t\u1ea1o b\u00e0n tr\u01b0\u1edbc.");
        return;
      }

      Dialog<ButtonType> d = new Dialog<>();
      d.setTitle(
          existing == null
              ? "T\u1ea1o \u0111\u1eb7t b\u00e0n"
              : "C\u1eadp nh\u1eadt \u0111\u1eb7t b\u00e0n");
      ButtonType save = new ButtonType("L\u01b0u l\u1ecbch", ButtonBar.ButtonData.OK_DONE);
      d.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

      TextField guest = new TextField(existing == null ? "" : existing.guest());
      guest.setPromptText("T\u00ean kh\u00e1ch \u0111\u1eb7t b\u00e0n");
      TextField phone = new TextField(existing == null ? "" : existing.phone());
      phone.setPromptText("S\u1ed1 \u0111i\u1ec7n tho\u1ea1i");
      TextField party =
          new TextField(existing == null ? "2" : String.valueOf(existing.partySize()));
      TextField note = new TextField(existing == null ? "" : existing.note());
      note.setPromptText("Ghi ch\u00fa (kh\u00f4ng b\u1eaft bu\u1ed9c)");
      DatePicker date =
          new DatePicker(existing == null ? LocalDate.now() : existing.startsAt().toLocalDate());
      ComboBox<String> time = new ComboBox<>();
      for (int minute = 8 * 60; minute < 24 * 60; minute += 30)
        time.getItems().add(String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60));
      String selectedTime =
          existing == null
              ? time.getItems().stream()
                  .filter(v -> java.time.LocalTime.parse(v).isAfter(java.time.LocalTime.now()))
                  .findFirst()
                  .orElse("08:00")
              : existing
                  .startsAt()
                  .toLocalTime()
                  .withSecond(0)
                  .withNano(0)
                  .toString()
                  .substring(0, 5);
      if (!time.getItems().contains(selectedTime)) time.getItems().add(selectedTime);
      time.setValue(selectedTime);

      ComboBox<String> tableChoice = new ComboBox<>();
      for (List<Object> row : tableRows)
        tableChoice.getItems().add(row.get(0) + " \u00b7 " + row.get(1) + " \u00b7 " + row.get(2));
      String selectedTable =
          existing == null
              ? null
              : tableRows.stream()
                  .filter(row -> String.valueOf(row.get(1)).equals(existing.table()))
                  .map(row -> row.get(0) + " \u00b7 " + row.get(1) + " \u00b7 " + row.get(2))
                  .findFirst()
                  .orElse(null);
      if (selectedTable != null) tableChoice.setValue(selectedTable);
      else tableChoice.getSelectionModel().selectFirst();

      GridPane grid = new GridPane();
      grid.setHgap(12);
      grid.setVgap(10);
      grid.addRow(0, new Label("Kh\u00e1ch"), guest);
      grid.addRow(1, new Label("\u0110i\u1ec7n tho\u1ea1i"), phone);
      grid.addRow(2, new Label("S\u1ed1 kh\u00e1ch"), party);
      grid.addRow(3, new Label("Ng\u00e0y"), date);
      grid.addRow(4, new Label("Gi\u1edd"), time);
      grid.addRow(5, new Label("B\u00e0n"), tableChoice);
      grid.addRow(6, new Label("Ghi ch\u00fa"), note);
      d.getDialogPane().setContent(grid);

      d.showAndWait()
          .filter(v -> v == save)
          .ifPresent(
              v -> {
                try {
                  if (date.getValue() == null
                      || time.getValue() == null
                      || tableChoice.getValue() == null)
                    throw new IllegalArgumentException(
                        "Ch\u1ecdn ng\u00e0y, gi\u1edd v\u00e0 b\u00e0n.");
                  int count = Integer.parseInt(party.getText().trim());
                  long tableId = Long.parseLong(tableChoice.getValue().split(" \u00b7")[0]);
                  LocalDateTime starts =
                      LocalDateTime.of(date.getValue(), java.time.LocalTime.parse(time.getValue()));
                  if (existing == null) {
                    long id =
                        reservations.create(
                            user,
                            tableId,
                            guest.getText(),
                            phone.getText(),
                            count,
                            starts,
                            note.getText());
                    alert("\u0110\u00e3 t\u1ea1o l\u1ecbch \u0111\u1eb7t b\u00e0n #" + id + ".");
                  } else {
                    reservations.update(
                        user,
                        existing.id(),
                        tableId,
                        guest.getText(),
                        phone.getText(),
                        count,
                        starts,
                        note.getText());
                    alert("\u0110\u00e3 c\u1eadp nh\u1eadt l\u1ecbch \u0111\u1eb7t b\u00e0n.");
                  }
                  reload.run();
                } catch (Exception ex) {
                  alert(ex.getMessage());
                }
              });

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private Runnable cartRefresh = () -> {};

  private void refreshCart() {
    cartRefresh.run();
  }

  private void change(CartLine line, int d) {
    cart.remove(line);
    if (line.quantity() + d > 0)
      cart.add(new CartLine(line.product(), line.quantity() + d, line.note()));
  }

  private void showTables() {
    boolean manage = user.hasPermission("tables.manage");
    VBox p =
        page(
            "VẬN HÀNH",
            "Sơ đồ bàn",
            "Kéo thả để sắp xếp mặt bằng. Chọn bàn để mở POS hoặc cập nhật trạng thái.");
    FlowPane actions = new FlowPane(10, 10);
    actions.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
    ComboBox<String> area = new ComboBox<>();
    area.setPromptText("Tất cả khu vực");
    area.setMinWidth(190);
    Button add = new Button("＋ Thêm bàn");
    add.getStyleClass().add("primary-button");
    add.setVisible(manage);
    add.setManaged(manage);
    Button moveArea = new Button("Chuyển khu vực");
    moveArea.getStyleClass().add("secondary-button");
    moveArea.setVisible(manage);
    moveArea.setManaged(manage);
    Button delete = new Button("Xóa bàn");
    delete.getStyleClass().add("secondary-button");
    delete.setVisible(manage);
    delete.setManaged(manage);
    Button reset = new Button("Tải lại sơ đồ");
    reset.getStyleClass().add("secondary-button");
    Button reservationsButton = new Button("Đặt bàn");
    reservationsButton.getStyleClass().add("secondary-button");
    reservationsButton.setVisible(user.hasPermission("reservations.manage"));
    reservationsButton.setManaged(user.hasPermission("reservations.manage"));
    reservationsButton.setOnAction(e -> showReservations());
    actions.getChildren().addAll(area, add, moveArea, delete, reset, reservationsButton);
    StackPane mapFrame = new StackPane();
    mapFrame.getStyleClass().add("floor-map-frame");
    Pane map = new Pane();
    moveArea.setOnAction(e -> chooseTableToMoveArea(map, area));
    delete.setOnAction(e -> chooseTableToDelete(map, area));
    map.getStyleClass().add("floor-map");
    map.setPrefSize(980, 620);
    ScrollPane scroll = new ScrollPane(map);
    scroll.setFitToWidth(false);
    scroll.setFitToHeight(false);
    scroll.setPannable(true);
    scroll.getStyleClass().add("floor-map-scroll");
    mapFrame.getChildren().add(scroll);
    VBox.setVgrow(mapFrame, Priority.ALWAYS);
    Runnable reload = () -> populateTableBoard(map, area);
    area.setOnAction(e -> reload.run());
    reset.setOnAction(e -> reload.run());
    add.setOnAction(e -> editGeneric("tables", 0, null, reload));
    p.getChildren().addAll(actions, mapFrame);
    reload.run();
    show(p);
  }

  private void populateTableBoard(Pane map, ComboBox<String> area) {
    Task<List<TableLayoutService.TableSpot>> task =
        new Task<>() {
          @Override
          protected List<TableLayoutService.TableSpot> call() throws Exception {
            return tableLayout.list(user);
          }
        };
    task.setOnSucceeded(e -> renderTableBoard(map, area, task.getValue()));
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(
              "Không tải được sơ đồ bàn: "
                  + (error == null ? "Lỗi không xác định." : error.getMessage()));
        });
    Thread worker = new Thread(task, "salespro-table-loader");
    worker.setDaemon(true);
    worker.start();
  }

  private void renderTableBoard(
      Pane map, ComboBox<String> area, List<TableLayoutService.TableSpot> tables) {
    floorTables = tables;
    map.getChildren().clear();
    List<String> areas =
        tables.stream()
            .map(TableLayoutService.TableSpot::area)
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toList();
    String requested = area.getValue();
    List<String> options = new ArrayList<>();
    options.add("Tất cả khu vực");
    options.addAll(areas);
    final String selectedArea =
        requested == null || !options.contains(requested) ? "Tất cả khu vực" : requested;
    area.setOnAction(null);
    area.setItems(FXCollections.observableArrayList(options));
    area.setValue(selectedArea);
    area.setOnAction(e -> populateTableBoard(map, area));
    List<TableLayoutService.TableSpot> visible =
        tables.stream()
            .filter(
                t ->
                    "Tất cả khu vực".equals(selectedArea) || Objects.equals(t.area(), selectedArea))
            .toList();
    long free = visible.stream().filter(t -> "FREE".equals(t.status())).count(),
        serving = visible.stream().filter(t -> "SERVING".equals(t.status())).count(),
        reserved = visible.stream().filter(t -> "RESERVED".equals(t.status())).count();
    HBox legend =
        new HBox(
            16,
            legendItem("Trống", free, "table-status-free"),
            legendItem("Đang phục vụ", serving, "table-status-serving"),
            legendItem("Đã đặt", reserved, "table-status-reserved"));
    legend.getStyleClass().add("floor-map-legend");
    map.getChildren().add(legend);
    int slot = 0;
    for (TableLayoutService.TableSpot spot : visible) {
      int position = slot++;
      double x = spot.x() == null ? 42 + (position % 5) * 174 : spot.x(),
          y = spot.y() == null ? 82 + (position / 5) * 150 : spot.y();
      StackPane card = makeFloorTable(spot);
      card.setLayoutX(Math.max(8, Math.min(842, x)));
      card.setLayoutY(Math.max(70, Math.min(480, y)));
      makeTableDraggable(card, map, area, spot);
      map.getChildren().add(card);
    }
    if (visible.isEmpty()) {
      Label empty = new Label("Khu vực chưa có bàn. Dùng “Thêm bàn” để bắt đầu.");
      empty.getStyleClass().add("muted");
      empty.setLayoutX(35);
      empty.setLayoutY(92);
      map.getChildren().add(empty);
    }
  }

  private HBox legendItem(String label, long count, String style) {
    Circle dot = new Circle(5);
    dot.getStyleClass().add(style);
    Label text = new Label(label + "  " + count);
    text.getStyleClass().add("muted");
    return new HBox(7, dot, text);
  }

  private StackPane makeFloorTable(TableLayoutService.TableSpot spot) {
    StackPane card = new StackPane();
    card.setPrefSize(126, 116);
    card.setMinSize(126, 116);
    card.setMaxSize(126, 116);
    card.getStyleClass().add("floor-table-node");
    Circle shape = new Circle(32);
    shape
        .getStyleClass()
        .addAll(
            "floor-table-top",
            switch (spot.status()) {
              case "SERVING" -> "table-status-serving";
              case "RESERVED" -> "table-status-reserved";
              default -> "table-status-free";
            });
    VBox text = new VBox(2);
    text.setMouseTransparent(true);
    text.setAlignment(javafx.geometry.Pos.CENTER);
    Label code = new Label(spot.code());
    code.getStyleClass().add("floor-table-code");
    Label status =
        new Label(
            switch (spot.status()) {
              case "SERVING" -> "Phục vụ";
              case "RESERVED" -> "Đã đặt";
              default -> "Trống";
            });
    status.getStyleClass().add("floor-table-state");
    text.getChildren().addAll(code, status);
    StackPane top = new StackPane(shape, text);
    Circle north = new Circle(6), south = new Circle(6), west = new Circle(6), east = new Circle(6);
    for (Circle seat : List.of(north, south, west, east)) seat.getStyleClass().add("floor-seat");
    card.getChildren().addAll(north, south, west, east, top);
    StackPane.setAlignment(north, javafx.geometry.Pos.TOP_CENTER);
    StackPane.setMargin(north, new Insets(3, 0, 0, 0));
    StackPane.setAlignment(south, javafx.geometry.Pos.BOTTOM_CENTER);
    StackPane.setMargin(south, new Insets(0, 0, 3, 0));
    StackPane.setAlignment(west, javafx.geometry.Pos.CENTER_LEFT);
    StackPane.setMargin(west, new Insets(0, 0, 0, 3));
    StackPane.setAlignment(east, javafx.geometry.Pos.CENTER_RIGHT);
    StackPane.setMargin(east, new Insets(0, 3, 0, 0));
    return card;
  }

  private void makeTableDraggable(
      StackPane card, Pane map, ComboBox<String> area, TableLayoutService.TableSpot spot) {
    final double[] offset = {0, 0};
    final boolean[] moved = {false};
    card.setOnMousePressed(
        e -> {
          javafx.geometry.Point2D local = card.sceneToLocal(e.getSceneX(), e.getSceneY());
          offset[0] = local.getX();
          offset[1] = local.getY();
          moved[0] = false;
        });
    card.setOnMouseDragged(
        e -> {
          if (!user.hasPermission("tables.manage")) return;
          javafx.geometry.Point2D point = map.sceneToLocal(e.getSceneX(), e.getSceneY());
          double x = Math.max(8, Math.min(842, point.getX() - offset[0])),
              y = Math.max(70, Math.min(480, point.getY() - offset[1]));
          if (Math.abs(x - card.getLayoutX()) + Math.abs(y - card.getLayoutY()) > 3)
            moved[0] = true;
          card.setLayoutX(x);
          card.setLayoutY(y);
        });
    card.setOnMouseReleased(
        e -> {
          if (moved[0]) moveTableAsync(spot.id(), card.getLayoutX(), card.getLayoutY(), map, area);
        });
    if (user.hasPermission("pos.use") || user.hasPermission("tables.manage")) {
      ContextMenu menu = new ContextMenu();
      if (user.hasPermission("pos.use")) {
        MenuItem open = new MenuItem("Mở POS tại bàn");
        open.setOnAction(e -> openPosAtTable(spot));
        menu.getItems().add(open);
      }
      if (user.hasPermission("tables.manage")) {
        MenuItem status = new MenuItem("Đổi trạng thái");
        status.setOnAction(e -> editTableStatus(spot, map, area));
        menu.getItems().add(status);
        MenuItem delete = new MenuItem("Xóa bàn");
        delete.setOnAction(e -> deleteTable(spot, map, area));
        if (!menu.getItems().isEmpty()) menu.getItems().add(new SeparatorMenuItem());
        menu.getItems().add(delete);
      }
      card.setOnContextMenuRequested(e -> menu.show(card, e.getScreenX(), e.getScreenY()));
    }
    card.setOnMouseClicked(
        e -> {
          if (moved[0]) {
            e.consume();
            return;
          }
          if ("SERVING".equals(spot.status())) showTableOrders(spot);
          else if (user.hasPermission("tables.manage")) {
            String current =
                switch (spot.status()) {
                  case "SERVING" -> "Đang phục vụ";
                  case "RESERVED" -> "Đã đặt";
                  default -> "Trống";
                };
            ChoiceDialog<String> dialog =
                new ChoiceDialog<>(current, List.of("Trống", "Đang phục vụ", "Đã đặt"));
            dialog.setTitle("Trạng thái bàn");
            dialog.setHeaderText(spot.code() + " · " + spot.area());
            dialog
                .showAndWait()
                .ifPresent(
                    choice -> {
                      try {
                        String status =
                            switch (choice) {
                              case "Đang phục vụ" -> "SERVING";
                              case "Đã đặt" -> "RESERVED";
                              default -> "FREE";
                            };
                        setTableStatusAsync(spot.id(), status, map, area);
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          } else openPosAtTable(spot);
        });
  }

  private void chooseTableToMoveArea(Pane map, ComboBox<String> area) {
    String selectedArea = area.getValue();
    List<TableLayoutService.TableSpot> choices =
        floorTables.stream()
            .filter(
                spot ->
                    selectedArea == null
                        || "Tất cả khu vực".equals(selectedArea)
                        || Objects.equals(spot.area(), selectedArea))
            .toList();
    if (choices.isEmpty()) {
      alert("Không có bàn nào trong khu vực đã chọn.");
      return;
    }
    List<String> labels = choices.stream().map(spot -> spot.code() + " · " + spot.area()).toList();
    ChoiceDialog<String> tableDialog = new ChoiceDialog<>(labels.get(0), labels);
    tableDialog.setTitle("Chuyển khu vực");
    tableDialog.setHeaderText("Chọn bàn cần chuyển");
    tableDialog
        .showAndWait()
        .ifPresent(
            label -> {
              int index = labels.indexOf(label);
              if (index < 0) return;
              TableLayoutService.TableSpot selected = choices.get(index);
              Task<List<String>> task =
                  new Task<>() {
                    @Override
                    protected List<String> call() throws Exception {
                      return tableLayout.areas(user);
                    }
                  };
              task.setOnSucceeded(
                  e -> {
                    List<String> destinations =
                        task.getValue().stream()
                            .filter(target -> !Objects.equals(target, selected.area()))
                            .toList();
                    if (destinations.isEmpty()) {
                      alert("Không có khu vực đích khả dụng.");
                      return;
                    }
                    ChoiceDialog<String> areaDialog =
                        new ChoiceDialog<>(destinations.get(0), destinations);
                    areaDialog.setTitle("Chuyển khu vực");
                    areaDialog.setHeaderText("Chọn khu vực đích cho bàn " + selected.code());
                    areaDialog
                        .showAndWait()
                        .ifPresent(target -> moveTableAreaAsync(selected.id(), target, map, area));
                  });
              task.setOnFailed(
                  e -> {
                    Throwable error = task.getException();
                    alert(error == null ? "Không tải được danh sách khu vực." : error.getMessage());
                  });
              Thread worker = new Thread(task, "salespro-table-areas");
              worker.setDaemon(true);
              worker.start();
            });
  }

  private void moveTableAreaAsync(
      long tableId, String targetArea, Pane map, ComboBox<String> area) {
    Task<Void> task =
        new Task<>() {
          @Override
          protected Void call() throws Exception {
            tableLayout.moveToArea(user, tableId, targetArea);
            return null;
          }
        };
    task.setOnSucceeded(
        e -> {
          area.setOnAction(null);
          area.setValue(targetArea);
          area.setOnAction(event -> populateTableBoard(map, area));
          populateTableBoard(map, area);
        });
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(error == null ? "Không chuyển được bàn." : error.getMessage());
        });
    Thread worker = new Thread(task, "salespro-table-area-move");
    worker.setDaemon(true);
    worker.start();
  }

  private void showTableOrders(TableLayoutService.TableSpot spot) {
    Task<List<OpenOrderService.TableOrder>> task =
        new Task<>() {
          @Override
          protected List<OpenOrderService.TableOrder> call() throws Exception {
            return openOrders.forTable(user, spot.id());
          }
        };
    task.setOnSucceeded(
        e -> {
          List<OpenOrderService.TableOrder> orders = task.getValue();
          if (orders.isEmpty()) {
            alert("Bàn đang phục vụ nhưng chưa có đơn đang mở.");
            return;
          }
          StringBuilder text = new StringBuilder();
          for (OpenOrderService.TableOrder order : orders) {
            text.append(order.code())
                .append(" · ")
                .append(order.paymentStatus())
                .append(" · Tổng: ")
                .append(money(order.total()))
                .append("\n");
            for (OpenOrderService.TableOrderLine item : order.items()) {
              text.append("  • ")
                  .append(item.product())
                  .append(" × ")
                  .append(item.quantity())
                  .append(" — ")
                  .append(tableKitchenStatusText(item.kitchenStatus()));
              if (item.note() != null && !item.note().isBlank())
                text.append(" · ").append(item.note());
              text.append("\n");
            }
            text.append("\n");
          }
          TextArea details = new TextArea(text.toString());
          details.setEditable(false);
          details.setWrapText(true);
          details.setPrefRowCount(
              Math.min(20, Math.max(7, orders.stream().mapToInt(o -> o.items().size() + 2).sum())));
          details.setPrefColumnCount(58);
          Alert dialog = new Alert(Alert.AlertType.INFORMATION);
          dialog.setTitle("Chi tiết bàn");
          dialog.setHeaderText(spot.code() + " · " + spot.area());
          dialog.getDialogPane().setContent(details);
          dialog.getDialogPane().setPrefSize(650, 480);
          dialog.showAndWait();
        });
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(error == null ? "Không tải được danh sách món." : error.getMessage());
        });
    Thread worker = new Thread(task, "salespro-table-orders");
    worker.setDaemon(true);
    worker.start();
  }

  private String tableKitchenStatusText(String status) {
    return switch (status == null ? "" : status) {
      case "PREPARING" -> "Đang chế biến";
      case "READY" -> "Đã xong";
      case "SERVED" -> "Đã phục vụ";
      default -> "Chờ chế biến";
    };
  }

  private void editTableStatus(TableLayoutService.TableSpot spot, Pane map, ComboBox<String> area) {
    String current =
        switch (spot.status()) {
          case "SERVING" -> "Đang phục vụ";
          case "RESERVED" -> "Đã đặt";
          default -> "Trống";
        };
    ChoiceDialog<String> dialog =
        new ChoiceDialog<>(current, List.of("Trống", "Đang phục vụ", "Đã đặt"));
    dialog.setTitle("Trạng thái bàn");
    dialog.setHeaderText(spot.code() + " · " + spot.area());
    dialog
        .showAndWait()
        .ifPresent(
            choice -> {
              String status =
                  switch (choice) {
                    case "Đang phục vụ" -> "SERVING";
                    case "Đã đặt" -> "RESERVED";
                    default -> "FREE";
                  };
              setTableStatusAsync(spot.id(), status, map, area);
            });
  }

  private void chooseTableToDelete(Pane map, ComboBox<String> area) {
    String selectedArea = area.getValue();
    List<TableLayoutService.TableSpot> choices =
        floorTables.stream()
            .filter(
                spot ->
                    selectedArea == null
                        || "Tất cả khu vực".equals(selectedArea)
                        || Objects.equals(spot.area(), selectedArea))
            .toList();
    if (choices.isEmpty()) {
      alert("Không có bàn nào để xóa trong khu vực đã chọn.");
      return;
    }
    List<String> labels = choices.stream().map(spot -> spot.code() + " · " + spot.area()).toList();
    ChoiceDialog<String> dialog = new ChoiceDialog<>(labels.get(0), labels);
    dialog.setTitle("Xóa bàn");
    dialog.setHeaderText("Chọn bàn cần xóa");
    dialog
        .showAndWait()
        .ifPresent(
            label -> {
              int index = labels.indexOf(label);
              if (index >= 0) deleteTable(choices.get(index), map, area);
            });
  }

  private void deleteTable(TableLayoutService.TableSpot spot, Pane map, ComboBox<String> area) {
    if (!confirm(
        "Xóa bàn " + spot.code() + "? Bàn sẽ bị ẩn khỏi sơ đồ và giữ lại trong lịch sử giao dịch."))
      return;
    Task<Void> task =
        new Task<>() {
          @Override
          protected Void call() throws Exception {
            catalog.delete(user, "tables", spot.id());
            return null;
          }
        };
    task.setOnSucceeded(e -> populateTableBoard(map, area));
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(error == null ? "Không xóa được bàn." : error.getMessage());
        });
    Thread worker = new Thread(task, "salespro-table-delete");
    worker.setDaemon(true);
    worker.start();
  }

  private void openPosAtTable(TableLayoutService.TableSpot spot) {
    try {
      boolean available =
          "FREE".equals(spot.status())
              || ("RESERVED".equals(spot.status())
                  && reservations.checkedInTables(user).contains(spot.id()));
      if (!available) {
        alert("Bàn này đang có khách hoặc chưa nhận khách đặt bàn.");
        return;
      }
      selectedTable = spot.id();
      showPos();

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private String catalogPermission(String key) {
    return switch (key) {
      case "menu" -> "menu.manage";
      case "tables" -> "tables.manage";
      case "ingredients", "inventory_history" -> "inventory.manage";
      case "customers" -> "customers.manage";
      case "employees" -> "employees.manage";
      case "areas", "assets" -> "assets.manage";
      case "promotions" -> "promotions.manage";
      case "suppliers" -> "suppliers.manage";
      case "invoices" -> "invoices.view";
      case "orders", "order_events" -> "orders.view";
      default -> "";
    };
  }

  private String paymentMethodText(String value) {
    return switch (value.toUpperCase(Locale.ROOT)) {
      case "CASH" -> "Tiền mặt";
      case "TRANSFER" -> "Chuyển khoản";
      default -> value;
    };
  }

  private void showCatalog(String key) {
    if (key.equals("menu")) {
      showMenu();
      return;
    }
    if (key.equals("tables")) {
      showTables();
      return;
    }
    String title =
        Map.ofEntries(
                Map.entry("ingredients", "Kho nguyên liệu"),
                Map.entry("customers", "Khách hàng"),
                Map.entry("employees", "Nhân viên"),
                Map.entry("suppliers", "Nhà cung cấp"),
                Map.entry("invoices", "Hóa đơn"),
                Map.entry("inventory_history", "Lịch sử kho"),
                Map.entry("orders", "L\u1ecbch s\u1eed giao d\u1ecbch"),
                Map.entry("assets", "C\u01a1 s\u1edf v\u1eadt ch\u1ea5t v\u00e0 t\u00e0i s\u1ea3n"),
                Map.entry("areas", "Qu\u1ea3n l\u00fd khu v\u1ef1c v\u00e0 ph\u00f2ng"),
                Map.entry("promotions", "Khuy\u1ebfn m\u00e3i"),
                Map.entry("order_events", "L\u1ecbch s\u1eed thao t\u00e1c"))
            .get(key);
    try {
      VBox p = page("QUẢN LÝ", title, "Tra cứu và quản lý dữ liệu " + title.toLowerCase() + ".");
      HBox actions = new HBox(10);
      TextField filter = new TextField();
      filter.setPromptText("Tìm nhanh...");
      Button add = new Button("＋  Thêm mới");
      add.getStyleClass().add("primary-button");
      boolean canAdd = !"STAFF".equals(user.role()) || "customers".equals(key);
      add.setVisible(canAdd);
      add.setManaged(canAdd);
      TableView<List<Object>> table = genericTable(key);
      Runnable reload =
          () -> {
            try {
              table.setItems(FXCollections.observableArrayList(catalog.list(user, key)));

            } catch (Exception e) {
              showError(e);
            }
          };
      reload.run();
      filter
          .textProperty()
          .addListener(
              (o, a, b) ->
                  table.setItems(
                      FXCollections.observableArrayList(
                          catalog.list(user, key).stream()
                              .filter(row -> row.toString().toLowerCase().contains(b.toLowerCase()))
                              .toList())));
      actions.getChildren().addAll(filter, add);
      if (key.equals("customers")) {
        Button history = new Button("Lịch sử mua");
        history.getStyleClass().add("secondary-button");
        history.setVisible(user.hasPermission("customers.manage") || user.hasPermission("pos.use"));
        history.setManaged(user.hasPermission("customers.manage") || user.hasPermission("pos.use"));
        history.setOnAction(
            e -> {
              List<Object> selected = table.getSelectionModel().getSelectedItem();
              if (selected == null) {
                alert("Chọn khách hàng trước.");
                return;
              }
              showCustomerHistory(
                  ((Number) selected.get(0)).longValue(), String.valueOf(selected.get(1)));
            });
        actions.getChildren().add(history);
      }
      if (key.equals("invoices") && user.hasPermission("refunds.manage")) {
        Button refund = new Button("Hoàn tiền");
        refund.getStyleClass().add("secondary-button");
        refund.setOnAction(
            e -> {
              List<Object> selected = table.getSelectionModel().getSelectedItem();
              if (selected == null) {
                alert("Chọn hóa đơn cần hoàn trước.");
                return;
              }
              if (!confirm(
                  "Xác nhận hoàn toàn bộ hóa đơn "
                      + selected.get(1)
                      + "? Kho nguyên liệu và điểm khách hàng sẽ được điều chỉnh.")) return;
              TextInputDialog reason = new TextInputDialog();
              reason.setHeaderText("Nhập lý do hoàn tiền");
              reason
                  .showAndWait()
                  .ifPresent(
                      v -> {
                        try {
                          sales.refund(user, ((Number) selected.get(6)).longValue(), v);
                          reload.run();
                          alert("Đã hoàn tiền và hoàn nguyên kho.");
                        } catch (Exception ex) {
                          alert(ex.getMessage());
                        }
                      });
            });
        actions.getChildren().add(refund);
      }
      if (key.equals("invoices")) {
        Button detail = new Button("Xem / in hóa đơn");
        detail.getStyleClass().add("secondary-button");
        detail.setOnAction(
            e -> {
              List<Object> selected = table.getSelectionModel().getSelectedItem();
              if (selected == null) {
                alert("Chọn hóa đơn trước.");
                return;
              }
              showInvoice(((Number) selected.get(6)).longValue());
            });
        actions.getChildren().add(detail);
      }
      if (key.equals("ingredients")) {
        Button stock = new Button("＋ Nhập kho");
        stock.getStyleClass().add("secondary-button");
        stock.setOnAction(e -> receiveStock(table));
        actions.getChildren().add(stock);
        Button recipe = new Button("Định mức món");
        recipe.getStyleClass().add("secondary-button");
        recipe.setVisible(user.hasPermission("recipes.manage"));
        recipe.setManaged(user.hasPermission("recipes.manage"));
        recipe.setOnAction(e -> showRecipes());
        actions.getChildren().add(recipe);
        Button history = new Button("Lịch sử kho");
        history.getStyleClass().add("secondary-button");
        history.setOnAction(e -> showCatalog("inventory_history"));
        actions.getChildren().add(history);
      }
      boolean readOnly =
          List.of("invoices", "orders", "order_events", "inventory_history").contains(key);
      String permission = catalogPermission(key);
      boolean canManage = user.hasPermission(permission);
      boolean canCreate = canManage || (key.equals("customers") && user.hasPermission("pos.use"));
      add.setVisible(!readOnly && canCreate);
      add.setManaged(!readOnly && canCreate);
      add.setOnAction(e -> editGeneric(key, 0, null, reload));
      table.setRowFactory(
          tv -> {
            TableRow<List<Object>> row = new TableRow<>();
            ContextMenu cm = new ContextMenu();
            MenuItem edit = new MenuItem("Chỉnh sửa");
            edit.setOnAction(
                e ->
                    editGeneric(
                        key, ((Number) row.getItem().get(0)).longValue(), row.getItem(), reload));
            MenuItem del = new MenuItem("Ngừng hoạt động");
            del.setOnAction(
                e -> {
                  if (confirm("Ngừng bản ghi này?"))
                    try {
                      catalog.delete(user, key, ((Number) row.getItem().get(0)).longValue());
                      reload.run();
                    } catch (Exception ex) {
                      alert(ex.getMessage());
                    }
                });
            edit.setDisable(readOnly || !canManage);
            del.setDisable(readOnly || !canManage);
            cm.getItems().addAll(edit, del);
            row.contextMenuProperty()
                .bind(
                    javafx.beans.binding.Bindings.when(row.emptyProperty())
                        .then((ContextMenu) null)
                        .otherwise(cm));
            return row;
          });
      p.getChildren().addAll(actions, table);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private TableView<List<Object>> genericTable(String key) throws SQLException {
    TableView<List<Object>> t = new TableView<>();
    List<String> names = catalog.columns(key);
    if (names.isEmpty()) names = List.of("Mã", "Tên", "Thông tin", "Giá trị", "Thời gian");
    int count = names.size();
    int valueOffset = catalog.displayValueOffset(key);
    for (int i = 0; i < count; i++) {
      final int n = i + valueOffset;
      String heading = names.get(i);
      TableColumn<List<Object>, Object> c = new TableColumn<>(heading);
      c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().get(n)));
      c.setPrefWidth(i + valueOffset == 0 ? 75 : Math.max(120, 700.0 / count));
      if (heading.toLowerCase(Locale.ROOT).contains("trạng thái")) {
        c.setCellFactory(
            col ->
                new TableCell<>() {
                  private final Label pill = new Label();

                  @Override
                  protected void updateItem(Object value, boolean empty) {
                    super.updateItem(value, empty);
                    getStyleClass().removeAll("status-cell");
                    pill.getStyleClass()
                        .removeAll(
                            "status-pill",
                            "status-green",
                            "status-blue",
                            "status-orange",
                            "status-red",
                            "status-neutral");
                    if (empty || value == null) {
                      setGraphic(null);
                      setText(null);
                      return;
                    }
                    String raw = value.toString();
                    pill.setText(statusText(raw));
                    pill.getStyleClass().addAll("status-pill", statusClass(raw));
                    setGraphic(pill);
                    setText(null);
                  }
                });

      } else if (heading.toLowerCase(Locale.ROOT).contains("tồn kho")
          || heading.toLowerCase(Locale.ROOT).contains("tối thiểu"))
        c.setCellFactory(
            col ->
                new TableCell<>() {
                  @Override
                  protected void updateItem(Object v, boolean empty) {
                    super.updateItem(v, empty);
                    setText(
                        empty || v == null
                            ? null
                            : (v instanceof BigDecimal amount
                                ? amount.stripTrailingZeros().toPlainString()
                                : v.toString()));
                  }
                });
      else if (i > 0
          && (heading.toLowerCase(Locale.ROOT).contains("tiền")
              || heading.toLowerCase(Locale.ROOT).contains("lương")))
        c.setCellFactory(
            col ->
                new TableCell<>() {
                  @Override
                  protected void updateItem(Object v, boolean empty) {
                    super.updateItem(v, empty);
                    setText(empty || v == null ? null : money(v));
                  }
                });
      else if (heading.toLowerCase(Locale.ROOT).contains("hình thức thanh toán"))
        c.setCellFactory(
            col ->
                new TableCell<>() {
                  @Override
                  protected void updateItem(Object v, boolean empty) {
                    super.updateItem(v, empty);
                    setText(empty || v == null ? null : paymentMethodText(v.toString()));
                  }
                });
      t.getColumns().add(c);
    }
    t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
    t.getStyleClass().add("data-table");
    return t;
  }

  private String statusText(String value) {
    return switch (value.toUpperCase(Locale.ROOT)) {
      case "FREE" -> "Trống";
      case "SERVING", "SEATED" -> "Đang phục vụ";
      case "RESERVED", "BOOKED" -> "Đã đặt";
      case "OPEN" -> "Đang mở";
      case "PAID" -> "Đã thanh toán";
      case "CANCELLED" -> "Đã hủy";
      case "REFUNDED" -> "Đã hoàn tiền";
      case "RECEIVED" -> "Đã nhập";
      case "DRAFT" -> "Nháp";
      case "ACTIVE" -> "Đang hoạt động";
      case "IN" -> "Nhập kho";
      case "OUT" -> "Xuất kho";
      case "ADJUST" -> "Điều chỉnh";
      default -> value;
    };
  }

  private String statusClass(String value) {
    return switch (value.toUpperCase(Locale.ROOT)) {
      case "FREE", "PAID", "RECEIVED", "ACTIVE", "IN" -> "status-green";
      case "RESERVED", "BOOKED", "OPEN" -> "status-blue";
      case "SERVING", "SEATED", "DRAFT", "ADJUST" -> "status-orange";
      case "CANCELLED", "REFUNDED", "OUT" -> "status-red";
      default -> "status-neutral";
    };
  }

  private void editGeneric(String key, long id, List<Object> data, Runnable reload) {
    try {
      List<String> labels = catalog.columns(key);
      if (labels.isEmpty()) return;
      Dialog<List<String>> d = new Dialog<>();
      d.setTitle(id == 0 ? "Th\u00eam m\u1edbi" : "Ch\u1ec9nh s\u1eeda");
      ButtonType save = new ButtonType("L\u01b0u", ButtonBar.ButtonData.OK_DONE);
      d.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
      GridPane g = new GridPane();
      g.setHgap(12);
      g.setVgap(10);
      List<Control> fields = new ArrayList<>();
      for (int i = 0; i < labels.size(); i++) {
        String current = id == 0 ? "" : String.valueOf(data.get(i + 1));
        Control field;
        if ("tables".equals(key) && i == 1) {
          ComboBox<String> choices = new ComboBox<>();
          choices.setMaxWidth(Double.MAX_VALUE);
          List<String> names =
              catalog.list(user, "areas").stream().map(row -> String.valueOf(row.get(1))).toList();
          choices.getItems().setAll(names);
          if (names.contains(current)) choices.setValue(current);
          else if (!names.isEmpty()) choices.setValue(names.get(0));
          else choices.setPromptText("T\u1ea1o khu v\u1ef1c tr\u01b0\u1edbc");
          field = choices;

        } else {
          TextField text = new TextField(current);
          field = text;
        }
        g.add(new Label(labels.get(i)), 0, i);
        g.add(field, 1, i);
        fields.add(field);
      }
      d.getDialogPane().setContent(g);
      d.setResultConverter(
          b ->
              b == save
                  ? fields.stream()
                      .map(
                          f ->
                              f instanceof TextField tf
                                  ? tf.getText()
                                  : ((ComboBox<?>) f).getValue() == null
                                      ? ""
                                      : String.valueOf(((ComboBox<?>) f).getValue()))
                      .toList()
                  : null);
      d.showAndWait()
          .ifPresent(
              values -> {
                if ("tables".equals(key)) {
                  saveTableAsync(id, values, reload);
                } else
                  try {
                    catalog.save(user, key, id, values);
                    reload.run();
                  } catch (Exception ex) {
                    alert("Kh\u00f4ng l\u01b0u \u0111\u01b0\u1ee3c: " + ex.getMessage());
                  }
              });

    } catch (Exception e) {
      alert(e.getMessage());
    }
  }

  private void saveTableAsync(long id, List<String> values, Runnable reload) {
    Task<Void> task =
        new Task<>() {
          @Override
          protected Void call() throws Exception {
            catalog.save(user, "tables", id, values);
            return null;
          }
        };
    task.setOnSucceeded(e -> reload.run());
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(
              "Kh\u00f4ng l\u01b0u \u0111\u01b0\u1ee3c: "
                  + (error == null ? "Lỗi không xác định." : error.getMessage()));
        });
    Thread worker = new Thread(task, "salespro-table-save");
    worker.setDaemon(true);
    worker.start();
  }

  private void setTableStatusAsync(long tableId, String status, Pane map, ComboBox<String> area) {
    Task<Void> task =
        new Task<>() {
          @Override
          protected Void call() throws Exception {
            catalog.setTableStatus(user, tableId, status);
            return null;
          }
        };
    task.setOnSucceeded(e -> populateTableBoard(map, area));
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(error == null ? "Không cập nhật được trạng thái bàn." : error.getMessage());
          populateTableBoard(map, area);
        });
    Thread worker = new Thread(task, "salespro-table-status");
    worker.setDaemon(true);
    worker.start();
  }

  private void moveTableAsync(long tableId, double x, double y, Pane map, ComboBox<String> area) {
    Task<Void> task =
        new Task<>() {
          @Override
          protected Void call() throws Exception {
            tableLayout.move(user, tableId, x, y);
            return null;
          }
        };
    task.setOnFailed(
        e -> {
          Throwable error = task.getException();
          alert(error == null ? "Không lưu được vị trí bàn." : error.getMessage());
          populateTableBoard(map, area);
        });
    Thread worker = new Thread(task, "salespro-table-layout");
    worker.setDaemon(true);
    worker.start();
  }

  private void receiveStock(TableView<List<Object>> table) {
    List<Object> row = table.getSelectionModel().getSelectedItem();
    if (row == null) {
      alert("Chọn nguyên liệu cần nhập trước.");
      return;
    }
    TextInputDialog d = new TextInputDialog("1");
    d.setHeaderText("Số lượng nhập kho cho " + row.get(1));
    d.showAndWait()
        .ifPresent(
            v -> {
              try {
                catalog.receiveStock(user, ((Number) row.get(0)).longValue(), new BigDecimal(v));
                table.setItems(
                    FXCollections.observableArrayList(catalog.list(user, "ingredients")));
              } catch (Exception e) {
                alert(e.getMessage());
              }
            });
  }

  private void showInvoice(long orderId) {
    try {
      TextArea receipt = new TextArea(invoices.text(user, orderId));
      receipt.setEditable(false);
      receipt.setWrapText(false);
      receipt.setPrefSize(540, 440);
      ButtonType print = new ButtonType("In hóa đơn", ButtonBar.ButtonData.LEFT);
      Alert dialog = new Alert(Alert.AlertType.INFORMATION);
      dialog.setTitle("Chi tiết hóa đơn");
      dialog.setHeaderText(null);
      dialog.getButtonTypes().setAll(print, ButtonType.CLOSE);
      dialog.getDialogPane().setContent(receipt);
      dialog
          .showAndWait()
          .filter(x -> x == print)
          .ifPresent(
              x -> {
                PrinterJob job = PrinterJob.createPrinterJob();
                if (job == null) {
                  alert("Windows chưa có máy in khả dụng.");
                  return;
                }
                if (job.showPrintDialog(content.getScene().getWindow())) {
                  if (job.printPage(receipt)) job.endJob();
                  else alert("Không gửi được hóa đơn tới máy in.");
                }
              });

    } catch (Exception e) {
      alert(e.getMessage());
    }
  }

  private void showCustomerHistory(long customerId, String name) {
    try {
      List<List<Object>> rows = catalog.customerHistory(user, customerId);
      StringBuilder text = new StringBuilder("Lịch sử của ").append(name).append("\n\n");
      BigDecimal spend = BigDecimal.ZERO;
      for (List<Object> row : rows) {
        text.append(row.get(0))
            .append(" · ")
            .append(row.get(1))
            .append(" · ")
            .append(money(row.get(2)))
            .append(" · ")
            .append(row.get(3))
            .append("\n");
        if ("PAID".equals(row.get(1))) spend = spend.add((BigDecimal) row.get(2));
      }
      text.append("\nTổng chi tiêu hợp lệ: ").append(money(spend));
      TextArea area = new TextArea(text.toString());
      area.setEditable(false);
      area.setWrapText(true);
      area.setPrefSize(540, 360);
      Alert dialog = new Alert(Alert.AlertType.INFORMATION);
      dialog.setTitle("Lịch sử khách hàng");
      dialog.setHeaderText(null);
      dialog.getDialogPane().setContent(area);
      dialog.showAndWait();

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private void showAccounts() {
    try {
      VBox p =
          page(
              "QUẢN TRỊ",
              "Tài khoản đăng nhập",
              "Tạo tài khoản, gắn nhân viên và gán vai trò truy cập.");
      TableView<AccountService.Account> t = new TableView<>();
      String[] names = {"ID", "Tên đăng nhập", "Họ tên", "Vai trò", "Nhân viên", "Hoạt động"};
      for (int i = 0; i < names.length; i++) {
        int col = i;
        TableColumn<AccountService.Account, String> c = new TableColumn<>(names[i]);
        c.setCellValueFactory(
            x -> {
              AccountService.Account a = x.getValue();
              return new ReadOnlyObjectWrapper<>(
                  switch (col) {
                    case 0 -> String.valueOf(a.id());
                    case 1 -> a.username();
                    case 2 -> a.fullName();
                    case 3 -> a.role();
                    case 4 -> a.employeeId() == null ? "—" : String.valueOf(a.employeeId());
                    default -> a.active() ? "Có" : "Không";
                  });
            });
        t.getColumns().add(c);
      }
      t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      Runnable reload =
          () -> {
            try {
              t.setItems(FXCollections.observableArrayList(accounts.list(user)));

            } catch (Exception e) {
              showError(e);
            }
          };
      reload.run();
      Button add = new Button("＋ Tạo tài khoản");
      add.getStyleClass().add("primary-button");
      Button edit = new Button("Chỉnh sửa");
      edit.getStyleClass().add("secondary-button");
      add.setOnAction(e -> editAccount(null, reload));
      edit.setOnAction(
          e -> {
            AccountService.Account a = t.getSelectionModel().getSelectedItem();
            if (a == null) {
              alert("Chọn tài khoản trước.");
              return;
            }
            editAccount(a, reload);
          });
      Button employees = new Button("Danh sách nhân viên");
      employees.getStyleClass().add("secondary-button");
      employees.setVisible(user.hasPermission("employees.manage"));
      employees.setManaged(user.hasPermission("employees.manage"));
      employees.setOnAction(e -> showCatalog("employees"));
      p.getChildren().addAll(new HBox(10, add, edit, employees), t);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void editAccount(AccountService.Account account, Runnable reload) {
    try {
      boolean create = account == null;
      Dialog<ButtonType> d = new Dialog<>();
      d.setTitle(create ? "Tạo tài khoản" : "Sửa tài khoản");
      ButtonType save = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
      d.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
      TextField username = new TextField(create ? "" : account.username()),
          fullName = new TextField(create ? "" : account.fullName());
      PasswordField password = new PasswordField();
      password.setPromptText(create ? "Ít nhất 8 ký tự" : "Để trống nếu không đổi");
      ComboBox<String> role =
          new ComboBox<>(FXCollections.observableArrayList("ADMIN", "MANAGER", "STAFF"));
      role.setValue(create ? "STAFF" : account.role());
      ComboBox<String> employee = new ComboBox<>();
      employee.getItems().add("Không gắn hồ sơ nhân viên");
      for (AccountService.Employee e : accounts.employees(user))
        employee.getItems().add(e.id() + " · " + e.name());
      if (!create && account.employeeId() != null)
        employee.getItems().stream()
            .filter(x -> x.startsWith(account.employeeId() + " ·"))
            .findFirst()
            .ifPresent(employee::setValue);
      else employee.getSelectionModel().selectFirst();
      CheckBox active = new CheckBox("Tài khoản hoạt động");
      active.setSelected(create || account.active());
      if (!create && account.id() == user.id()) active.setDisable(true);
      GridPane g = new GridPane();
      g.setHgap(12);
      g.setVgap(10);
      g.addRow(0, new Label("Tên đăng nhập"), username);
      g.addRow(1, new Label("Họ tên"), fullName);
      g.addRow(2, new Label("Mật khẩu"), password);
      g.addRow(3, new Label("Vai trò"), role);
      g.addRow(4, new Label("Nhân viên"), employee);
      g.add(active, 1, 5);
      d.getDialogPane().setContent(g);
      d.showAndWait()
          .filter(x -> x == save)
          .ifPresent(
              x -> {
                try {
                  Long employeeId =
                      employee.getSelectionModel().getSelectedIndex() <= 0
                          ? null
                          : Long.parseLong(employee.getValue().split(" ·")[0]);
                  accounts.save(
                      user,
                      create ? 0 : account.id(),
                      username.getText(),
                      fullName.getText(),
                      password.getText(),
                      role.getValue(),
                      employeeId,
                      active.isSelected());
                  reload.run();
                  alert("Đã lưu tài khoản.");
                } catch (Exception ex) {
                  alert(ex.getMessage());
                }
              });

    } catch (Exception e) {
      alert(e.getMessage());
    }
  }

  private void showOpenOrders() {

    try {

      VBox p =
          page(
              "BÁN HÀNG",
              "Đơn đang mở",
              "Đơn đã thanh toán vẫn được giữ ở đây đến khi khách rời đi và nhân viên hoàn tất đơn.");

      TableView<OpenOrderService.OpenOrder> table = new TableView<>();

      String[] headings = {"ID", "Mã đơn", "Bàn", "Khách hàng", "Tổng thanh toán", "Tạo lúc"};

      for (int i = 0; i < headings.length; i++) {
        int col = i;
        TableColumn<OpenOrderService.OpenOrder, String> c = new TableColumn<>(headings[i]);
        c.setCellValueFactory(
            x -> {
              OpenOrderService.OpenOrder o = x.getValue();
              return new ReadOnlyObjectWrapper<>(
                  switch (col) {
                    case 0 -> String.valueOf(o.id());
                    case 1 -> o.code();
                    case 2 -> o.table();
                    case 3 -> o.customer();
                    case 4 -> money(o.total());
                    default -> String.valueOf(o.createdAt());
                  });
            });
        table.getColumns().add(c);
      }

      TableColumn<OpenOrderService.OpenOrder, String> paymentStatus =
          new TableColumn<>("Trạng thái");

      paymentStatus.setCellValueFactory(
          x -> new ReadOnlyObjectWrapper<>(x.getValue().paymentStatus()));

      paymentStatus.setCellFactory(
          col ->
              new TableCell<>() {
                private final Label pill = new Label();

                @Override
                protected void updateItem(String value, boolean empty) {
                  super.updateItem(value, empty);
                  pill.getStyleClass().removeAll("status-pill", "status-green", "status-red");
                  if (empty || value == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                  }
                  boolean paid = "PAID".equals(value);
                  pill.setText(paid ? "Đã thanh toán" : "Chưa thanh toán");
                  pill.getStyleClass().addAll("status-pill", paid ? "status-green" : "status-red");
                  setGraphic(pill);
                  setText(null);
                }
              });

      table.getColumns().add(paymentStatus);
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

      Runnable reload =
          () -> {
            try {
              table.setItems(FXCollections.observableArrayList(openOrders.list(user)));

            } catch (Exception e) {
              showError(e);
            }
          };
      reload.run();

      Button pay = new Button("Thanh toán");
      pay.getStyleClass().add("primary-button");

      Button complete = new Button("Hoàn tất đơn");
      complete.getStyleClass().add("secondary-button");

      Button move = new Button("Chuyển bàn");
      move.getStyleClass().add("secondary-button");

      Button merge = new Button("Gộp đơn");
      merge.getStyleClass().add("secondary-button");

      Button cancel = new Button("Hủy đơn");
      cancel.getStyleClass().add("secondary-button");
      cancel.setVisible(user.hasPermission("orders.cancel"));
      cancel.setManaged(user.hasPermission("orders.cancel"));

      Button history = new Button("Lịch sử hóa đơn");
      history.getStyleClass().add("secondary-button");
      history.setVisible(user.hasPermission("invoices.view"));
      history.setManaged(user.hasPermission("invoices.view"));
      history.setOnAction(e -> showCatalog("invoices"));

      table
          .getSelectionModel()
          .selectedItemProperty()
          .addListener(
              (obs, old, order) -> {
                boolean selected = order != null;
                boolean paid = selected && "PAID".equals(order.paymentStatus());
                pay.setDisable(!selected || paid || !user.hasPermission("pos.use"));
                complete.setDisable(!paid);
                move.setDisable(!selected || paid || !user.hasPermission("orders.transfer"));
                merge.setDisable(!selected || paid || !user.hasPermission("orders.transfer"));
                cancel.setDisable(!selected || paid || !user.hasPermission("orders.cancel"));
              });

      pay.setDisable(!user.hasPermission("pos.use"));
      move.setDisable(!user.hasPermission("orders.transfer"));
      merge.setDisable(!user.hasPermission("orders.transfer"));
      complete.setDisable(true);

      pay.setOnAction(
          e -> {
            OpenOrderService.OpenOrder order = table.getSelectionModel().getSelectedItem();
            if (order == null) return;
            ChoiceDialog<String> d =
                new ChoiceDialog<>("Tiền mặt", List.of("Tiền mặt", "Chuyển khoản"));
            d.setHeaderText("Chọn phương thức thanh toán cho " + order.code());
            d.showAndWait()
                .ifPresent(
                    v -> {
                      boolean transfer = v.equals("Chuyển khoản");
                      if (transfer
                          ? !showTransferQr(order.total(), order.code())
                          : !confirm("Xác nhận thanh toán " + money(order.total()) + "?")) return;
                      try {
                        openOrders.pay(user, order.id(), transfer ? "TRANSFER" : "CASH");
                        reload.run();
                        alert(
                            "Đã thanh toán đơn "
                                + order.code()
                                + ". Đơn vẫn mở cho đến khi khách rời đi.");
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          });

      complete.setOnAction(
          e -> {
            OpenOrderService.OpenOrder order = table.getSelectionModel().getSelectedItem();
            if (order == null) return;
            if (!confirm("Xác nhận khách đã rời bàn và hoàn tất đơn " + order.code() + "?")) return;
            try {
              openOrders.complete(user, order.id());
              reload.run();
              alert("Đã hoàn tất đơn " + order.code() + ".");
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      move.setOnAction(
          e -> {
            OpenOrderService.OpenOrder order = table.getSelectionModel().getSelectedItem();
            if (order == null) return;
            try {
              List<String> choices =
                  catalog.list(user, "tables").stream()
                      .filter(r -> "FREE".equals(String.valueOf(r.get(3))))
                      .map(r -> r.get(0) + " · " + r.get(1))
                      .toList();
              if (choices.isEmpty()) {
                alert("Không có bàn trống.");
                return;
              }
              ChoiceDialog<String> d = new ChoiceDialog<>(choices.get(0), choices);
              d.setHeaderText("Chuyển đơn " + order.code() + " đến bàn");
              d.showAndWait()
                  .ifPresent(
                      v -> {
                        try {
                          openOrders.transfer(user, order.id(), Long.parseLong(v.split(" ·")[0]));
                          reload.run();
                        } catch (Exception ex) {
                          alert(ex.getMessage());
                        }
                      });
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      merge.setOnAction(
          e -> {
            OpenOrderService.OpenOrder source = table.getSelectionModel().getSelectedItem();
            if (source == null) return;
            List<String> choices =
                table.getItems().stream()
                    .filter(o -> o.id() != source.id() && "UNPAID".equals(o.paymentStatus()))
                    .map(o -> o.id() + " · " + o.code() + " · " + o.table())
                    .toList();
            if (choices.isEmpty()) {
              alert("Cần một đơn chưa thanh toán khác để gộp.");
              return;
            }
            ChoiceDialog<String> d = new ChoiceDialog<>(choices.get(0), choices);
            d.setHeaderText("Gộp đơn đã chọn vào đơn đích");
            d.showAndWait()
                .ifPresent(
                    v -> {
                      try {
                        openOrders.merge(user, source.id(), Long.parseLong(v.split(" ·")[0]));
                        reload.run();
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          });

      cancel.setOnAction(
          e -> {
            OpenOrderService.OpenOrder order = table.getSelectionModel().getSelectedItem();
            if (order == null) return;
            TextInputDialog reason = new TextInputDialog();
            reason.setHeaderText("Lý do hủy đơn " + order.code());
            reason
                .showAndWait()
                .ifPresent(
                    v -> {
                      try {
                        openOrders.cancel(user, order.id(), v);
                        reload.run();
                        alert("Đã hủy đơn chờ.");
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          });

      p.getChildren().addAll(new HBox(10, pay, complete, move, merge, cancel, history), table);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void showRecipes() {
    try {
      VBox p =
          page(
              "KHO NGUYÊN LIỆU",
              "Định mức món",
              "Khai báo lượng nguyên liệu tiêu hao cho từng món để POS trừ kho chính xác.");
      ComboBox<String> product = new ComboBox<>();
      for (Product x : menu.find(user, "")) product.getItems().add(x.id() + " · " + x.name());
      ComboBox<String> ingredient = new ComboBox<>();
      for (List<Object> x : catalog.list(user, "ingredients"))
        ingredient.getItems().add(x.get(0) + " · " + x.get(1) + " (" + x.get(2) + ")");
      if (!product.getItems().isEmpty()) product.getSelectionModel().selectFirst();
      if (!ingredient.getItems().isEmpty()) ingredient.getSelectionModel().selectFirst();
      TableView<List<Object>> table = new TableView<>();
      String[] labels = {"ID nguyên liệu", "Tên nguyên liệu", "Đơn vị", "Lượng / món"};
      for (int i = 0; i < labels.length; i++) {
        int col = i;
        TableColumn<List<Object>, Object> c = new TableColumn<>(labels[i]);
        c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().get(col)));
        table.getColumns().add(c);
      }
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      Runnable reload =
          () -> {
            try {
              if (product.getValue() == null) table.getItems().clear();
              else
                table.setItems(
                    FXCollections.observableArrayList(
                        recipes.list(user, Long.parseLong(product.getValue().split(" ·")[0]))));

            } catch (Exception e) {
              showError(e);
            }
          };
      product.setOnAction(e -> reload.run());
      Button add = new Button("＋ Thêm / cập nhật định mức");
      add.getStyleClass().add("primary-button");
      add.setOnAction(
          e -> {
            try {
              if (product.getValue() == null || ingredient.getValue() == null)
                throw new IllegalArgumentException("Chọn món và nguyên liệu.");
              TextInputDialog q = new TextInputDialog("1");
              q.setHeaderText("Lượng nguyên liệu dùng cho một món");
              q.showAndWait()
                  .ifPresent(
                      v -> {
                        try {
                          recipes.save(
                              user,
                              Long.parseLong(product.getValue().split(" ·")[0]),
                              Long.parseLong(ingredient.getValue().split(" ·")[0]),
                              new BigDecimal(v));
                          reload.run();
                        } catch (Exception ex) {
                          alert(ex.getMessage());
                        }
                      });
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });
      Button remove = new Button("Xóa định mức");
      remove.setOnAction(
          e -> {
            List<Object> row = table.getSelectionModel().getSelectedItem();
            if (row == null) {
              alert("Chọn định mức cần xóa.");
              return;
            }
            try {
              recipes.delete(
                  user,
                  Long.parseLong(product.getValue().split(" ·")[0]),
                  ((Number) row.get(0)).longValue());
              reload.run();
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });
      reload.run();
      p.getChildren().addAll(new HBox(10, product, ingredient, add, remove), table);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void showPurchases() {
    try {

      VBox p =
          page(
              "KHO HÀNG",
              "Nhập hàng",
              "Lập phiếu nhập từ nhà cung cấp; tồn kho và giá vốn được cập nhật trong cùng giao dịch.");

      ComboBox<String> supplier = new ComboBox<>();
      supplier.setPromptText("Chọn nhà cung cấp");
      for (PurchaseService.Choice x : purchases.suppliers(user))
        supplier.getItems().add(x.id() + " · " + x.name());
      if (!supplier.getItems().isEmpty()) supplier.getSelectionModel().selectFirst();

      ComboBox<String> ingredient = new ComboBox<>();
      ingredient.setPromptText("Chọn nguyên liệu");
      for (PurchaseService.Choice x : purchases.ingredients(user))
        ingredient.getItems().add(x.id() + " · " + x.name());
      if (!ingredient.getItems().isEmpty()) ingredient.getSelectionModel().selectFirst();

      TextField quantity = new TextField();
      quantity.setPromptText("Số lượng");
      TextField cost = new TextField();
      cost.setPromptText("Giá nhập / đơn vị");
      ObservableList<PurchaseDraft> lines = FXCollections.observableArrayList();

      TableView<PurchaseDraft> draft = new TableView<>(lines);
      draft.getStyleClass().add("data-table");
      TableColumn<PurchaseDraft, String> nm = new TableColumn<>("Nguyên liệu");
      nm.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().ingredient()));
      TableColumn<PurchaseDraft, String> qty = new TableColumn<>("Số lượng");
      qty.setCellValueFactory(
          x -> new ReadOnlyObjectWrapper<>(x.getValue().quantity().toPlainString()));
      TableColumn<PurchaseDraft, String> unit = new TableColumn<>("Giá nhập");
      unit.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(money(x.getValue().unitCost())));
      TableColumn<PurchaseDraft, String> sum = new TableColumn<>("Thành tiền");
      sum.setCellValueFactory(
          x ->
              new ReadOnlyObjectWrapper<>(
                  money(x.getValue().quantity().multiply(x.getValue().unitCost()))));
      draft.getColumns().addAll(nm, qty, unit, sum);
      draft.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      draft.setPrefHeight(210);

      Button addLine = new Button("Thêm nguyên liệu");
      addLine.getStyleClass().add("secondary-button");
      addLine.setOnAction(
          e -> {
            try {
              if (ingredient.getValue() == null)
                throw new IllegalArgumentException("Chọn nguyên liệu.");
              long id = Long.parseLong(ingredient.getValue().split(" ·")[0]);
              if (lines.stream().anyMatch(x -> x.ingredientId() == id))
                throw new IllegalArgumentException("Nguyên liệu đã có trong phiếu.");
              lines.add(
                  new PurchaseDraft(
                      id,
                      ingredient.getValue().substring(ingredient.getValue().indexOf(" ·") + 2),
                      new BigDecimal(quantity.getText()),
                      new BigDecimal(cost.getText())));
              quantity.clear();
              cost.clear();
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      Button remove = new Button("Bỏ dòng đang chọn");
      remove.setOnAction(e -> lines.remove(draft.getSelectionModel().getSelectedItem()));
      TableView<List<Object>> history = new TableView<>();
      String[] labels = {
        "Mã phiếu", "Nhà cung cấp", "Nhân viên", "Trạng thái", "Ngày nhập", "Tổng giá trị"
      };
      for (int i = 0; i < labels.length; i++) {
        int col = i;
        TableColumn<List<Object>, Object> c = new TableColumn<>(labels[i]);
        c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().get(col)));
        history.getColumns().add(c);
      }
      history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

      Button receive = new Button("Ghi nhận nhập kho");
      receive.getStyleClass().add("primary-button");
      receive.setOnAction(
          e -> {
            try {
              if (supplier.getValue() == null)
                throw new IllegalArgumentException("Chọn nhà cung cấp.");
              List<PurchaseService.Line> submitted =
                  lines.stream()
                      .map(
                          x ->
                              new PurchaseService.Line(
                                  x.ingredientId(), x.quantity(), x.unitCost()))
                      .toList();
              long id =
                  purchases.receive(
                      user, Long.parseLong(supplier.getValue().split(" ·")[0]), submitted);
              lines.clear();
              loadPurchaseHistory(history);
              alert("Đã ghi nhận phiếu nhập #" + id + ".");
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      Button manageSuppliers = new Button("Quản lý nhà cung cấp");
      manageSuppliers.getStyleClass().add("secondary-button");
      manageSuppliers.setOnAction(e -> showCatalog("suppliers"));
      VBox form = panel("Chi tiết phiếu nhập");
      form.getChildren()
          .addAll(
              new HBox(10, supplier, manageSuppliers),
              new HBox(10, ingredient, quantity, cost, addLine),
              draft,
              new HBox(10, remove, receive));
      VBox h = panel("Lịch sử phiếu nhập");
      h.getChildren().add(history);
      loadPurchaseHistory(history);
      p.getChildren().addAll(form, h);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void loadPurchaseHistory(TableView<List<Object>> table) {
    try {
      table.setItems(FXCollections.observableArrayList(purchases.history(user)));

    } catch (Exception e) {
      alert(e.getMessage());
    }
  }

  private BigDecimal readTaxRate() {
    try {
      return settings.taxRate(user);

    } catch (Exception e) {
      alert("Không đọc được cài đặt thuế: " + e.getMessage());
      return BigDecimal.ZERO;
    }
  }

  private void showRestaurants() {

    try {

      VBox p =
          page(
              "SALESPRO PLATFORM",
              "Nhà hàng",
              "Theo dõi và quản lý các đơn vị kinh doanh đã đăng ký SalesPro.");

      VBox totalCard = stat("Tổng nhà hàng", "—", "store", "blue");

      VBox activeCard = stat("Đang hoạt động", "—", "people", "green");

      VBox lockedCard = stat("Đã khóa", "—", "settings", "orange");

      VBox newCard = stat("Mới trong tháng", "—", "chart", "purple");

      HBox cards = new HBox(14, totalCard, activeCard, lockedCard, newCard);

      TextField search = new TextField();
      search.setPromptText("Tìm mã, tên, điện thoại hoặc địa chỉ...");
      search.setPrefWidth(310);

      ComboBox<String> typeFilter =
          new ComboBox<>(
              FXCollections.observableArrayList(
                  "Tất cả loại hình",
                  "Nhà hàng",
                  "Quán cà phê",
                  "Thức ăn nhanh",
                  "Tiệm bánh",
                  "Xe bán đồ ăn",
                  "Khác"));
      typeFilter.getSelectionModel().selectFirst();

      ComboBox<String> statusFilter =
          new ComboBox<>(
              FXCollections.observableArrayList("Tất cả trạng thái", "Đang hoạt động", "Đã khóa"));
      statusFilter.getSelectionModel().selectFirst();

      Button add = new Button("＋ Thêm nhà hàng");
      add.getStyleClass().add("primary-button");

      Button edit = new Button("Chỉnh sửa");
      edit.getStyleClass().add("secondary-button");
      edit.setDisable(true);

      Button toggle = new Button("Khóa nhà hàng");
      toggle.getStyleClass().add("secondary-button");
      toggle.setDisable(true);

      HBox filters =
          new HBox(10, search, typeFilter, statusFilter, new Region(), add, edit, toggle);
      filters.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
      HBox.setHgrow(filters.getChildren().get(3), Priority.ALWAYS);

      TableView<RestaurantService.Restaurant> table = new TableView<>();
      table.getStyleClass().add("data-table");
      table.setPlaceholder(new Label("Chưa có nhà hàng phù hợp với bộ lọc."));

      String[] headers = {
        "Mã nhà hàng", "Tên nhà hàng", "Loại hình", "Điện thoại", "Địa chỉ", "Trạng thái"
      };

      for (int i = 0; i < headers.length; i++) {
        int col = i;
        TableColumn<RestaurantService.Restaurant, String> c = new TableColumn<>(headers[i]);
        c.setCellValueFactory(
            x -> {
              RestaurantService.Restaurant r = x.getValue();
              String value =
                  switch (col) {
                    case 0 -> r.code();
                    case 1 -> r.name();
                    case 2 ->
                        switch (r.businessType()) {
                          case "CAFE" -> "Quán cà phê";
                          case "FAST_FOOD" -> "Thức ăn nhanh";
                          case "BAKERY" -> "Tiệm bánh";
                          case "FOOD_TRUCK" -> "Xe bán đồ ăn";
                          case "OTHER" -> "Khác";
                          default -> "Nhà hàng";
                        };
                    case 3 -> Objects.toString(r.phone(), "—");
                    case 4 -> Objects.toString(r.address(), "—");
                    default -> r.active() ? "Đang hoạt động" : "Đã khóa";
                  };
              return new ReadOnlyObjectWrapper<>(value);
            });
        if (col == 5)
          c.setCellFactory(
              column ->
                  new TableCell<>() {
                    private final Label pill = new Label();

                    @Override
                    protected void updateItem(String value, boolean empty) {
                      super.updateItem(value, empty);
                      pill.getStyleClass().removeAll("status-pill", "status-green", "status-red");
                      if (empty || value == null) {
                        setGraphic(null);
                        setText(null);
                        return;
                      }
                      pill.setText(value);
                      pill.getStyleClass()
                          .addAll(
                              "status-pill",
                              "Đang hoạt động".equals(value) ? "status-green" : "status-red");
                      setGraphic(pill);
                      setText(null);
                    }
                  });
        table.getColumns().add(c);
      }

      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      VBox.setVgrow(table, Priority.ALWAYS);

      javafx.collections.ObservableList<RestaurantService.Restaurant> all =
          FXCollections.observableArrayList();

      Runnable applyFilters =
          () -> {
            String query =
                search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
            String selectedType = typeFilter.getValue();
            String selectedStatus = statusFilter.getValue();
            String typeCode =
                switch (Objects.toString(selectedType, "")) {
                  case "Nhà hàng" -> "RESTAURANT";
                  case "Quán cà phê" -> "CAFE";
                  case "Thức ăn nhanh" -> "FAST_FOOD";
                  case "Tiệm bánh" -> "BAKERY";
                  case "Xe bán đồ ăn" -> "FOOD_TRUCK";
                  case "Khác" -> "OTHER";
                  default -> null;
                };
            table.setItems(
                FXCollections.observableArrayList(
                    all.stream()
                        .filter(
                            r ->
                                query.isEmpty()
                                    || (r.code()
                                            + " "
                                            + r.name()
                                            + " "
                                            + Objects.toString(r.phone(), "")
                                            + " "
                                            + Objects.toString(r.address(), ""))
                                        .toLowerCase(Locale.ROOT)
                                        .contains(query))
                        .filter(r -> typeCode == null || typeCode.equals(r.businessType()))
                        .filter(
                            r ->
                                "Đang hoạt động".equals(selectedStatus)
                                    ? r.active()
                                    : "Đã khóa".equals(selectedStatus) ? !r.active() : true)
                        .toList()));
          };

      Runnable reload =
          () -> {
            try {
              all.setAll(restaurantService.list(user));
              RestaurantService.PlatformSummary summary = restaurantService.summary(user);
              ((Label) totalCard.getChildren().get(1)).setText(String.valueOf(summary.total()));
              ((Label) activeCard.getChildren().get(1)).setText(String.valueOf(summary.active()));
              ((Label) lockedCard.getChildren().get(1)).setText(String.valueOf(summary.locked()));
              ((Label) newCard.getChildren().get(1))
                  .setText(String.valueOf(summary.newThisMonth()));
              applyFilters.run();

            } catch (Exception ex) {
              showError(ex);
            }
          };

      add.setOnAction(e -> editRestaurant(null, reload));

      table
          .getSelectionModel()
          .selectedItemProperty()
          .addListener(
              (obs, old, selected) -> {
                edit.setDisable(selected == null);
                toggle.setDisable(selected == null || "SALESPRO-DEFAULT".equals(selected.code()));
                if (selected != null)
                  toggle.setText(selected.active() ? "Khóa nhà hàng" : "Mở lại nhà hàng");
              });

      edit.setOnAction(
          e -> {
            RestaurantService.Restaurant selected = table.getSelectionModel().getSelectedItem();
            if (selected != null) editRestaurant(selected, reload);
          });

      toggle.setOnAction(
          e -> {
            RestaurantService.Restaurant selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            boolean active = !selected.active();
            String action = active ? "mở lại" : "khóa";
            if (!confirm("Xác nhận " + action + " nhà hàng " + selected.name() + "?")) return;
            try {
              restaurantService.setActive(user, selected.id(), active);
              reload.run();
              alert(
                  active
                      ? "Đã mở lại nhà hàng."
                      : "Đã khóa nhà hàng. Tài khoản thuộc nhà hàng này không thể đăng nhập.");
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      search.textProperty().addListener((obs, old, value) -> applyFilters.run());
      typeFilter.setOnAction(e -> applyFilters.run());
      statusFilter.setOnAction(e -> applyFilters.run());

      table.setRowFactory(
          tv -> {
            TableRow<RestaurantService.Restaurant> row = new TableRow<>();
            row.setOnMouseClicked(
                e -> {
                  if (e.getClickCount() == 2 && !row.isEmpty())
                    editRestaurant(row.getItem(), reload);
                });
            return row;
          });

      reload.run();
      p.getChildren().addAll(cards, filters, table);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void editRestaurant(RestaurantService.Restaurant old, Runnable reload) {

    Dialog<ButtonType> d = new Dialog<>();
    d.setTitle(old == null ? "Thêm nhà hàng và Admin" : "Chỉnh sửa nhà hàng");
    ButtonType save = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
    d.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

    TextField code = new TextField(old == null ? "" : old.code()),
        name = new TextField(old == null ? "" : old.name()),
        phone = new TextField(old == null ? "" : Objects.toString(old.phone(), "")),
        address = new TextField(old == null ? "" : Objects.toString(old.address(), ""));

    ComboBox<String> type =
        new ComboBox<>(
            FXCollections.observableArrayList(
                "RESTAURANT", "CAFE", "FAST_FOOD", "BAKERY", "FOOD_TRUCK", "OTHER"));
    type.setValue(old == null ? "RESTAURANT" : old.businessType());
    CheckBox active = new CheckBox("Đang hoạt động");
    active.setSelected(old == null || old.active());

    TextField adminUser = new TextField();
    PasswordField adminPassword = new PasswordField();
    TextField adminName = new TextField();
    GridPane g = new GridPane();
    g.setHgap(12);
    g.setVgap(10);
    g.addRow(0, new Label("Mã nhà hàng"), code);
    g.addRow(1, new Label("Tên"), name);
    g.addRow(2, new Label("Loại hình"), type);
    g.addRow(3, new Label("Điện thoại"), phone);
    g.addRow(4, new Label("Địa chỉ"), address);

    if (old == null) {
      adminUser.setPromptText("Tên đăng nhập mới");
      adminPassword.setPromptText("Tối thiểu 8 ký tự");
      adminName.setPromptText("Tên người quản trị nhà hàng");
      g.addRow(5, new Label("Admin đăng nhập"), adminUser);
      g.addRow(6, new Label("Mật khẩu"), adminPassword);
      g.addRow(7, new Label("Họ tên Admin"), adminName);
    }

    g.add(active, 1, 8);
    d.getDialogPane().setContent(g);
    d.getDialogPane().setPrefWidth(540);

    d.showAndWait()
        .filter(x -> x == save)
        .ifPresent(
            x -> {
              try {
                if (old == null) {
                  restaurantService.createWithAdmin(
                      user,
                      code.getText(),
                      name.getText(),
                      type.getValue(),
                      phone.getText(),
                      address.getText(),
                      adminUser.getText(),
                      adminPassword.getText(),
                      adminName.getText());
                  alert("Đã tạo nhà hàng và tài khoản Admin.");
                } else
                  restaurantService.save(
                      user,
                      old.id(),
                      code.getText(),
                      name.getText(),
                      type.getValue(),
                      phone.getText(),
                      address.getText(),
                      active.isSelected());
                reload.run();
              } catch (Exception ex) {
                alert(ex.getMessage());
              }
            });
  }

  private void showSettings() {

    try {

      VBox p =
          page(
              "H\u1ec6 TH\u1ed0NG",
              "C\u00e0i \u0111\u1eb7t nh\u00e0 h\u00e0ng",
              "Th\u00f4ng tin hi\u1ec3n th\u1ecb, thu\u1ebf, thanh to\u00e1n v\u00e0 n\u1ed9i dung h\u00f3a \u0111\u01a1n.");

      TextField name = new TextField(restaurantService.displayName(user));
      TextField phone = new TextField();
      TextField address = new TextField();

      TextField logo = new TextField(settings.setting(user, "logo_path"));
      TextField payments = new TextField(settings.setting(user, "payment_methods"));
      payments.setPromptText("CASH,TRANSFER");
      TextField footer = new TextField(settings.setting(user, "invoice_footer"));
      SettingsService.BankQrConfig bankConfig = settings.bankQrConfig(user);
      TextField bankId = new TextField(bankConfig.bankId());
      bankId.setPromptText("BIN ngân hàng gồm 6 số, ví dụ 970436");
      TextField bankAccount = new TextField(bankConfig.accountNumber());
      bankAccount.setPromptText("Số tài khoản nhận tiền");
      TextField bankName = new TextField(bankConfig.accountName());
      bankName.setPromptText("Tên chủ tài khoản, không dấu càng tốt");

      TextField tax = new TextField(settings.taxRate(user).stripTrailingZeros().toPlainString());

      SettingsService.RestaurantProfile profile = settings.restaurant(user);
      phone.setText(profile.phone() == null ? "" : profile.phone());
      address.setText(profile.address() == null ? "" : profile.address());

      VBox info = panel("Th\u00f4ng tin nh\u00e0 h\u00e0ng");
      info.getChildren()
          .addAll(
              formRow("T\u00ean", name),
              formRow("\u0110i\u1ec7n tho\u1ea1i", phone),
              formRow("\u0110\u1ecba ch\u1ec9", address));

      VBox receipt = panel("Logo v\u00e0 h\u00f3a \u0111\u01a1n");
      receipt
          .getChildren()
          .addAll(
              formRow("\u0110\u01b0\u1eddng d\u1eabn logo", logo),
              formRow("Ph\u01b0\u01a1ng th\u1ee9c thanh to\u00e1n", payments),
              formRow("Ch\u00e2n h\u00f3a \u0111\u01a1n", footer));

      VBox bank = panel("T\u00e0i kho\u1ea3n nh\u1eadn chuy\u1ec3n kho\u1ea3n / VietQR");
      bank.getChildren()
          .addAll(
              formRow("BIN / m\u00e3 NH", bankId),
              formRow("S\u1ed1 t\u00e0i kho\u1ea3n", bankAccount),
              formRow("Ch\u1ee7 t\u00e0i kho\u1ea3n", bankName));

      VBox taxCard = panel("Thu\u1ebf b\u00e1n h\u00e0ng");
      taxCard.getChildren().add(formRow("Thu\u1ebf su\u1ea5t (%)", tax));

      Button save = new Button("L\u01b0u c\u00e0i \u0111\u1eb7t");
      save.getStyleClass().add("primary-button");
      save.setOnAction(
          e -> {
            try {
              settings.updateRestaurant(user, name.getText(), phone.getText(), address.getText());
              settings.setSetting(user, "logo_path", logo.getText());
              settings.setSetting(user, "payment_methods", payments.getText());
              settings.setSetting(user, "invoice_footer", footer.getText());
              settings.setBankQrConfig(
                  user, bankId.getText(), bankAccount.getText(), bankName.getText());
              settings.setTaxRate(user, new BigDecimal(tax.getText()));
              alert("\u0110\u00e3 l\u01b0u c\u00e0i \u0111\u1eb7t nh\u00e0 h\u00e0ng.");
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      p.getChildren().addAll(info, receipt, bank, taxCard, formActions(save));
      if ("ADMIN".equals(user.role())) buildPermissionEditor(p);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void buildPermissionEditor(VBox page) {

    VBox card = panel("Quyền theo vai trò");
    ComboBox<String> role = new ComboBox<>(FXCollections.observableArrayList("MANAGER", "STAFF"));
    role.setValue("MANAGER");
    VBox rows = new VBox(12);
    Button save = new Button("Lưu quyền vai trò");
    save.getStyleClass().add("primary-button");
    Map<String, CheckBox> boxes = new LinkedHashMap<>();

    Runnable load =
        () -> {
          try {
            rows.getChildren().clear();
            boxes.clear();
            Map<String, VBox> groups = new LinkedHashMap<>();
            for (PermissionService.Grant grant :
                permissionService.listForRole(user, role.getValue())) {
              VBox group =
                  groups.computeIfAbsent(
                      grant.module(),
                      module -> {
                        VBox section = new VBox(6);
                        Label heading = new Label(module);
                        heading.getStyleClass().add("panel-title");
                        section.getChildren().add(heading);
                        rows.getChildren().add(section);
                        return section;
                      });
              CheckBox check = new CheckBox(grant.name());
              check.setSelected(grant.granted());
              boxes.put(grant.code(), check);
              group.getChildren().add(check);
            }

          } catch (Exception ex) {
            alert(ex.getMessage());
          }
        };

    role.setOnAction(e -> load.run());
    save.setOnAction(
        e -> {
          try {
            Set<String> selected = new LinkedHashSet<>();
            boxes.forEach(
                (code, check) -> {
                  if (check.isSelected()) selected.add(code);
                });
            permissionService.save(user, role.getValue(), selected);
            alert("Đã lưu quyền. Tài khoản cần đăng nhập lại để nhận quyền mới.");
          } catch (Exception ex) {
            alert(ex.getMessage());
          }
        });
    load.run();
    card.getChildren().addAll(new HBox(10, new Label("Vai trò"), role), rows, save);
    page.getChildren().add(card);
  }

  private void showKitchen() {

    try {

      VBox p =
          page(
              "V\u1eacN H\u00c0NH",
              "Theo d\u00f5i ch\u1ebf bi\u1ebfn",
              "C\u1eadp nh\u1eadt tr\u1ea1ng th\u00e1i m\u00f3n trong c\u00e1c order \u0111ang m\u1edf.");

      TableView<KitchenService.Ticket> table = new TableView<>();

      String[] headings = {
        "M\u00e3 \u0111\u01a1n",
        "B\u00e0n",
        "M\u00f3n",
        "SL",
        "Ghi ch\u00fa",
        "Tr\u1ea1ng th\u00e1i"
      };

      for (int i = 0; i < headings.length; i++) {
        final int col = i;
        TableColumn<KitchenService.Ticket, String> c = new TableColumn<>(headings[i]);
        c.setCellValueFactory(
            x -> {
              KitchenService.Ticket t = x.getValue();
              String value =
                  switch (col) {
                    case 0 -> t.orderCode();
                    case 1 -> t.table();
                    case 2 -> t.product();
                    case 3 -> String.valueOf(t.quantity());
                    case 4 -> t.note() == null ? "" : t.note();
                    default -> kitchenStatusText(t.status());
                  };
              return new ReadOnlyObjectWrapper<>(value);
            });
        table.getColumns().add(c);
      }

      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

      Runnable reload =
          () -> {
            try {
              table.setItems(FXCollections.observableArrayList(kitchen.activeTickets(user)));

            } catch (Exception ex) {
              showError(ex);
            }
          };

      ComboBox<String> status =
          new ComboBox<>(
              FXCollections.observableArrayList(
                  "Ch\u1edd ch\u1ebf bi\u1ebfn",
                  "\u0110ang ch\u1ebf bi\u1ebfn",
                  "Ho\u00e0n th\u00e0nh",
                  "\u0110\u00e3 ph\u1ee5c v\u1ee5"));

      status.getSelectionModel().selectFirst();

      table
          .getSelectionModel()
          .selectedItemProperty()
          .addListener(
              (o, oldValue, t) -> {
                if (t != null) status.setValue(kitchenStatusText(t.status()));
              });

      Button save = new Button("L\u01b0u tr\u1ea1ng th\u00e1i");
      save.getStyleClass().add("primary-button");

      Button refresh = new Button("T\u1ea3i l\u1ea1i");
      refresh.getStyleClass().add("secondary-button");

      save.setOnAction(
          e -> {
            KitchenService.Ticket t = table.getSelectionModel().getSelectedItem();
            if (t == null) {
              alert("Ch\u1ecdn m\u00f3n c\u1ea7n c\u1eadp nh\u1eadt.");
              return;
            }
            try {
              kitchen.updateStatus(user, t.detailId(), kitchenStatusCode(status.getValue()));
              reload.run();
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      refresh.setOnAction(e -> reload.run());
      reload.run();

      p.getChildren()
          .addAll(
              new HBox(10, new Label("Tr\u1ea1ng th\u00e1i m\u1edbi"), status, save, refresh),
              table);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private String kitchenStatusText(String status) {
    return switch (status) {
      case "PREPARING" -> "\u0110ang ch\u1ebf bi\u1ebfn";
      case "READY" -> "Ho\u00e0n th\u00e0nh";
      case "SERVED" -> "\u0110\u00e3 ph\u1ee5c v\u1ee5";
      default -> "Ch\u1edd ch\u1ebf bi\u1ebfn";
    };
  }

  private String kitchenStatusCode(String text) {
    return switch (text) {
      case "\u0110ang ch\u1ebf bi\u1ebfn" -> "PREPARING";
      case "Ho\u00e0n th\u00e0nh" -> "READY";
      case "\u0110\u00e3 ph\u1ee5c v\u1ee5" -> "SERVED";
      default -> "WAITING";
    };
  }

  private void startShiftFromUi(Runnable afterSave) {
    TextInputDialog dialog = new TextInputDialog("0");
    dialog.setTitle("Bắt đầu ca làm việc");
    dialog.setHeaderText("Nhập số tiền thực tế trong két đầu ca");
    dialog.setContentText("Tiền đầu ca (₫):");
    dialog
        .showAndWait()
        .ifPresent(
            value -> {
              try {
                BigDecimal amount = new BigDecimal(value.trim());
                shifts.start(user, amount);
                afterSave.run();
              } catch (Exception ex) {
                alert("Không bắt đầu được ca: " + ex.getMessage());
              }
            });
  }

  private void endShiftFromUi(Runnable afterSave) {
    Dialog<ButtonType> dialog = new Dialog<>();
    dialog.setTitle("Kết thúc ca làm việc");
    ButtonType save = new ButtonType("Lưu và kết ca", ButtonBar.ButtonData.OK_DONE);
    dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
    TextField closingCash = new TextField("0");
    closingCash.setPromptText("Số tiền thực tế trong két");
    TextArea note = new TextArea();
    note.setPromptText("Ghi chú bàn giao ca (không bắt buộc)");
    note.setPrefRowCount(3);
    GridPane form = new GridPane();
    form.setHgap(10);
    form.setVgap(10);
    form.addRow(0, new Label("Tiền cuối ca (₫)"), closingCash);
    form.add(new Label("Ghi chú bàn giao"), 0, 1);
    form.add(note, 1, 1);
    dialog.getDialogPane().setContent(form);
    dialog
        .showAndWait()
        .filter(save::equals)
        .ifPresent(
            choice -> {
              try {
                shifts.end(user, new BigDecimal(closingCash.getText().trim()), note.getText());
                afterSave.run();
              } catch (Exception ex) {
                alert("Không kết thúc được ca: " + ex.getMessage());
              }
            });
  }

  private void showShift() {

    try {

      boolean admin = "ADMIN".equals(user.role());
      boolean staff = "STAFF".equals(user.role());
      boolean open = !(admin || staff) && shifts.isOpen(user);
      VBox p =
          page(
              "NH\u00c2N S\u1ef0",
              "Ca l\u00e0m vi\u1ec7c",
              admin
                  ? "Ph\u00e2n c\u00f4ng l\u1ecbch l\u00e0m vi\u1ec7c cho nh\u00e2n vi\u00ean."
                  : staff
                      ? "L\u1ecbch ca l\u00e0m vi\u1ec7c \u0111\u01b0\u1ee3c ph\u00e2n cho b\u1ea1n."
                      : open
                          ? "Ca l\u00e0m \u0111ang m\u1edf."
                          : "Ch\u01b0a c\u00f3 ca l\u00e0m \u0111ang m\u1edf.");

      if (!admin && !staff) {

        Label state = new Label(open ? "\u25cf  \u0110ANG TRONG CA" : "\u25cb  NGO\u00c0I CA");
        state.getStyleClass().add(open ? "green" : "muted");

        Button toggle = new Button(open ? "K\u1ebft th\u00fac ca" : "B\u1eaft \u0111\u1ea7u ca");
        toggle.getStyleClass().add("primary-button");

        toggle.setOnAction(
            e -> {
              if (open) endShiftFromUi(this::showShift);
              else startShiftFromUi(this::showShift);
            });

        VBox current = panel("Ca hi\u1ec7n t\u1ea1i");
        current
            .getChildren()
            .addAll(
                state,
                rowLabel(
                    "$",
                    open
                        ? "Nh\u1eadp ti\u1ec1n cu\u1ed1i ca khi k\u1ebft th\u00fac."
                        : "Ghi nh\u1eadn ti\u1ec1n \u0111\u1ea7u ca khi b\u1eaft \u0111\u1ea7u."),
                toggle);
        p.getChildren().add(current);
      }

      List<ShiftService.ScheduledShift> scheduled = shifts.schedule(user);

      TableView<ShiftService.ScheduledShift> table = new TableView<>();

      String[] names = {
        "Nh\u00e2n vi\u00ean",
        "B\u1eaft \u0111\u1ea7u",
        "K\u1ebft th\u00fac",
        "Tr\u1ea1ng th\u00e1i"
      };

      for (int i = 0; i < names.length; i++) {
        final int col = i;
        TableColumn<ShiftService.ScheduledShift, String> c = new TableColumn<>(names[i]);
        c.setCellValueFactory(
            x -> {
              ShiftService.ScheduledShift v = x.getValue();
              return new ReadOnlyObjectWrapper<>(
                  switch (col) {
                    case 0 -> v.employee();
                    case 1 -> v.startsAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
                    case 2 -> v.endsAt().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
                    default -> v.status();
                  });
            });
        table.getColumns().add(c);
      }
      table.setItems(FXCollections.observableArrayList(scheduled));
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);

      if (!"STAFF".equals(user.role()))
        table.setRowFactory(
            tv -> {
              TableRow<ShiftService.ScheduledShift> row = new TableRow<>();
              ContextMenu cm = new ContextMenu();
              MenuItem edit = new MenuItem("S\u1eeda l\u1ecbch");
              edit.setOnAction(e -> editScheduledShift(row.getItem()));
              MenuItem cancel = new MenuItem("H\u1ee7y l\u1ecbch");
              cancel.setOnAction(
                  e -> {
                    if (confirm(
                        "H\u1ee7y ca \u0111\u00e3 ph\u00e2n cho nh\u00e2n vi\u00ean n\u00e0y?"))
                      try {
                        shifts.cancelSchedule(user, row.getItem().id());
                        showShift();
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                  });
              cm.getItems().addAll(edit, cancel);
              row.contextMenuProperty()
                  .bind(
                      javafx.beans.binding.Bindings.when(row.emptyProperty())
                          .then((ContextMenu) null)
                          .otherwise(cm));
              return row;
            });

      VBox schedulePanel = panel("L\u1ecbch ca l\u00e0m");

      if (!"STAFF".equals(user.role())) {

        ComboBox<String> employee = new ComboBox<>();
        employee.setPromptText("Ch\u1ecdn nh\u00e2n vi\u00ean");
        for (List<Object> row : catalog.list(user, "employees"))
          employee.getItems().add(row.get(0) + " \u00b7 " + row.get(1));

        DatePicker day = new DatePicker(LocalDate.now());
        TextField from = new TextField("09:00");
        from.setPromptText("Gi\u1edd b\u1eaft \u0111\u1ea7u");
        TextField to = new TextField("17:00");
        to.setPromptText("Gi\u1edd k\u1ebft th\u00fac");
        Button assign = new Button("Ph\u00e2n ca");
        assign.getStyleClass().add("primary-button");

        assign.setOnAction(
            e -> {
              try {
                if (employee.getValue() == null)
                  throw new IllegalArgumentException("Ch\u1ecdn nh\u00e2n vi\u00ean.");
                long id = Long.parseLong(employee.getValue().split(" \u00b7")[0]);
                shifts.assign(
                    user,
                    id,
                    LocalDateTime.of(
                        day.getValue(), java.time.LocalTime.parse(from.getText().trim())),
                    LocalDateTime.of(
                        day.getValue(), java.time.LocalTime.parse(to.getText().trim())));
                showShift();
              } catch (Exception ex) {
                alert(ex.getMessage());
              }
            });

        schedulePanel.getChildren().add(new HBox(8, employee, day, from, to, assign));
      }

      schedulePanel.getChildren().add(table);
      p.getChildren().add(schedulePanel);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void editScheduledShift(ShiftService.ScheduledShift shift) {

    try {

      Dialog<ButtonType> dialog = new Dialog<>();
      dialog.setTitle("S\u1eeda l\u1ecbch ca");
      ButtonType save = new ButtonType("L\u01b0u", ButtonBar.ButtonData.OK_DONE);
      dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

      ComboBox<String> employee = new ComboBox<>();
      for (List<Object> row : catalog.list(user, "employees"))
        employee.getItems().add(row.get(0) + " \u00b7 " + row.get(1));

      employee.getItems().stream()
          .filter(v -> v.startsWith(shift.employee() + " \u00b7"))
          .findFirst()
          .ifPresent(employee::setValue);
      if (employee.getValue() == null && !employee.getItems().isEmpty())
        employee.getSelectionModel().selectFirst();

      DatePicker day = new DatePicker(shift.startsAt().toLocalDate());
      TextField from = new TextField(shift.startsAt().toLocalTime().toString());
      TextField to = new TextField(shift.endsAt().toLocalTime().toString());

      GridPane grid = new GridPane();
      grid.setHgap(10);
      grid.setVgap(10);
      grid.addRow(0, new Label("Nh\u00e2n vi\u00ean"), employee);
      grid.addRow(1, new Label("Ng\u00e0y"), day);
      grid.addRow(2, new Label("B\u1eaft \u0111\u1ea7u"), from);
      grid.addRow(3, new Label("K\u1ebft th\u00fac"), to);
      dialog.getDialogPane().setContent(grid);

      dialog
          .showAndWait()
          .filter(save::equals)
          .ifPresent(
              x -> {
                try {
                  long employeeId = Long.parseLong(employee.getValue().split(" \u00b7")[0]);
                  shifts.updateSchedule(
                      user,
                      shift.id(),
                      employeeId,
                      LocalDateTime.of(
                          day.getValue(), java.time.LocalTime.parse(from.getText().trim())),
                      LocalDateTime.of(
                          day.getValue(), java.time.LocalTime.parse(to.getText().trim())));
                  showShift();
                } catch (Exception ex) {
                  alert(ex.getMessage());
                }
              });

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private void showProfile() {

    try {

      AccountService.Profile profile = accounts.profile(user);

      VBox p =
          page(
              "C\u00c1 NH\u00c2N",
              "H\u1ed3 s\u01a1 c\u00e1 nh\u00e2n",
              "C\u1eadp nh\u1eadt th\u00f4ng tin c\u1ee7a t\u00e0i kho\u1ea3n "
                  + profile.username()
                  + ".");

      TextField name = new TextField(profile.fullName());
      TextField phone = new TextField(profile.phone() == null ? "" : profile.phone());

      VBox card = panel("Th\u00f4ng tin nh\u00e2n vi\u00ean");

      card.getChildren()
          .addAll(
              formRow("H\u1ecd v\u00e0 t\u00ean", name),
              formRow("S\u1ed1 \u0111i\u1ec7n tho\u1ea1i", phone),
              formRow("T\u00ean \u0111\u0103ng nh\u1eadp", new Label(profile.username())),
              formRow(
                  "Vai tr\u00f2",
                  new Label(
                      switch (profile.role()) {
                        case "SUPER_ADMIN" -> "Super Admin";
                        case "ADMIN" -> "Admin";
                        case "MANAGER" -> "Qu\u1ea3n l\u00fd";
                        default -> "Nh\u00e2n vi\u00ean";
                      })));

      try {
        card.getChildren()
            .add(formRow("Nh\u00e0 h\u00e0ng", new Label(restaurantService.displayName(user))));

      } catch (Exception ignored) {

      }

      if ("STAFF".equals(user.role()))
        card.getChildren()
            .add(
                formRow(
                    "L\u01b0\u01a1ng",
                    new Label(
                        profile.salary() == null
                            ? "Ch\u01b0a c\u00f3 th\u00f4ng tin l\u01b0\u01a1ng"
                            : money(profile.salary()))));

      Button save = new Button("L\u01b0u h\u1ed3 s\u01a1");
      save.getStyleClass().add("primary-button");
      save.setOnAction(
          e -> {
            try {
              accounts.updateOwnProfile(user, name.getText(), phone.getText());
              AccountService.Profile updated = accounts.profile(user);
              user =
                  new User(
                      user.id(),
                      user.username(),
                      updated.fullName(),
                      user.role(),
                      user.permissions(),
                      user.restaurantId());
              buildShell();
              showProfile();
              alert("\u0110\u00e3 c\u1eadp nh\u1eadt h\u1ed3 s\u01a1.");
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });

      Button password = new Button("\u0110\u1ed5i m\u1eadt kh\u1ea9u");
      password.getStyleClass().add("secondary-button");
      password.setOnAction(e -> changeOwnPassword());
      card.getChildren().add(formActions(save, password));
      p.getChildren().add(card);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void changeOwnPassword() {
    Dialog<ButtonType> d = new Dialog<>();
    d.setTitle("Đổi mật khẩu");
    ButtonType save = new ButtonType("Cập nhật", ButtonBar.ButtonData.OK_DONE);
    d.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
    PasswordField current = new PasswordField(),
        next = new PasswordField(),
        confirm = new PasswordField();
    current.setPromptText("Mật khẩu hiện tại");
    next.setPromptText("Mật khẩu mới, ít nhất 8 ký tự");
    confirm.setPromptText("Nhập lại mật khẩu mới");
    GridPane form = new GridPane();
    form.setHgap(12);
    form.setVgap(10);
    form.addRow(0, new Label("Mật khẩu hiện tại"), current);
    form.addRow(1, new Label("Mật khẩu mới"), next);
    form.addRow(2, new Label("Xác nhận mật khẩu"), confirm);
    d.getDialogPane().setContent(form);
    d.getDialogPane().setPrefWidth(480);
    d.showAndWait()
        .filter(save::equals)
        .ifPresent(
            x -> {
              try {
                if (!next.getText().equals(confirm.getText()))
                  throw new IllegalArgumentException("Mật khẩu xác nhận không khớp.");
                accounts.changeOwnPassword(user, current.getText(), next.getText());
                alert("Đã đổi mật khẩu.");
              } catch (Exception ex) {
                alert(ex.getMessage());
              }
            });
  }

  private void showMenu() {
    try {
      VBox p =
          page(
              "DANH MỤC",
              "Thực đơn",
              "Quản lý món ăn, danh mục, hình ảnh, mô tả, giá bán và trạng thái kinh doanh.");
      TextField filter = new TextField();
      filter.setPromptText("Tìm tên món hoặc mô tả...");
      Button add = new Button("＋  Thêm món");
      add.getStyleClass().add("primary-button");
      Button categories = new Button("Quản lý danh mục");
      categories.getStyleClass().add("secondary-button");
      Button editSelected = new Button("Chỉnh sửa món");
      editSelected.getStyleClass().add("secondary-button");
      editSelected.setDisable(true);
      TableView<Product> t = new TableView<>();
      TableColumn<Product, String> name = new TableColumn<>("Tên món");
      name.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().name()));
      TableColumn<Product, String> cat = new TableColumn<>("Danh mục");
      cat.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().category()));
      TableColumn<Product, String> description = new TableColumn<>("Mô tả");
      description.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().description()));
      TableColumn<Product, String> price = new TableColumn<>("Giá bán");
      price.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(money(x.getValue().price())));
      TableColumn<Product, String> status = new TableColumn<>("Trạng thái");
      status.setCellValueFactory(
          x -> new ReadOnlyObjectWrapper<>(x.getValue().available() ? "Đang bán" : "Tạm ẩn"));
      t.getColumns().addAll(name, cat, description, price, status);
      t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      Runnable reload =
          () -> {
            try {
              t.setItems(FXCollections.observableArrayList(menu.find(user, filter.getText())));

            } catch (Exception e) {
              showError(e);
            }
          };
      reload.run();
      filter.textProperty().addListener((o, a, b) -> reload.run());
      t.getSelectionModel()
          .selectedItemProperty()
          .addListener((o, a, b) -> editSelected.setDisable(b == null));
      add.setOnAction(e -> editProduct(null, reload));
      editSelected.setOnAction(
          e -> {
            Product selected = t.getSelectionModel().getSelectedItem();
            if (selected == null) {
              alert("Chọn món cần sửa trước.");
              return;
            }
            editProduct(selected, reload);
          });
      categories.setOnAction(e -> manageCategories(reload));
      t.setRowFactory(
          tv -> {
            TableRow<Product> r = new TableRow<>();
            r.setOnMouseClicked(
                e -> {
                  if (e.getClickCount() == 2 && !r.isEmpty()) editProduct(r.getItem(), reload);
                });
            ContextMenu cm = new ContextMenu();
            MenuItem edit = new MenuItem("Chỉnh sửa");
            edit.setOnAction(e -> editProduct(r.getItem(), reload));
            MenuItem del = new MenuItem("Ngừng kinh doanh");
            del.setOnAction(
                e -> {
                  if (confirm("Ngừng bán món này?"))
                    try {
                      menu.delete(user, r.getItem().id());
                      reload.run();
                    } catch (Exception ex) {
                      alert(ex.getMessage());
                    }
                });
            cm.getItems().addAll(edit, del);
            r.contextMenuProperty()
                .bind(
                    javafx.beans.binding.Bindings.when(r.emptyProperty())
                        .then((ContextMenu) null)
                        .otherwise(cm));
            return r;
          });
      p.getChildren().addAll(new HBox(10, filter, add, editSelected, categories), t);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void manageCategories(Runnable reloadProducts) {
    try {
      Dialog<ButtonType> d = new Dialog<>();
      d.setTitle("Quản lý danh mục thực đơn");
      ButtonType close = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
      d.getDialogPane().getButtonTypes().add(close);
      ListView<ProductDao.Category> list = new ListView<>();
      list.setPrefSize(380, 300);
      list.setCellFactory(
          v ->
              new ListCell<>() {
                @Override
                protected void updateItem(ProductDao.Category item, boolean empty) {
                  super.updateItem(item, empty);
                  setText(empty || item == null ? null : item.name());
                }
              });
      Button add = new Button("Thêm");
      Button rename = new Button("Đổi tên");
      Button archive = new Button("Ngừng dùng");
      Runnable refresh =
          () -> {
            try {
              list.setItems(FXCollections.observableArrayList(menu.categoryList(user)));

            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          };
      add.setOnAction(
          e -> {
            TextInputDialog input = new TextInputDialog();
            input.setTitle("Thêm danh mục");
            input.setHeaderText("Tên danh mục mới");
            input
                .showAndWait()
                .ifPresent(
                    name -> {
                      try {
                        menu.saveCategory(user, 0, name);
                        refresh.run();
                        reloadProducts.run();
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          });
      rename.setOnAction(
          e -> {
            ProductDao.Category selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) {
              alert("Chọn danh mục cần đổi tên.");
              return;
            }
            TextInputDialog input = new TextInputDialog(selected.name());
            input.setTitle("Đổi tên danh mục");
            input.setHeaderText("Tên mới");
            input
                .showAndWait()
                .ifPresent(
                    name -> {
                      try {
                        menu.saveCategory(user, selected.id(), name);
                        refresh.run();
                        reloadProducts.run();
                      } catch (Exception ex) {
                        alert(ex.getMessage());
                      }
                    });
          });
      archive.setOnAction(
          e -> {
            ProductDao.Category selected = list.getSelectionModel().getSelectedItem();
            if (selected == null) {
              alert("Chọn danh mục cần ngừng dùng.");
              return;
            }
            if (!confirm("Ngừng dùng danh mục “" + selected.name() + "”?")) return;
            try {
              menu.deleteCategory(user, selected.id());
              refresh.run();
              reloadProducts.run();
            } catch (Exception ex) {
              alert(ex.getMessage());
            }
          });
      refresh.run();
      d.getDialogPane().setContent(new VBox(10, list, new HBox(8, add, rename, archive)));
      d.showAndWait();

    } catch (Exception ex) {
      alert(ex.getMessage());
    }
  }

  private void editProduct(Product x, Runnable reload) {
    try {

      Dialog<ButtonType> d = new Dialog<>();
      d.setTitle(x == null ? "Thêm món" : "Sửa món");
      ButtonType ok = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
      d.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);

      TextField name = new TextField(x == null ? "" : x.name());
      ComboBox<String> category =
          new ComboBox<>(FXCollections.observableArrayList(menu.categories(user)));
      if (x != null) category.setValue(x.category());
      else if (!category.getItems().isEmpty()) category.getSelectionModel().selectFirst();
      TextField price = new TextField(x == null ? "" : x.price().toPlainString());
      TextArea description = new TextArea(x == null ? "" : Objects.toString(x.description(), ""));
      description.setPromptText("Mô tả món (tối đa 500 ký tự)");
      description.setPrefRowCount(3);
      TextField imagePath = new TextField(x == null ? "" : Objects.toString(x.imagePath(), ""));
      imagePath.setPromptText("Đường dẫn ảnh");
      javafx.scene.image.ImageView preview = new javafx.scene.image.ImageView();
      preview.setFitWidth(120);
      preview.setFitHeight(90);
      preview.setPreserveRatio(true);
      Runnable showPreview =
          () -> {
            String path = imagePath.getText().trim();
            if (path.isBlank() || !new File(path).isFile()) {
              preview.setImage(null);
              return;
            }
            try {
              preview.setImage(
                  new javafx.scene.image.Image(
                      new File(path).toURI().toString(), 120, 90, true, true, true));

            } catch (RuntimeException ex) {
              preview.setImage(null);
            }
          };
      imagePath.textProperty().addListener((o, a, b) -> showPreview.run());
      showPreview.run();
      Button browse = new Button("Chọn ảnh...");
      browse.setOnAction(
          e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Chọn ảnh món ăn");
            chooser
                .getExtensionFilters()
                .add(
                    new FileChooser.ExtensionFilter(
                        "Ảnh", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
            File selected = chooser.showOpenDialog(content.getScene().getWindow());
            if (selected != null) imagePath.setText(selected.getAbsolutePath());
          });
      CheckBox active = new CheckBox("Đang kinh doanh");
      active.setSelected(x == null || x.available());
      GridPane g = new GridPane();
      g.setVgap(10);
      g.setHgap(12);
      g.addRow(0, new Label("Tên món"), name);
      g.addRow(1, new Label("Danh mục"), category);
      g.addRow(2, new Label("Giá bán"), price);
      g.addRow(3, new Label("Mô tả"), description);
      g.addRow(4, new Label("Ảnh"), new HBox(8, imagePath, browse));
      g.add(preview, 1, 5);
      g.add(active, 1, 6);
      d.getDialogPane().setContent(g);
      d.getDialogPane().setPrefWidth(560);

      d.showAndWait()
          .filter(b -> b == ok)
          .ifPresent(
              b -> {
                try {
                  menu.save(
                      user,
                      x == null ? 0 : x.id(),
                      name.getText(),
                      category.getValue(),
                      new BigDecimal(price.getText()),
                      description.getText(),
                      imagePath.getText(),
                      active.isSelected());
                  reload.run();
                } catch (Exception ex) {
                  alert(ex.getMessage());
                }
              });

    } catch (Exception e) {
      alert(e.getMessage());
    }
  }

  private void showRevenueReport() {
    showReports("Doanh thu");
  }

  private void showBusinessAnalysis() {
    showReports("Sản phẩm");
  }

  private void showInventoryReport() {
    showReports("Tồn kho");
  }

  private void showReports() {
    showRevenueReport();
  }

  private void showReports(String initialKind) {

    try {
      String heading =
          switch (initialKind) {
            case "Tồn kho" -> "Báo cáo kho";
            case "Sản phẩm" -> "Phân tích kinh doanh";
            default -> "Báo cáo doanh thu";
          };
      VBox p = page("PHÂN TÍCH", heading, "Lọc dữ liệu theo thời gian và xuất báo cáo.");

      DatePicker from = new DatePicker(LocalDate.now().minusDays(29)),
          to = new DatePicker(LocalDate.now());

      ComboBox<String> kind =
          new ComboBox<>(
              FXCollections.observableArrayList(
                  "Doanh thu", "Sản phẩm", "Khách hàng", "Giờ cao điểm", "Nhân viên", "Tồn kho"));
      kind.setValue(initialKind);

      ComboBox<String> granularity =
          new ComboBox<>(
              FXCollections.observableArrayList(
                  "Theo ngày", "Theo tuần", "Theo tháng", "Theo năm"));
      granularity.setValue("Theo ngày");

      Button load = new Button("Xem báo cáo");
      load.getStyleClass().add("primary-button");
      Button excel = new Button("Xuất Excel"), pdf = new Button("Xuất PDF");

      TableView<List<Object>> table = new TableView<>();
      table.getStyleClass().addAll("data-table", "report-table");
      table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
      table.setFixedCellSize(48);
      table.setPlaceholder(new Label("Không có dữ liệu trong khoảng thời gian đã chọn."));

      VBox comparison = panel("So sánh với kỳ trước");
      Label comparisonValue = new Label("Chọn khoảng thời gian để xem kết quả.");
      comparisonValue.getStyleClass().add("stat-value");
      Label comparisonHint =
          new Label("So sánh tổng doanh thu với khoảng liền trước có cùng số ngày.");
      comparisonHint.getStyleClass().add("muted");
      comparison.getChildren().addAll(comparisonValue, comparisonHint);

      Label inventory = new Label();
      inventory.getStyleClass().add("stat-value");

      Runnable refresh =
          () -> {
            try {

              String selected =
                  Map.of(
                          "Doanh thu",
                          "revenue",
                          "Sản phẩm",
                          "products",
                          "Khách hàng",
                          "customers",
                          "Giờ cao điểm",
                          "peak",
                          "Nhân viên",
                          "employees",
                          "Tồn kho",
                          "inventory")
                      .get(kind.getValue());

              boolean revenue = "revenue".equals(selected);
              granularity.setVisible(revenue);
              granularity.setManaged(revenue);
              comparison.setVisible(revenue);
              comparison.setManaged(revenue);
              inventory.setVisible("inventory".equals(selected));
              inventory.setManaged("inventory".equals(selected));

              String group =
                  Map.of(
                          "Theo ngày",
                          "day",
                          "Theo tuần",
                          "week",
                          "Theo tháng",
                          "month",
                          "Theo năm",
                          "year")
                      .get(granularity.getValue());

              ReportService.Report report =
                  reports.report(user, selected, from.getValue(), to.getValue(), group);
              table.getColumns().clear();

              for (int i = 0; i < report.columns().size(); i++) {
                int col = i;
                TableColumn<List<Object>, Object> c = new TableColumn<>(report.columns().get(i));
                c.setCellValueFactory(x -> new ReadOnlyObjectWrapper<>(x.getValue().get(col)));
                String header = report.columns().get(i).toLowerCase();
                if (header.contains("doanh thu")
                    || header.contains("chi tiêu")
                    || header.contains("giá trị")
                    || header.contains("lợi nhuận"))
                  c.setCellFactory(
                      tc ->
                          new TableCell<>() {
                            @Override
                            protected void updateItem(Object v, boolean empty) {
                              super.updateItem(v, empty);
                              setText(empty || v == null ? null : money(v));
                            }
                          });
                c.setMinWidth(i == 0 ? 175 : 125);
                c.setPrefWidth(i == 0 ? 250 : 165);
                table.getColumns().add(c);
              }

              table.setItems(FXCollections.observableArrayList(report.rows()));

              if (revenue) {
                ReportService.RevenueComparison result =
                    reports.compareRevenue(user, from.getValue(), to.getValue());
                String change =
                    result.changePercent() == null
                        ? "Chưa có doanh thu ở kỳ trước"
                        : (result.changePercent().signum() > 0
                                ? "▲ Tăng "
                                : result.changePercent().signum() < 0 ? "▼ Giảm " : "→ Không đổi ")
                            + result.changePercent().abs().stripTrailingZeros().toPlainString()
                            + "% so với kỳ trước";
                comparisonValue.setText(
                    money(result.current()) + "  |  Kỳ trước: " + money(result.previous()));
                comparisonHint.setText(change);
              }

              if ("inventory".equals(selected))
                inventory.setText(
                    "Giá trị tồn kho hiện tại: " + money(reports.inventoryValue(user)));

            } catch (Exception e) {
              showError(e);
            }
          };

      load.setOnAction(e -> refresh.run());
      kind.setOnAction(e -> refresh.run());
      granularity.setOnAction(e -> refresh.run());
      excel.setOnAction(e -> exportExcel(table));
      pdf.setOnAction(e -> exportPdf(table));
      refresh.run();

      FlowPane filters =
          new FlowPane(
              10,
              10,
              new Label("Từ ngày"),
              from,
              new Label("Đến ngày"),
              to,
              kind,
              granularity,
              load,
              excel,
              pdf);
      filters.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
      VBox.setVgrow(table, Priority.ALWAYS);
      p.getChildren().addAll(filters, comparison, table, inventory);
      show(p);

    } catch (Exception e) {
      showError(e);
    }
  }

  private void exportExcel(TableView<List<Object>> t) {
    File f = choose("Excel Workbook", "*.xlsx");
    if (f == null) return;
    try {
      f = withExtension(f, ".xlsx");
      try (XSSFWorkbook wb = new XSSFWorkbook()) {
        Sheet s = wb.createSheet("Bao cao");
        org.apache.poi.ss.usermodel.Font headerFont = wb.createFont();
        headerFont.setBold(true);
        headerFont.setColor(IndexedColors.WHITE.getIndex());
        CellStyle header = wb.createCellStyle();
        header.setFont(headerFont);
        header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
        header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        header.setWrapText(true);
        Row h = s.createRow(0);
        for (int i = 0; i < t.getColumns().size(); i++) {
          org.apache.poi.ss.usermodel.Cell cell = h.createCell(i);
          cell.setCellValue(t.getColumns().get(i).getText());
          cell.setCellStyle(header);
        }
        for (int r = 0; r < t.getItems().size(); r++) {
          Row row = s.createRow(r + 1);
          List<Object> values = t.getItems().get(r);
          for (int c = 0; c < t.getColumns().size(); c++) {
            Object value = c < values.size() ? values.get(c) : null;
            org.apache.poi.ss.usermodel.Cell cell = row.createCell(c);
            if (value == null) continue;
            if (value instanceof Number n) cell.setCellValue(n.doubleValue());
            else if (value instanceof java.sql.Date date) cell.setCellValue(date);
            else if (value instanceof java.util.Date date) cell.setCellValue(date);
            else if (value instanceof Boolean bool) cell.setCellValue(bool);
            else cell.setCellValue(value.toString());
          }
        }
        s.createFreezePane(0, 1);
        s.setAutoFilter(
            new org.apache.poi.ss.util.CellRangeAddress(
                0, Math.max(0, t.getItems().size()), 0, Math.max(0, t.getColumns().size() - 1)));
        for (int c = 0; c < t.getColumns().size(); c++) {
          s.autoSizeColumn(c);
          s.setColumnWidth(c, Math.min(18000, Math.max(2800, s.getColumnWidth(c) + 500)));
        }
        try (var out = new java.io.FileOutputStream(f)) {
          wb.write(out);
        }
      }
      alert("Đã xuất báo cáo Excel.");

    } catch (Exception e) {
      alert("Xuất Excel thất bại: " + e.getMessage());
    }
  }

  private void exportPdf(TableView<List<Object>> t) {
    File f = choose("PDF", "*.pdf");
    if (f == null) return;
    try {
      f = withExtension(f, ".pdf");
      File fontFile = reportFont();
      try (PDDocument d = new PDDocument()) {
        org.apache.pdfbox.pdmodel.font.PDFont font = PDType0Font.load(d, fontFile);
        int columns = t.getColumns().size();
        if (columns == 0) throw new IllegalStateException("Báo cáo chưa có cột dữ liệu.");
        float pageWidth = org.apache.pdfbox.pdmodel.common.PDRectangle.A4.getHeight(),
            pageHeight = org.apache.pdfbox.pdmodel.common.PDRectangle.A4.getWidth(),
            margin = 28,
            tableWidth = pageWidth - 2 * margin,
            rowHeight = 22;
        float[] widths = new float[columns];
        Arrays.fill(widths, tableWidth / columns);
        if (columns > 2) {
          widths[0] = Math.min(150, tableWidth * .24f);
          float other = (tableWidth - widths[0]) / (columns - 1);
          for (int i = 1; i < columns; i++) widths[i] = other;
        }
        int index = 0;
        do {
          PDPage page =
              new PDPage(new org.apache.pdfbox.pdmodel.common.PDRectangle(pageWidth, pageHeight));
          d.addPage(page);
          try (PDPageContentStream cs = new PDPageContentStream(d, page)) {
            float y = pageHeight - 34;
            drawPdfText(cs, font, 13, margin, y, "SalesPro | Báo cáo kinh doanh", 0, 0, 0);
            y -= 28;
            cs.setNonStrokingColor(35, 70, 102);
            cs.addRect(margin, y - rowHeight + 5, tableWidth, rowHeight);
            cs.fill();
            float x = margin;
            for (int c = 0; c < columns; c++) {
              drawPdfText(cs, font, 8, x + 4, y - 10, t.getColumns().get(c).getText(), 1, 1, 1);
              x += widths[c];
            }
            y -= rowHeight;
            int pageRows = 0;
            while (index < t.getItems().size() && pageRows < 22) {
              x = margin;
              List<Object> values = t.getItems().get(index++);
              for (int c = 0; c < columns; c++) {
                cs.setStrokingColor(215, 221, 228);
                cs.addRect(x, y - rowHeight + 5, widths[c], rowHeight);
                cs.stroke();
                String value = c < values.size() ? reportValue(values.get(c)) : "";
                drawPdfText(
                    cs,
                    font,
                    7.5f,
                    x + 4,
                    y - 10,
                    fitText(font, value, widths[c] - 8, 7.5f),
                    0.12f,
                    0.16f,
                    0.2f);
                x += widths[c];
              }
              y -= rowHeight;
              pageRows++;
            }
            if (t.getItems().isEmpty()) {
              drawPdfText(
                  cs,
                  font,
                  9,
                  margin,
                  y - 10,
                  "Không có dữ liệu trong khoảng thời gian đã chọn.",
                  0.3f,
                  0.3f,
                  0.3f);
            }
          }

        } while (index < t.getItems().size());
        d.save(f);
      }
      alert("Đã xuất báo cáo PDF.");

    } catch (Exception e) {
      alert("Xuất PDF thất bại: " + e.getMessage());
    }
  }

  private File reportFont() {
    String windows = System.getenv("WINDIR");
    File[] candidates = {
      new File((windows == null ? "C:\\Windows" : windows) + "\\Fonts\\arial.ttf"),
      new File((windows == null ? "C:\\Windows" : windows) + "\\Fonts\\segoeui.ttf"),
      new File("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
    };
    for (File candidate : candidates) if (candidate.isFile()) return candidate;
    throw new IllegalStateException(
        "Không tìm thấy font Unicode Arial/Segoe UI để xuất PDF tiếng Việt.");
  }

  private String fitText(
      org.apache.pdfbox.pdmodel.font.PDFont font, String value, float maxWidth, float size)
      throws java.io.IOException {
    String text = value.replace('\n', ' ');
    while (!text.isEmpty() && font.getStringWidth(text) / 1000f * size > maxWidth)
      text = text.substring(0, text.length() - 1);
    return text.length() < value.length() ? text + "…" : text;
  }

  private void drawPdfText(
      PDPageContentStream cs,
      org.apache.pdfbox.pdmodel.font.PDFont font,
      float size,
      float x,
      float y,
      String text,
      float red,
      float green,
      float blue)
      throws java.io.IOException {
    cs.beginText();
    cs.setFont(font, size);
    cs.setNonStrokingColor(red, green, blue);
    cs.newLineAtOffset(x, y);
    cs.showText(text);
    cs.endText();
  }

  private String reportValue(Object value) {
    if (value == null) return "";
    if (value instanceof java.sql.Timestamp timestamp)
      return timestamp.toLocalDateTime().toString().replace('T', ' ');
    return value.toString();
  }

  private File withExtension(File file, String extension) {
    return file.getName().toLowerCase(Locale.ROOT).endsWith(extension)
        ? file
        : new File(file.getParentFile(), file.getName() + extension);
  }

  private File choose(String description, String pattern) {
    FileChooser c = new FileChooser();
    c.setTitle("Lưu báo cáo");
    c.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, pattern));
    return c.showSaveDialog(content.getScene().getWindow());
  }

  private boolean confirm(String msg) {
    return new Alert(Alert.AlertType.CONFIRMATION, msg, ButtonType.CANCEL, ButtonType.OK)
            .showAndWait()
            .orElse(ButtonType.CANCEL)
        == ButtonType.OK;
  }

  private void alert(String msg) {
    new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK).showAndWait();
  }

  private void showError(Exception e) {
    VBox p =
        page(
            "LỖI KẾT NỐI",
            "Không tải được dữ liệu",
            "Kiểm tra kết nối MySQL và cấu hình SALESPRO_DB_URL / USER / PASSWORD.");
    Label l = new Label(e.getMessage());
    l.setWrapText(true);
    l.getStyleClass().add("error-label");
    p.getChildren().add(l);
    show(p);
  }
}
