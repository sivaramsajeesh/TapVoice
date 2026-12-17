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

  final Events events;
  final String code;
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
  private static final String VERSION = "TapVoice/2";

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
                DataInputStream in = new DataInputStream(socket.getInputStream());
                out = new DataOutputStream(socket.getOutputStream());
                String mine = token();
                out.writeUTF(mine);
                out.flush();
                String other = in.readUTF();
                if (!other.matches("[0-9A-F]{20}")) throw new IOException();
                String salt = host ? mine + other : other + mine;
                sendKey = key(salt, host);
                SecretKey recv = key(salt, !host);
                write(VERSION);
                if (!read(in, recv).equals(VERSION)) throw new IOException();
                ready = true;
                events.event("ready", "Connected");
                socket.setSoTimeout(18000);
                heartbeat =
                    new Thread(
                        () -> {
                          while (!closed) {
                            try {
                              Thread.sleep(5000);
                            } catch (InterruptedException e) {
                              return;
                            }
                            queue("PING");
                          }
                        },
                        "CareHeartbeat");
                heartbeat.start();
                while (!closed) {
                  String msg = read(in, recv);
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
    h.init(new SecretKeySpec(code.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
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

  synchronized boolean request(String text) {
    if (host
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
      events.event("lost", "Connection ended. Check Wi-Fi and pair again.");
    }
  }

  public synchronized void close() {
    closed = true;
    ready = false;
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
