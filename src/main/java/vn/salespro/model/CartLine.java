package vn.salespro.model;

import java.math.BigDecimal;

public record CartLine(Product product, int quantity, String note) {
  public BigDecimal total() {
    return product.price().multiply(BigDecimal.valueOf(quantity));
  }
}
