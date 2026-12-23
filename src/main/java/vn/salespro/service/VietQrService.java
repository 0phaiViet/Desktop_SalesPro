package vn.salespro.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import javafx.scene.image.WritableImage;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Builds and renders an EMVCo/NAPAS VietQR locally without a network request. */
public final class VietQrService {
    private static final int QR_SIZE = 420;

    private VietQrService() {}

    public static WritableImage createImage(SettingsService.BankQrConfig config, BigDecimal amount,
                                            String transferContent) throws WriterException {
        if (config == null || config.bankId() == null || !config.bankId().trim().matches("\\d{6}"))
            throw new IllegalStateException("Cấu hình BIN ngân hàng gồm đúng 6 chữ số trong Cài đặt nhà hàng.");
        if (config.accountNumber() == null || !config.accountNumber().trim().matches("[A-Za-z0-9]{1,19}"))
            throw new IllegalStateException("Cấu hình số tài khoản gồm 1–19 chữ hoặc số trong Cài đặt nhà hàng.");
        if (config.accountName() == null || config.accountName().isBlank())
            throw new IllegalStateException("Cấu hình tên chủ tài khoản trong Cài đặt nhà hàng trước.");
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0 || amount.precision() > 13)
            throw new IllegalArgumentException("Số tiền QR phải là số nguyên dương, tối đa 13 chữ số.");

        String memo = normalize(transferContent, 25);
        if (memo.isBlank()) throw new IllegalArgumentException("Nội dung chuyển khoản phải có từ 1 đến 25 ký tự chữ/số.");
        String accountName = normalize(config.accountName(), 25);
        if (accountName.isBlank()) throw new IllegalArgumentException("Tên chủ tài khoản không có ký tự hợp lệ để tạo QR.");

        String beneficiary = tlv("00", config.bankId().trim()) + tlv("01", config.accountNumber().trim());
        String merchantAccount = tlv("00", "A000000727") + tlv("01", beneficiary) + tlv("02", "QRIBFTTA");
        String payload = tlv("00", "01")
                + tlv("01", "12")
                + tlv("38", merchantAccount)
                + tlv("52", "0000")
                + tlv("53", "704")
                + tlv("54", amount.toBigIntegerExact().toString())
                + tlv("58", "VN")
                + tlv("59", accountName)
                + tlv("62", tlv("08", memo))
                + "6304";
        payload += String.format(Locale.ROOT, "%04X", crc16(payload));

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 3);
        var matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints);
        WritableImage image = new WritableImage(QR_SIZE, QR_SIZE);
        var pixels = image.getPixelWriter();
        for (int y = 0; y < QR_SIZE; y++) {
            for (int x = 0; x < QR_SIZE; x++) pixels.setArgb(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
        }
        return image;
    }

    private static String tlv(String id, String value) {
        int length = value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (length > 99) throw new IllegalArgumentException("Dữ liệu VietQR vượt độ dài trường cho phép.");
        return id + String.format(Locale.ROOT, "%02d", length) + value;
    }

    private static String normalize(String text, int maxLength) {
        String value = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9 ]", " ").trim().replaceAll(" +", " ");
        return value.length() > maxLength ? value.substring(0, maxLength).trim() : value;
    }

    private static int crc16(String text) {
        int crc = 0xFFFF;
        for (byte value : text.getBytes(java.nio.charset.StandardCharsets.US_ASCII)) {
            crc ^= (value & 0xFF) << 8;
            for (int bit = 0; bit < 8; bit++) crc = (crc & 0x8000) != 0 ? (crc << 1) ^ 0x1021 : crc << 1;
            crc &= 0xFFFF;
        }
        return crc;
    }
}
