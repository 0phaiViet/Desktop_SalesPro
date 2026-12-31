package vn.salespro.model;

import java.util.Set;

public record User(
    long id,
    String username,
    String fullName,
    String role,
    Set<String> permissions,
    Long restaurantId) {

  private static final Set<String> STAFF_RESTRICTED =
      Set.of(
          "menu.manage",
          "inventory.manage",
          "recipes.manage",
          "employees.manage",
          "accounts.manage",
          "suppliers.manage",
          "purchases.manage",
          "reports.view",
          "settings.manage",
          "assets.manage",
          "promotions.manage",
          "refunds.manage");

  private static final Set<String> ALL =
      Set.of(
          "dashboard.view",
          "pos.use",
          "discount.apply",
          "orders.view",
          "orders.cancel",
          "orders.transfer",
          "reservations.manage",
          "menu.manage",
          "tables.manage",
          "inventory.manage",
          "recipes.manage",
          "customers.manage",
          "employees.manage",
          "accounts.manage",
          "suppliers.manage",
          "purchases.manage",
          "reports.view",
          "settings.manage",
          "assets.manage",
          "promotions.manage",
          "shifts.manage",
          "invoices.view",
          "refunds.manage");

  public User {

    permissions = permissions == null ? Set.of() : Set.copyOf(permissions);
  }

  public User(long id, String username, String fullName, String role, Set<String> permissions) {

    this(id, username, fullName, role, permissions, null);
  }

  public User(long id, String username, String fullName, String role) {

    this(id, username, fullName, role, defaultPermissions(role), null);
  }

  public boolean hasPermission(String code) {
    return permissions.contains(code) && !isStaffRestrictedPermission(role, code);
  }

  public static boolean isStaffRestrictedPermission(String role, String code) {

    return "STAFF".equals(role) && STAFF_RESTRICTED.contains(code);
  }

  public boolean isSuperAdmin() {
    return "SUPER_ADMIN".equals(role);
  }

  public boolean canManage() {
    return isSuperAdmin() || "ADMIN".equals(role) || "MANAGER".equals(role);
  }

  private static Set<String> defaultPermissions(String role) {

    if ("ADMIN".equals(role)) return ALL;

    if ("MANAGER".equals(role)) {

      java.util.HashSet<String> grants = new java.util.HashSet<>(ALL);

      grants.remove("accounts.manage");

      grants.remove("settings.manage");

      return Set.copyOf(grants);
    }

    if ("STAFF".equals(role))
      return Set.of(
          "dashboard.view",
          "pos.use",
          "orders.view",
          "orders.transfer",
          "reservations.manage",
          "shifts.manage",
          "invoices.view");

    return Set.of();
  }
}
