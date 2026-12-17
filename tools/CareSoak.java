package in.tapvoice.app;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

/** Optional desktop soak test using the production protocol over loopback. No real user data. */
public final class CareSoak {
  static final BlockingQueue<String> receiver = new LinkedBlockingQueue<>(),
      sender = new LinkedBlockingQueue<>();
  static int replies, cancelled, sessions;
  static long slowest;

  static void expect(BlockingQueue<String> q, String expected) throws Exception {
    String actual = q.poll(10, TimeUnit.SECONDS);
    if (!expected.equals(actual))
      throw new AssertionError("Expected " + expected + ", received " + actual);
  }

  static void check(boolean ok) {
    if (!ok) throw new AssertionError("Unexpected request state");
  }

  static void report(String phase) {
    System.out.println(
        Instant.now()
            + " "
            + phase
            + " sessions="
            + sessions
            + " replies="
            + replies
            + " withdrawals="
            + cancelled
            + " maxRoundtripMs="
            + slowest);
  }

  public static void main(String[] args) throws Exception {
    long duration = Long.parseLong(args[0]) * 1000L, interval = Long.parseLong(args[1]) * 1000L;
    if (duration < 1000 || interval < 1000) throw new IllegalArgumentException();
    long start = System.nanoTime(), end = start + duration * 1000000L;
    String[] phrases = {
      "Please wait", "Please repeat", "അതെ", "हाँ", "Could you come closer?", "A short break"
    };
    while (System.nanoTime() < end) {
      String key = CareLink.token();
      try (CareLink host = new CareLink(true, key, (t, m) -> receiver.add(t + " " + m), 41714);
          CareLink client = new CareLink(false, key, (t, m) -> sender.add(t + " " + m), 41714)) {
        host.start("127.0.0.1");
        expect(receiver, "waiting Waiting for the other phone");
        client.start("127.0.0.1");
        expect(receiver, "ready Connected");
        expect(sender, "ready Connected");
        sessions++;
        report("paired");
        for (int n = 0; n < 120 && System.nanoTime() < end; n++) {
          long now = System.nanoTime();
          String text = phrases[n % phrases.length];
          check(client.request(text));
          check(!client.request("Duplicate"));
          expect(receiver, "request " + text);
          expect(sender, "delivered Delivered to caregiver phone");
          if (n % 5 == 4) {
            check(client.withdraw());
            expect(receiver, "cancelled Request withdrawn");
            expect(sender, "cancelled Request withdrawn");
            check(!host.reply(0));
            cancelled++;
          } else {
            int k = n % 4;
            check(host.reply(k));
            check(!host.reply(k));
            expect(sender, "ack " + CareLink.REPLIES[k]);
            expect(receiver, "seen Reply delivered");
            replies++;
          }
          check(host.pending.isEmpty() && client.pending.isEmpty());
          slowest = Math.max(slowest, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - now));
          if (n % 10 == 0) report("ok");
          long pause = Math.min(interval, TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime()));
          if (pause > 0) Thread.sleep(pause);
        }
        client.close();
        expect(receiver, "lost Connection ended. Check Wi-Fi and pair again.");
      }
    }
    report("passed");
  }
}
