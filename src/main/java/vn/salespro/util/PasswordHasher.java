package vn.salespro.util;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {

  private static final int ITERATIONS = 210_000;

  private PasswordHasher() {}

  public static String hash(String password) {
    try {
      byte[] salt = new byte[16];
      new SecureRandom().nextBytes(salt);
      byte[] derived = derive(password, salt, ITERATIONS);
      return "pbkdf2$"
          + ITERATIONS
          + "$"
          + Base64.getEncoder().encodeToString(salt)
          + "$"
          + Base64.getEncoder().encodeToString(derived);

    } catch (Exception e) {
      throw new IllegalStateException("Không thể mã hóa mật khẩu", e);
    }
  }

  public static boolean verify(String password, String stored) {
    try {
      String[] p = stored.split("\\$", -1);
      if (p.length != 4 || !p[0].equals("pbkdf2")) return false;
      byte[] salt = Base64.getDecoder().decode(p[2]);
      byte[] expected = Base64.getDecoder().decode(p[3]);
      return MessageDigest.isEqual(expected, derive(password, salt, Integer.parseInt(p[1])));

    } catch (Exception e) {
      return false;
    }
  }

  private static byte[] derive(String password, byte[] salt, int rounds) throws Exception {
    PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, rounds, 256);
    try {
      return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();

    } finally {
      spec.clearPassword();
    }
  }
}
