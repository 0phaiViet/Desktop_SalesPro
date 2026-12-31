package vn.salespro.model;

import java.math.BigDecimal;

public record Product(
    long id,
    String name,
    String category,
    BigDecimal price,
    boolean available,
    String description,
    String imagePath) {

  public Product(long id, String name, String category, BigDecimal price, boolean available) {
    this(id, name, category, price, available, "", "");
  }
}
