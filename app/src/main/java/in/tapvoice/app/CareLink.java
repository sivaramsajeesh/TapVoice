package in.tapvoice.app;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** One peer per session. Fresh challenges bind each direction to this connection. */
final class CareLink implements Closeable {
  interface Events {
    void event(String type, String text);
  }

  volatile Events events;

  interface Transport extends Closeable {
    void open() throws IOException;

    InputStream input() throws IOException;

    OutputStream output() throws IOException;
  }

  Transport transport;
  boolean slides;
  volatile long lastRead;

  final String code;

  static String pin() {
    return String.format(Locale.ROOT, "%05d", random.nextInt(100000));
  }

  static boolean validPin(String digits) {
    return digits != null && digits.matches("[0-9]{5}");
  }

  private volatile String bluetoothError =
      "Bluetooth could not connect. Pair both phones in Android Settings, then start Receive"
          + " first.";
  private byte[] radioKey;

  // Only over authenticated, encrypted RFCOMM between bonded devices. One guess per listener.
  // The short matching code is never used as the encryption key.
  private void pairRadio(DataInputStream in) throws IOException {
    String version = "TapVoice-BT/1";
    bluetoothError = "Bluetooth handshake failed. Update both phones and start a fresh session.";
    out.writeUTF(version);
    out.flush();
    if (!version.equals(in.readUTF())) throw new IOException();
    String mismatch = "Bluetooth code did not match. Start Receive again for a new code.";
    byte[] fresh = new byte[32];
    if (host) {
      boolean ok = code.equals(in.readUTF());
      if (!ok) bluetoothError = mismatch;
      out.writeBoolean(ok);
      if (ok) {
        random.nextBytes(fresh);
        out.write(fresh);
      }
      out.flush();
      if (!ok) throw new IOException();
    } else {
      out.writeUTF(code);
      out.flush();
      if (!in.readBoolean()) {
        bluetoothError = mismatch;
        throw new IOException();
      }
      in.readFully(fresh);
    }
    radioKey = fresh;
  }

  final boolean host;
  final int port;
  final ExecutorService writer = Executors.newSingleThreadExecutor();
  volatile boolean closed, ready;
  volatile Socket socket;
  volatile ServerSocket server;
  volatile String pending = "";
  static final int PORT = 41713;
  static final String[] REPLIES = {
    "On my way", "I heard you", "Please repeat", "I cannot come right now"
  };
  private volatile String lastReply = "";
  private volatile boolean cancelling;
  private volatile Thread heartbeat;
  private static final String VERSION = "TapVoice/4";

  static boolean validId(String id) {
    return id.matches("[0-9A-F]{20}");
  }

  static final SecureRandom random = new SecureRandom();

  static String token() {
    byte[] bytes = new byte[10];
    random.nextBytes(bytes);
    StringBuilder b = new StringBuilder();
    for (byte v : bytes) b.append(String.format(Locale.US, "%02X", v & 255));
    return b.toString();
  }

  CareLink(boolean host, String code, Events events) {
    this(host, code, events, PORT);
  }

  CareLink(boolean host, String code, Events events, int port) {
    this.port = port;
    this.host = host;
    this.code = code;
    this.events = events;
  }

  static List<String> addresses() throws IOException {
    List<String> result = new ArrayList<>();
    for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
      for (InetAddress a : Collections.list(n.getInetAddresses()))
        if (a instanceof Inet4Address && a.isSiteLocalAddress()) result.add(a.getHostAddress());
    return result;
  }

  static InetAddress address(String ip) throws IOException {
    if (!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) throw new IOException();
    InetAddress a = InetAddress.getByName(ip);
    if (!a.isSiteLocalAddress() && !a.isLoopbackAddress()) throw new IOException();
    return a;
  }

  void start(String ip) {
    new Thread(
            () -> {
              try {
                if (transport != null) {
                  transport.open();
                } else {
                  InetAddress a = address(ip);
                  if (host) {
                    ServerSocket listener = new ServerSocket();
                    server = listener;
                    if (closed) {
                      listener.close();
                      return;
                    }
                    listener.setReuseAddress(true);
                    listener.bind(new InetSocketAddress(a, port), 1);
                    events.event("waiting", "Waiting for the other phone");
                    socket = listener.accept();
                    listener.close();
                  } else {
                    socket = new Socket();
                    if (closed) {
                      socket.close();
                      return;
                    }
                    socket.connect(new InetSocketAddress(a, port), 6000);
                  }
                  if (closed) {
                    socket.close();
                    return;
                  }
                  socket.setSoTimeout(8000);
                  socket.setTcpNoDelay(true);
                }
                if (closed) return;
                DataInputStream in =
                    new DataInputStream(
                        transport == null ? socket.getInputStream() : transport.input());
                out =
                    new DataOutputStream(
                        transport == null ? socket.getOutputStream() : transport.output());
                if (transport != null && validPin(code)) pairRadio(in);
                String mine = token();
                out.writeUTF(mine);
                out.flush();
                String other = in.readUTF();
                if (!other.matches("[0-9A-F]{20}")) throw new IOException();
                String salt = host ? mine + other : other + mine;
                sendKey = key(salt, host);
                SecretKey recv = key(salt, !host);
                String protocol = slides ? "TapVoice/Slides1" : VERSION;
                write(protocol);
                if (!read(in, recv).equals(protocol)) throw new IOException();
                if (closed) return;
                lastRead = System.nanoTime();
                bluetoothError = "Bluetooth disconnected. Start a fresh session on both phones.";
                ready = true;
                events.event("ready", "Connected");
                if (socket != null) socket.setSoTimeout(18000);
                heartbeat =
                    new Thread(
                        () -> {
                          while (!closed) {
                            try {
                              Thread.sleep(5000);
                            } catch (InterruptedException e) {
                              return;
                            }
                            if (System.nanoTime() - lastRead > 18000000000L) {
                              fail();
                              return;
                            }
                            queue("PING");
                          }
                        },
                        "CareHeartbeat");
                heartbeat.start();
                while (!closed) {
                  String msg = read(in, recv);
                  lastRead = System.nanoTime();
                  handle(msg);
                }
              } catch (Exception e) {
                fail();
              }
            },
            "CareSession")
        .start();
  }

  // Messages are authenticated before this state machine runs. Every terminal
  // response is bound to the active request. A reply racing a withdrawal wins
  // only when the receiver already sent the reply before seeing the withdrawal.
  synchronized void handle(String msg) throws IOException {
    if (closed || msg.equals("PING")) return;
    if (slides) {
      if (host && (msg.equals("NEXT") || msg.equals("PREVIOUS"))) events.event("slide", msg);
      else if (!host && msg.matches("[1-9][0-9]{0,5}/[1-9][0-9]{0,5}"))
        events.event("position", msg);
      else throw new IOException();
      return;
    }
    String[] f = msg.split(" ", 3);
    if (f.length < 2 || !validId(f[1])) throw new IOException();
    String kind = f[0], id = f[1];
    if (host) {
      if (kind.equals("REQ")
          && f.length == 3
          && pending.isEmpty()
          && f[2].length() <= 120
          && !f[2].trim().isEmpty()) {
        pending = id;
        queue("DELIVERED " + id);
        events.event("request", f[2]);
        return;
      }
      if (kind.equals("CANCEL") && f.length == 2) {
        if (id.equals(pending)) {
          pending = "";
          queue("CANCELLED " + id);
          events.event("cancelled", "Request withdrawn");
          return;
        }
        if (id.equals(lastReply)) return;
      }
      if (kind.equals("SEEN") && f.length == 2 && id.equals(lastReply)) {
        lastReply = "";
        events.event("seen", "Reply delivered");
        return;
      }
    } else if (kind.equals("ASK") && f.length == 3 && validQuestion(f[2])) {
      events.event("question", f[2]);
      return;
    } else if (id.equals(pending)) {
      if (kind.equals("DELIVERED") && f.length == 2) {
        events.event("delivered", "Delivered to caregiver phone");
        return;
      }
      if (kind.equals("CANCELLED") && f.length == 2 && cancelling) {
        pending = "";
        cancelling = false;
        events.event("cancelled", "Request withdrawn");
        return;
      }
      if (kind.equals("TEXT") && f.length == 3 && validQuestion(f[2])) {
        queue("SEEN " + id);
        pending = "";
        cancelling = false;
        events.event("custom", f[2]);
        return;
      }
      if (kind.equals("ACK") && f.length == 3 && f[2].matches("[0-3]")) {
        queue("SEEN " + id);
        pending = "";
        cancelling = false;
        events.event("ack", REPLIES[Integer.parseInt(f[2])]);
        return;
      }
    }
    throw new IOException("Unexpected care session message");
  }

  SecretKey key(String salt, boolean fromHost) throws GeneralSecurityException {
    Mac h = Mac.getInstance("HmacSHA256");
    h.init(
        new SecretKeySpec(
            radioKey != null ? radioKey : code.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return new SecretKeySpec(
        Arrays.copyOf(h.doFinal((salt + fromHost).getBytes(StandardCharsets.UTF_8)), 16), "AES");
  }

  DataOutputStream out;
  SecretKey sendKey;
  long sent, received;

  static Cipher cipher(int mode, SecretKey key, long seq) throws GeneralSecurityException {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(
        mode,
        key,
        new GCMParameterSpec(128, java.nio.ByteBuffer.allocate(12).putInt(1).putLong(seq).array()));
    return c;
  }

  void write(String s) throws Exception {
    byte[] b =
        cipher(Cipher.ENCRYPT_MODE, sendKey, sent++).doFinal(s.getBytes(StandardCharsets.UTF_8));
    out.writeInt(b.length);
    out.write(b);
    out.flush();
  }

  String read(DataInputStream in, SecretKey k) throws Exception {
    int len = in.readInt();
    if (len < 16 || len > 1024) throw new IOException();
    byte[] b = new byte[len];
    in.readFully(b);
    return new String(
        cipher(Cipher.DECRYPT_MODE, k, received++).doFinal(b), StandardCharsets.UTF_8);
  }

  void queue(String s) {
    if (closed) return;
    try {
      writer.execute(
          () -> {
            try {
              write(s);
            } catch (Exception e) {
              fail();
            }
          });
    } catch (RejectedExecutionException ignored) {
    }
  }

  static boolean validQuestion(String q) {
    return q != null
        && !q.trim().isEmpty()
        && q.length() <= 160
        && !q.matches("(?s).*[\\p{Cc}\\u202a-\\u202e\\u2066-\\u2069].*");
  }

  synchronized boolean ask(String q) {
    if (!host || slides || closed || !ready || !pending.isEmpty() || !validQuestion(q))
      return false;
    queue("ASK " + token() + " " + q.trim());
    return true;
  }

  synchronized boolean request(String text) {
    if (slides
        || host
        || !ready
        || !pending.isEmpty()
        || text == null
        || text.trim().isEmpty()
        || text.length() > 120) return false;
    pending = token();
    queue("REQ " + pending + " " + text);
    return true;
  }

  synchronized boolean withdraw() {
    if (host || !ready || pending.isEmpty() || cancelling) return false;
    cancelling = true;
    queue("CANCEL " + pending);
    return true;
  }

  void acknowledge() {
    reply(0);
  }

  synchronized boolean respond(String id, String text) {
    if (!host
        || slides
        || !ready
        || closed
        || pending.isEmpty()
        || !pending.equals(id)
        || !validQuestion(text)) return false;
    lastReply = pending;
    pending = "";
    queue("TEXT " + id + " " + text.trim());
    return true;
  }

  synchronized boolean reply(int index) {
    if (!host || !ready || pending.isEmpty() || index < 0 || index >= REPLIES.length) return false;
    lastReply = pending;
    pending = "";
    queue("ACK " + lastReply + " " + index);
    return true;
  }

  synchronized void fail() {
    if (!closed) {
      close();
      events.event(
          "lost",
          transport == null ? "Disconnected. Check Wi-Fi or try Bluetooth." : bluetoothError);
    }
  }

  public synchronized void close() {
    closed = true;
    ready = false;
    try {
      if (transport != null) transport.close();
    } catch (IOException ignored) {
    }
    if (heartbeat != null) heartbeat.interrupt();
    writer.shutdownNow();
    try {
      if (socket != null) socket.close();
    } catch (IOException ignored) {
    }
    try {
      if (server != null) server.close();
    } catch (IOException ignored) {
    }
  }
}
