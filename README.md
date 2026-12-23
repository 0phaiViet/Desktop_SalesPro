# SalesPro – Phần mềm quản lý bán hàng

Ứng dụng desktop JavaFX/Maven cho cửa hàng ăn uống. Source được tổ chức theo MVC + DAO + Service, dữ liệu lưu trên MySQL. Giao diện chính dùng FXML và JavaFX CSS; màn hình nghiệp vụ được tạo bằng JavaFX controls trong controller.

## Công nghệ và yêu cầu

- JDK 21 trở lên (đã khai báo Java release 21).
- Maven 3.9+.
- MySQL 8.0+.
- Windows + IntelliJ IDEA.

Các thư viện chính: JavaFX 21, MySQL Connector/J 9, Apache POI (Excel), PDFBox (PDF).

## Cài đặt và chạy

1. Trên máy mới, mở `database/salespro.sql` trong MySQL Workbench và chạy toàn bộ file. Đây là file SQL đầy đủ duy nhất: tạo schema hiện tại và dữ liệu mẫu, gồm tài khoản `superadmin`, `admin` và `staff`. Script xóa rồi tạo lại các bảng SalesPro, vì vậy chỉ chạy trên database mới hoặc database có thể đặt lại.

    Với database SalesPro đang có cần giữ dữ liệu, không chạy `salespro.sql`: chỉ chạy các migration có phiên bản cao hơn schema hiện tại, theo thứ tự. Nếu database đã chạy đến v4 thì chỉ chạy `database/update-migration-v5.sql` để bổ sung tọa độ sơ đồ bàn. Không migration nào xóa hoặc đặt lại mật khẩu user.
    For a database already migrated through v5, run `database/update-migration-v6.sql` to add kitchen item workflow states.
    For a database already migrated through v6, run `database/update-migration-v7.sql` to add assets, promotions, shift scheduling, cash handover and cashier attribution.
    For a database migrated through v7, run `database/update-migration-v8.sql` to add the order event audit trail.

2. Cấu hình kết nối. Giá trị mặc định là `jdbc:mysql://localhost:3306/salespro`, user `root`, mật khẩu rỗng. Có thể đặt biến môi trường Windows:

   ```powershell
   $env:SALESPRO_DB_URL = 'jdbc:mysql://localhost:3306/salespro?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh'
   $env:SALESPRO_DB_USER = 'root'
   $env:SALESPRO_DB_PASSWORD = 'mat-khau-mysql'
   ```

3. Mở thư mục dự án trong IntelliJ IDEA hoặc VS Code, chọn JDK 21 và import `pom.xml`. Build bằng Maven `package`, sau đó chạy JAR bằng `java -jar target/salespro-1.0.0.jar`. Launcher trung gian giúp JavaFX chạy được từ JAR trên Windows.

Tài khoản mẫu sau khi chạy SQL:

| Vai trò | Tên đăng nhập | Mật khẩu |
|---|---|---|
| SUPER ADMIN | `superadmin` | `superadmin123` |
| ADMIN | `admin` | `admin123` |
| STAFF | `staff` | `staff123` |

Mật khẩu mẫu được hash PBKDF2-HMAC-SHA256 (210.000 vòng, salt riêng). Hãy đổi mật khẩu khi dùng dữ liệu ngoài demo.

## Chức năng hiện có

- Có tài khoản SUPER ADMIN và registry nhà hàng theo loại hình F&B; tài khoản hiện hữu được gắn vào nhà hàng mặc định khi chạy migration v3. Tài khoản mẫu: `superadmin` / `superadmin123`.
- Đăng nhập ADMIN / MANAGER / STAFF; ADMIN cấu hình quyền từng module và thao tác theo vai trò, quyền được nạp lại khi tài khoản đăng nhập.
- Quản lý tài khoản đăng nhập, vai trò và liên kết hồ sơ nhân viên; mật khẩu lưu hash PBKDF2.
- Dashboard doanh thu, đơn hàng, sản phẩm, lợi nhuận ước tính theo giá vốn recipe, khách hàng, doanh thu 7 ngày, món bán chạy, đơn gần đây và cảnh báo kho; thống kê lấy từ MySQL.
- POS: tìm món, tăng/giảm/xóa món trong giỏ, ghi chú món, chọn khách/bàn, giảm giá theo phần trăm, thuế cấu hình, tiền mặt/chuyển khoản và xác nhận thanh toán.
- Thanh toán lưu order, chi tiết, payment, invoice và trừ recipe inventory trong cùng transaction; kiểm tra tồn kho và rollback khi thiếu nguyên liệu. Giao dịch đã thanh toán không được gửi lại bởi thao tác checkout thứ hai vì mỗi lần checkout sinh order mới; giao diện chỉ gọi một lần sau xác nhận.
- POS hỗ trợ gắn khách hàng, giảm giá theo phần trăm, cấu hình thuế (mặc định 0%), đổi 100 điểm thành 10.000 ₫ và cộng 1 điểm cho mỗi 10.000 ₫ thanh toán; hoàn tiền có lý do, chỉ dành cho quản lý, hoàn nguyên định mức kho và đảo điểm trong transaction.
- Có thể lưu đơn chờ tại bàn rồi chuyển bàn, gộp với đơn chờ khác, thanh toán hoặc hủy có lý do. Chỉ khi thanh toán mới trừ kho và phát hành hóa đơn.
- Đặt bàn theo ngày/giờ, lưu thông tin khách và số người; ngăn đặt trùng khung hai giờ trên cùng bàn, nhận khách, hủy lịch và kết thúc lượt phục vụ.
- CRUD thực đơn (gồm mô tả và ảnh món), khách hàng, nhân viên, bàn, nguyên liệu; nhập kho có inventory transaction. Các bản ghi được xóa mềm.
- Sơ đồ bàn trực quan theo khu vực, có biểu tượng ghế, màu trạng thái và kéo thả để lưu vị trí riêng cho từng nhà hàng; STAFF chọn bàn từ sơ đồ để mở POS. Quản lý định mức nguyên liệu theo món để trừ kho lúc thanh toán.
- Quản lý nhà cung cấp, lập phiếu nhập nhiều nguyên liệu, cập nhật tồn và giá vốn bình quân; nhân viên có thể bắt đầu/kết thúc ca làm.
- Danh sách đơn/hóa đơn, xem chi tiết và in lại; xem lịch sử nhập/xuất kho. Báo cáo doanh thu, sản phẩm, khách hàng, giờ cao điểm, nhân viên và tồn kho theo khoảng ngày; xuất XLSX/PDF.
- Quyền mẫu: SUPER ADMIN quản lý registry nhà hàng; ADMIN có quyền quản trị nhà hàng; MANAGER được vận hành và xem báo cáo; STAFF mặc định được dùng POS, xem/chuyển đơn, đặt bàn, theo dõi ca và xem hóa đơn. ADMIN có thể bật/tắt từng quyền cho MANAGER/STAFF ở Cài đặt; đăng nhập lại để áp dụng thay đổi.
- Hoàn tiền có xác nhận và lý do. Chỉ ADMIN/MANAGER được hoàn; order/payment chuyển trạng thái REFUNDED, định mức kho và điểm khách được đảo trong cùng transaction.
- Lịch sử mua và tổng chi tiêu khách hàng; quản lý nhà cung cấp; phiếu nhập nhiều nguyên liệu cập nhật số lượng, giá vốn bình quân và ledger; bắt đầu/kết thúc ca làm.

## Cấu trúc

```text
src/main/java/vn/salespro/
  config/       Database connection
  controller/   JavaFX controllers
  dao/          PreparedStatement queries
  model/        User, Product, CartLine
  service/      Authentication, catalog, sales, reports
  util/         Password hashing
src/main/resources/
  fxml/         Login và application shell
  css/          Theme
database/       MySQL schema và seed data
```

## Ghi chú nghiệp vụ

- Multi-tenant dùng chung schema; tài khoản nhà hàng và các module thực đơn, danh mục, dashboard, POS checkout/refund, đơn chờ, đặt bàn, ca, định mức, nhập kho, báo cáo, cài đặt và hóa đơn được tenant-scope. Nhà hàng mới được khởi tạo cùng tài khoản Restaurant Admin và danh mục thực đơn mặc định.
- POS chặn đơn rỗng; có thể thanh toán ngay hoặc lưu đơn chờ để chuyển/gộp bàn, thanh toán hoặc hủy sau.
- Recipe là định mức tiêu hao nguyên liệu. Món không có recipe sẽ không làm giảm tồn kho; hãy cấu hình bảng `recipes` cho món cần kiểm soát kho. Giá món và trạng thái bán được đọc lại từ MySQL trong transaction thanh toán.
- Phân quyền tách SUPER ADMIN, ADMIN, MANAGER và STAFF; ADMIN có thể cấu hình quyền module của MANAGER/STAFF trong phạm vi nhà hàng mình. Danh mục thực đơn hỗ trợ thêm, đổi tên và ngừng dùng khi chưa có món hoạt động.
- PDF dùng font Unicode Arial/Segoe UI trên Windows; XLSX xuất dữ liệu số thành ô số, có tiêu đề, bộ lọc và cố định hàng đầu.
- Dashboard doanh thu trong ngày dựa trên thời điểm MySQL `CURDATE()`, nên timezone MySQL cần đặt cùng timezone vận hành.

## Kiểm thử

Chạy kiểm thử unit bằng `mvn test`; bộ `CoreValidationTest` kiểm tra hash mật khẩu, quyền, dữ liệu nhập, đơn rỗng, danh mục và đặt bàn. Các luồng cần xác minh với MySQL đang chạy gồm CRUD từng module, thanh toán món có recipe đủ/thiếu kho, rollback khi thất bại, đối chiếu doanh thu dashboard/báo cáo và xuất XLSX/PDF. Kiểm thử tích hợp cần chạy trên cấu hình MySQL của máy.

Database update: for installations migrated through v8, run `database/update-migration-v9.sql` to add restaurant zones and rooms.

For installations migrated through v9, run `database/update-migration-v10.sql` to add ingredient expiry dates and the upcoming-expiry dashboard/report fields.

For an existing database with the original sample admin hash, run `database/update-migration-v11.sql`. It repairs only that exact old hash; the sample login remains `admin` / `admin123`.
