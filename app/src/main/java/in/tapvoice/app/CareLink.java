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
  final ExecutorService writer = Executors.newSingleThreadExecutor();
  volatile boolean closed, ready;
  volatile Socket socket;
  volatile ServerSocket server;
  volatile String pending = "";
  static final int PORT = 41713;
  static final SecureRandom random = new SecureRandom();

  static String token() {
    byte[] bytes = new byte[10];
    random.nextBytes(bytes);
    StringBuilder b = new StringBuilder();
    for (byte v : bytes) b.append(String.format(Locale.US, "%02X", v & 255));
    return b.toString();
  }

  CareLink(boolean host, String code, Events events) {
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
                  listener.bind(new InetSocketAddress(a, PORT), 1);
                  events.event("waiting", "Waiting for the other phone");
                  socket = listener.accept();
                  listener.close();
                } else {
                  socket = new Socket();
                  if (closed) {
                    socket.close();
                    return;
                  }
                  socket.connect(new InetSocketAddress(a, PORT), 6000);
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
                write("HELLO");
                if (!read(in, recv).equals("HELLO")) throw new IOException();
                ready = true;
                events.event("ready", "Connected");
                socket.setSoTimeout(18000);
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
                        "CareHeartbeat")
                    .start();
                while (!closed) {
                  String msg = read(in, recv);
                  if (msg.equals("PING")) continue;
                  if (host && msg.startsWith("REQ ") && msg.length() > 25 && pending.isEmpty()) {
                    pending = msg.substring(4, 24);
                    events.event("request", msg.substring(25));
                  } else if (!host && !pending.isEmpty() && msg.equals("ACK " + pending)) {
                    pending = "";
                    events.event("ack", "On my way");
                  } else throw new IOException();
                }
              } catch (Exception e) {
                fail();
              }
            },
            "CareSession")
        .start();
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

  boolean request(String text) {
    if (host || !ready || !pending.isEmpty()) return false;
    pending = token();
    queue("REQ " + pending + " " + text);
    return true;
  }

  void acknowledge() {
    if (!host || !ready || pending.isEmpty()) return;
    String id = pending;
    pending = "";
    queue("ACK " + id);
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
