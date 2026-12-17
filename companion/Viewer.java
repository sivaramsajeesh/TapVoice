package in.tapvoice.app;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Arrays;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.rendering.PDFRenderer;

public class Viewer {
  static final class Deck implements Closeable {
    PDDocument pdf;
    File[] files;
    int page, count;

    Deck(File file) throws IOException {
      if (file.isDirectory()) {
        files = file.listFiles(f -> f.isFile() && f.getName().matches("(?i).*\\.(png|jpe?g)"));
        if (files == null || files.length == 0)
          throw new IOException("Choose a folder containing JPEG or PNG images.");
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        count = files.length;
      } else {
        pdf = Loader.loadPDF(file);
        count = pdf.getNumberOfPages();
        if (count == 0) {
          close();
          throw new IOException("No slides");
        }
      }
    }

    BufferedImage render() throws IOException {
      if (pdf == null) {
        BufferedImage image = ImageIO.read(files[page]);
        if (image == null) throw new IOException("Cannot read this image");
        return image;
      }
      org.apache.pdfbox.pdmodel.common.PDRectangle size = pdf.getPage(page).getCropBox();
      return new PDFRenderer(pdf)
          .renderImage(page, Math.min(3f, 2200f / Math.max(size.getWidth(), size.getHeight())));
    }

    String move(String command) {
      if (command.equals("NEXT")) page = Math.min(page + 1, count - 1);
      if (command.equals("PREVIOUS")) page = Math.max(0, page - 1);
      return (page + 1) + "/" + count;
    }

    public void close() throws IOException {
      if (pdf != null) pdf.close();
    }
  }

  final JFrame frame = new JFrame("TapVoice  /  Presentation");
  final JPanel bar = new JPanel();
  final JLabel status = new JLabel("Local slides"), qr = new JLabel();
  final Deck deck;
  BufferedImage slide;
  CareLink link;
  String state = "Offline";
  boolean full;
  final JPanel canvas =
      new JPanel() {
        protected void paintComponent(Graphics g) {
          super.paintComponent(g);
          if (slide == null) return;
          double k =
              Math.min(
                  (double) getWidth() / slide.getWidth(), (double) getHeight() / slide.getHeight());
          int w = (int) (slide.getWidth() * k), h = (int) (slide.getHeight() * k);
          ((Graphics2D) g)
              .setRenderingHint(
                  RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
          g.drawImage(slide, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
        }
      };

  void button(String title, Runnable fn) {
    JButton b = new JButton(title);
    b.addActionListener(e -> fn.run());
    bar.add(b);
  }

  void move(String cmd) {
    int original = deck.page;
    String pos = deck.move(cmd);
    try {
      if (original != deck.page || slide == null) slide = deck.render();
      canvas.repaint();
    } catch (IOException | RuntimeException ex) {
      deck.page = original;
      status.setText("Slide unavailable");
      return;
    }
    status.setText(state + "    " + pos);
    if (link != null && link.ready) link.queue(pos);
  }

  void stop() {
    if (link != null) link.close();
    link = null;
    qr.setIcon(null);
    qr.setVisible(false);
    state = "Offline";
    move("");
  }

  void pair() {
    stop();
    try {
      String[] ips = CareLink.addresses().toArray(new String[0]);
      if (ips.length == 0) throw new IOException();
      String ip =
          ips.length == 1
              ? ips[0]
              : (String)
                  JOptionPane.showInputDialog(
                      frame,
                      "Trusted Wi-Fi address",
                      "Pair",
                      JOptionPane.PLAIN_MESSAGE,
                      null,
                      ips,
                      ips[0]);
      if (ip == null) return;
      String key = CareLink.token();
      link =
          new CareLink(
              true,
              key,
              (t, m) ->
                  SwingUtilities.invokeLater(
                      () -> {
                        if (link == null || !link.code.equals(key)) return;
                        if (t.equals("waiting")) {
                          try {
                            int n = 304;
                            BufferedImage image =
                                new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
                            image.setRGB(
                                0,
                                0,
                                n,
                                n,
                                new Pairing(ip + ":" + link.server.getLocalPort(), key, true)
                                    .pixels(n),
                                0,
                                n);
                            qr.setIcon(new ImageIcon(image));
                            qr.setVisible(true);
                            state = "Scan in Control · 3 min";
                            move("");
                          } catch (Exception e) {
                            stop();
                          }
                        } else if (t.equals("ready")) {
                          qr.setVisible(false);
                          qr.setIcon(null);
                          state = "Connected";
                          move("");
                        } else if (t.equals("slide")) move(m);
                        else if (t.equals("lost")) {
                          stop();
                          status.setText("Disconnected · Pair again");
                        }
                      }),
              0);
      link.slides = true;
      link.start(ip);
      Timer timer =
          new Timer(
              180000,
              e -> {
                if (link != null && link.code.equals(key) && !link.ready) stop();
              });
      timer.setRepeats(false);
      timer.start();
    } catch (Exception e) {
      status.setText("Join trusted local Wi-Fi to pair");
    }
  }

  void fullscreen() {
    full = !full;
    bar.setVisible(!full);
    frame.getGraphicsConfiguration().getDevice().setFullScreenWindow(full ? frame : null);
  }

  Viewer(Deck d) {
    deck = d;
    frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    frame.addWindowListener(
        new WindowAdapter() {
          public void windowClosing(WindowEvent e) {
            stop();
            try {
              deck.close();
            } catch (IOException ignored) {
            }
          }
        });
    button("Previous", () -> move("PREVIOUS"));
    button("Next", () -> move("NEXT"));
    button("Pair phone", this::pair);
    button("Disconnect", this::stop);
    button("Full screen", this::fullscreen);
    bar.add(status);
    bar.setBackground(new Color(0xfff7ed));
    canvas.setBackground(Color.BLACK);
    frame.add(bar, BorderLayout.NORTH);
    frame.add(canvas);
    frame.add(qr, BorderLayout.EAST);
    KeyboardFocusManager.getCurrentKeyboardFocusManager()
        .addKeyEventDispatcher(
            e -> {
              if (e.getID() != KeyEvent.KEY_PRESSED || !frame.isActive()) return false;
              switch (e.getKeyCode()) {
                case KeyEvent.VK_ESCAPE:
                  if (full) fullscreen();
                  return true;
                case KeyEvent.VK_RIGHT:
                  move("NEXT");
                  return true;
                case KeyEvent.VK_LEFT:
                  move("PREVIOUS");
                  return true;
                default:
                  return false;
              }
            });
    frame.setSize(1080, 720);
    frame.setLocationRelativeTo(null);
    frame.setVisible(true);
    move("");
  }

  public static void main(String[] args) {
    SwingUtilities.invokeLater(
        () -> {
          JFileChooser picker = new JFileChooser();
          picker.setDialogTitle("Open a local PDF or select a folder of PNG or JPEG slides");
          picker.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
          picker.setFileFilter(
              new javax.swing.filechooser.FileNameExtensionFilter("PDF or image folder", "pdf"));
          if (picker.showOpenDialog(null) == JFileChooser.APPROVE_OPTION)
            try {
              new Viewer(new Deck(picker.getSelectedFile()));
            } catch (Exception e) {
              JOptionPane.showMessageDialog(
                  null, "Could not open this deck. Choose an unencrypted PDF or an image folder.");
            }
        });
  }
}
