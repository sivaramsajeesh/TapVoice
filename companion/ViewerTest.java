package in.tapvoice.app;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.*;
import org.apache.pdfbox.pdmodel.*;

public class ViewerTest {
  static void check(boolean ok) {
    if (!ok) throw new AssertionError();
  }

  public static void main(String[] args) throws Exception {
    File folder = Files.createTempDirectory("slides").toFile();
    File file = new File(folder, "slides.pdf");
    try (PDDocument d = new PDDocument()) {
      d.addPage(new PDPage());
      d.addPage(new PDPage());
      d.save(file);
    }
    for (String n : new String[] {"01", "02"})
      javax.imageio.ImageIO.write(
          new BufferedImage(64, 40, 1), "png", new File(folder, n + ".png"));
    for (File f : new File[] {file, folder})
      try (Viewer.Deck d = new Viewer.Deck(f)) {
        check(d.render() != null);
        check(d.move("PREVIOUS").equals("1/2"));
        check(d.move("NEXT").equals("2/2"));
        check(d.move("NEXT").equals("2/2"));
        check(d.render() != null);
      }
    String key = CareLink.token();
    BlockingQueue<String> q = new LinkedBlockingQueue<>();
    try (CareLink host = new CareLink(true, key, (t, m) -> q.add(t + m), 0)) {
      host.slides = true;
      host.start("127.0.0.1");
      check(q.poll(4, TimeUnit.SECONDS).startsWith("waiting"));
      try (CareLink client =
          new CareLink(false, key, (t, m) -> q.add(t + m), host.server.getLocalPort())) {
        client.slides = true;
        client.start("127.0.0.1");
        for (int i = 0; i < 2; i++) check(q.poll(4, TimeUnit.SECONDS).startsWith("ready"));
        check(!client.request("hello"));
        client.queue("NEXT");
        check("slideNEXT".equals(q.poll(4, TimeUnit.SECONDS)));
        host.queue("2/2");
        check("position2/2".equals(q.poll(4, TimeUnit.SECONDS)));
        client.queue("INVALID");
        check(q.poll(4, TimeUnit.SECONDS).startsWith("lost"));
      }
    }
    System.out.println(
        "PASS PDF, images, boundaries, encrypted slide navigation, invalid command disconnect");
  }
}
