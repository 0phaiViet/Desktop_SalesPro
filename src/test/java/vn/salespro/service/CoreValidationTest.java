package vn.salespro.service;

import org.junit.jupiter.api.Test;
import vn.salespro.util.PasswordHasher;
import vn.salespro.model.CartLine;
import vn.salespro.model.Product;
import vn.salespro.model.User;
import java.math.BigDecimal;
import java.time.LocalDateTime;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CoreValidationTest {
    @Test void passwordHashVerifiesOnlyMatchingPassword() {
        String hash = PasswordHasher.hash("correct horse battery");
        assertTrue(PasswordHasher.verify("correct horse battery", hash));
        assertFalse(PasswordHasher.verify("wrong password", hash));
    }

    @Test void seededAccountsUseValidPbkdf2Hashes() {
        assertTrue(PasswordHasher.verify("admin123", "pbkdf2$210000$eI+uyL6eR64uqbiEuUq9nw==$kJ1tX9Ek8fHhXBjFRWwX+6oAQC6LoE8EQVAqFZWc38U="));
        assertTrue(PasswordHasher.verify("staff123", "pbkdf2$210000$u8dKapT7Hqfp4bEXGi1stw==$Cv/zBC27t976NxaWEsglR8D5r4tgNrwDFB9OgzF062k="));
    }

    @Test void emptyOrdersAreRejectedBeforeDatabaseAccess() {
        SalesService service = new SalesService();
        assertThrows(IllegalArgumentException.class, () -> service.checkout(null, List.of(), "CASH", 0, 0));
    }

    @Test void invalidPaymentMethodIsRejectedBeforeDatabaseAccess() {
        SalesService service = new SalesService();
        var line = new CartLine(new Product(1, "Demo", "Test", BigDecimal.ONE, true), 1, "");
        assertThrows(IllegalArgumentException.class, () -> service.checkout(new User(1, "test", "Test", "STAFF"), List.of(line), "CARD", 0, 0));
    }

    @Test void discountOverOneHundredPercentIsRejectedBeforeDatabaseAccess() {
        SalesService service = new SalesService();
        var line = new CartLine(new Product(1, "Demo", "Test", BigDecimal.ONE, true), 1, "");
        assertThrows(IllegalArgumentException.class, () -> service.checkout(new User(1, "test", "Test", "STAFF"), List.of(line), "CASH", 0, 0, BigDecimal.valueOf(101)));
    }

    @Test void staffCannotRefundOrders() {
        SalesService service = new SalesService();
        assertThrows(SecurityException.class, () -> service.refund(new User(2, "staff", "Staff", "STAFF"), 1, "test"));
    }

    @Test void staffCannotRefundEvenIfAStaleGrantExists() {
        SalesService service = new SalesService();
        var staff = new User(2, "staff", "Staff", "STAFF", java.util.Set.of("refunds.manage"), 1L);
        assertThrows(SecurityException.class, () -> service.refund(staff, 1, "test"));
    }

    @Test void staffCannotUseRestrictedStalePermissionGrants() {
        var staff = new User(2, "staff", "Staff", "STAFF",
                java.util.Set.of("reports.view", "inventory.manage", "settings.manage"), 1L);
        assertFalse(staff.hasPermission("reports.view"));
        assertFalse(staff.hasPermission("inventory.manage"));
        assertFalse(staff.hasPermission("settings.manage"));
    }

    @Test void permissionEditorDoesNotGrantRefundsToStaff() {
        var admin = new User(1, "admin", "Admin", "ADMIN", java.util.Set.of("settings.manage"), 1L);
        assertThrows(IllegalArgumentException.class, () -> new PermissionService().save(
                admin, "STAFF", java.util.Set.of("refunds.manage")));
    }

    @Test void staffDashboardRequiresDashboardPermission() {
        var staff = new User(2, "staff", "Staff", "STAFF", java.util.Set.of("pos.use"), 1L);
        assertThrows(SecurityException.class, () -> new vn.salespro.dao.DashboardDao().staffSummary(staff));
    }

    @Test void refundRequiresAReasonBeforeDatabaseAccess() {
        SalesService service = new SalesService();
        assertThrows(IllegalArgumentException.class, () -> service.refund(new User(1, "admin", "Admin", "ADMIN"), 1, " "));
    }

    @Test void staffCannotReceiveSupplierPurchases() {
        PurchaseService service = new PurchaseService();
        assertThrows(SecurityException.class, () -> service.receive(new User(2, "staff", "Staff", "STAFF"), 1, List.of()));
    }

    @Test void taxRateOverOneHundredPercentIsRejectedBeforeDatabaseAccess() {
        var line = new CartLine(new Product(1, "Demo", "Test", BigDecimal.ONE, true), 1, "");
        assertThrows(IllegalArgumentException.class, () -> new SalesService().checkout(new User(1, "admin", "Admin", "ADMIN"), List.of(line), "CASH", 0, 0, BigDecimal.ZERO, BigDecimal.valueOf(101)));
    }

    @Test void onlyAdminCanChangeTaxConfiguration() {
        SettingsService service = new SettingsService();
        assertThrows(SecurityException.class, () -> service.setTaxRate(new User(2, "staff", "Staff", "STAFF"), BigDecimal.ZERO));
    }

    @Test void emptyDraftsAreRejectedBeforeDatabaseAccess() {
        OpenOrderService service = new OpenOrderService();
        assertThrows(IllegalArgumentException.class, () -> service.saveDraft(new User(2, "staff", "Staff", "STAFF"), List.of(), 0, 1, BigDecimal.ZERO, BigDecimal.ZERO));
    }

    @Test void staffCannotCancelOpenOrders() {
        OpenOrderService service = new OpenOrderService();
        assertThrows(SecurityException.class, () -> service.cancel(new User(2, "staff", "Staff", "STAFF"), 1, "test"));
    }

    @Test void reservationsValidateGuestAndPartySizeBeforeDatabaseAccess() {
        ReservationService service = new ReservationService();
        var admin = new User(1, "admin", "Admin", "ADMIN");
        var future = LocalDateTime.now().plusDays(1);
        assertThrows(IllegalArgumentException.class, () -> service.create(admin, 1, " ", "0900000000", 2, future, ""));
        assertThrows(IllegalArgumentException.class, () -> service.create(admin, 1, "Khách", " ", 2, future, ""));
        assertThrows(IllegalArgumentException.class, () -> service.create(admin, 1, "Khách", "0900000000", 0, future, ""));
    }

    @Test void reservationsRejectPastTimeBeforeDatabaseAccess() {
        ReservationService service = new ReservationService();
        var admin = new User(1, "admin", "Admin", "ADMIN");
        assertThrows(IllegalArgumentException.class, () -> service.create(admin, 1, "Khách", "0900000000", 2, LocalDateTime.now().minusHours(1), ""));
    }

    @Test void menuRejectsInvalidDetailsBeforeDatabaseAccess() {
        MenuService service = new MenuService();
        var admin = new User(1, "admin", "Admin", "ADMIN");
        assertThrows(IllegalArgumentException.class, () -> service.save(admin, 0, " ", "Cà phê", BigDecimal.ONE, "", "", true));
        assertThrows(IllegalArgumentException.class, () -> service.save(admin, 0, "Cà phê", "Cà phê", BigDecimal.valueOf(-1), "", "", true));
        assertThrows(IllegalArgumentException.class, () -> service.save(admin, 0, "Cà phê", "Cà phê", BigDecimal.ONE, "x".repeat(501), "", true));
    }

    @Test void staffCannotApplyDiscountWithoutPermission() {
        var line = new CartLine(new Product(1, "Demo", "Test", BigDecimal.TEN, true), 1, "");
        assertThrows(SecurityException.class, () -> new SalesService().checkout(
                new User(2, "staff", "Staff", "STAFF"), List.of(line), "CASH", 0, 0, BigDecimal.ONE));
    }

    @Test void nonPosAccountCannotCheckoutBeforeDatabaseAccess() {
        var line = new CartLine(new Product(1, "Demo", "Test", BigDecimal.TEN, true), 1, "");
        var user = new User(3, "viewer", "Viewer", "CUSTOM", java.util.Set.<String>of(), 8L);
        assertThrows(SecurityException.class, () -> new SalesService().checkout(user, List.of(line), "CASH", 0, 0));
    }

    @Test void categoryNameIsValidatedBeforeDatabaseAccess() {
        var admin = new User(1, "admin", "Admin", "ADMIN");
        assertThrows(IllegalArgumentException.class, () -> new MenuService().saveCategory(admin, 0, " "));
        assertThrows(IllegalArgumentException.class, () -> new MenuService().saveCategory(admin, 0, "x".repeat(81)));
    }

    @Test void floorPlanRejectsInvalidPositions() {
        assertThrows(IllegalArgumentException.class, () -> TableLayoutService.validatePosition(Double.NaN, 20));
        assertThrows(IllegalArgumentException.class, () -> TableLayoutService.validatePosition(-1, 20));
        assertThrows(IllegalArgumentException.class, () -> TableLayoutService.validatePosition(20, 4001));
        assertDoesNotThrow(() -> TableLayoutService.validatePosition(25, 180));
    }

    @Test void staffMayViewFloorPlanButCannotMoveTables() throws Exception {
        var staff = new User(2, "staff", "Staff", "STAFF", java.util.Set.of("pos.use"), 1L);
        assertThrows(SecurityException.class, () -> new TableLayoutService().move(staff, 1, 100, 100));
    }

    @Test void onlyAdminCanEditRolePermissions() {
        PermissionService service = new PermissionService();
        assertThrows(SecurityException.class, () -> service.save(
                new User(2, "staff", "Staff", "STAFF"), "MANAGER", java.util.Set.of("reports.view")));
    }

    @Test void profilePasswordChangeValidatesInputsBeforeDatabaseAccess() {
        var staff = new User(2, "staff", "Staff", "STAFF");
        assertThrows(IllegalArgumentException.class, () -> new AccountService().changeOwnPassword(staff, " ", "newpassword"));
        assertThrows(IllegalArgumentException.class, () -> new AccountService().changeOwnPassword(staff, "oldpassword", "short"));
    }
}
