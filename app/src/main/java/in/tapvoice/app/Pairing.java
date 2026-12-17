package in.tapvoice.app;

import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.util.*;

/** The reader accepts a private IPv4 endpoint and temporary key only. Never opens URLs. */
final class Pairing {
  final String ip, code;
  final boolean slides;

  int port() {
    return ip.contains(":") ? Integer.parseInt(ip.split(":")[1]) : CareLink.PORT;
  }

  String address() {
    return ip.split(":")[0];
  }

  Pairing(String ip, String code) {
    this(ip, code, false);
  }

  Pairing(String ip, String code, boolean slides) {
    this.slides = slides;
    this.ip = ip;
    this.code = code;
  }

  String payload() {
    return (slides ? "TAPVOICE-S|" : "TAPVOICE-2|") + ip + "|" + code;
  }

  static Pairing parse(String text) {
    if (text == null || text.length() > 56) return null;
    String[] parts = text.split("[|]", -1);
    if (parts.length != 3
        || (!parts[0].equals("TAPVOICE-2") && !parts[0].equals("TAPVOICE-S"))
        || !CareLink.validId(parts[2])) return null;
    String[] ep = parts[1].split(":", -1);
    if (ep.length > 2
        || ep.length == 2 && (!ep[1].matches("[1-9][0-9]{0,4}") || Integer.parseInt(ep[1]) > 65535))
      return null;
    String[] octets = ep[0].split("[.]", -1);
    if (octets.length != 4) return null;
    int[] a = new int[4];
    for (int i = 0; i < 4; i++) {
      if (!octets[i].matches("0|[1-9][0-9]{0,2}")) return null;
      a[i] = Integer.parseInt(octets[i]);
      if (a[i] > 255) return null;
    }
    if (!(a[0] == 10 || a[0] == 172 && a[1] >= 16 && a[1] < 32 || a[0] == 192 && a[1] == 168))
      return null;
    return new Pairing(parts[1], parts[2], parts[0].equals("TAPVOICE-S"));
  }

  int[] pixels(int size) throws WriterException {
    BitMatrix bits =
        new QRCodeWriter()
            .encode(
                payload(),
                BarcodeFormat.QR_CODE,
                size,
                size,
                Collections.singletonMap(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
    int[] data = new int[size * size];
    for (int y = 0; y < size; y++)
      for (int x = 0; x < size; x++) data[y * size + x] = bits.get(x, y) ? 0xff141311 : 0xffffffff;
    return data;
  }

  static Pairing decode(int[] pixels, int w, int h) {
    try {
      RGBLuminanceSource source = new RGBLuminanceSource(w, h, pixels);
      return parse(
          new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText());
    } catch (ReaderException | IllegalArgumentException ex) {
      return null;
    }
  }
}
