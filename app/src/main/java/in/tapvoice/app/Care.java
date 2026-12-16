package in.tapvoice.app;

import static in.tapvoice.app.MainActivity.*;

import android.app.*;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Care {
  final MainActivity a;
  CareLink link;
  String status = "Local only", incoming = "", hostIp = "", code = "", announcement = "";
  final ArrayList<String> history = new ArrayList<>();
  boolean waiting;
  TextView banner;
  int session;

  Care(MainActivity a) {
    this.a = a;
  }

  void log(String s) {
    history.add(
        0, new java.text.SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date()) + "   " + s);
    if (history.size() > 6) history.remove(6);
  }

  void close() {
    session++;
    if (link != null) link.close();
    link = null;
    waiting = false;
    announcement = "";
    incoming = "";
    code = "";
    status = "Local only";
    history.clear();
    a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  }

  boolean receiving() {
    return link != null && link.host;
  }

  void start(boolean host, String ip, String secret) {
    close();
    int generation = session;
    hostIp = ip;
    code = secret;
    status = host ? "Opening receiver…" : "Connecting…";
    link =
        new CareLink(
            host,
            secret,
            (type, msg) ->
                a.handler.post(
                    () -> {
                      if (generation == session) event(type, msg);
                    }));
    if (host) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    link.start(ip);
    a.show(3);
  }

  void event(String type, String msg) {
    status = msg;
    if (type.equals("ready"))
      status = receiving() ? "Ready for requests" : "Connected · Confirmed phrases shared";
    if (type.equals("request")) {
      incoming = msg;
      status = "New request";
      log("Received request");
      try {
        android.media.Ringtone tone =
            android.media.RingtoneManager.getRingtone(
                a,
                android.media.RingtoneManager.getDefaultUri(
                    android.media.RingtoneManager.TYPE_NOTIFICATION));
        if (tone != null) tone.play();
      } catch (Exception ignored) {
      }
    }
    if (type.equals("ack")) {
      waiting = false;
      status = "Caregiver · On my way";
      announcement = "On my way";
      log("Caregiver acknowledged");
    }
    if (type.equals("lost")) {
      if (waiting) {
        status = "Disconnected · No acknowledgement";
        announcement = "No acknowledgement. Connection lost.";
      } else if (!receiving()) announcement = "Caregiver disconnected";
      waiting = false;
      incoming = "";
      link = null;
      code = "";
      session++;
      if (a.mic == null) a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    if (a.page == 3) a.show(3);
    else if (a.page == 0) a.set(banner, status);
  }

  void send(String phrase) {
    if (link == null || link.host || !link.ready) return;
    if (!link.request(phrase)) {
      status = "Previous request pending · New phrase local only";
      announcement = "Previous request pending. New phrase local only.";
      a.set(banner, status);
      return;
    }
    waiting = true;
    status = "Waiting for caregiver";
    log("Request sent");
    a.set(banner, status);
    String id = link.pending;
    CareLink current = link;
    a.handler.postDelayed(
        () -> {
          if (link == current && waiting && id.equals(current.pending)) {
            status = "No reply yet · Check directly";
            announcement = "No reply yet";
            a.set(banner, status);
            if (a.page == 3) a.show(3);
          }
        },
        30000);
  }

  void receive() {
    new Thread(
            () -> {
              List<String> ips;
              try {
                ips = CareLink.addresses();
              } catch (Exception e) {
                ips = Collections.emptyList();
              }
              String[] list = ips.toArray(new String[0]);
              a.handler.post(
                  () -> {
                    if (a.page != 3 || !a.resumed || link != null) return;
                    if (list.length == 0) a.toast("Join a local Wi-Fi network first");
                    else if (list.length == 1) start(true, list[0], CareLink.token());
                    else
                      new AlertDialog.Builder(a)
                          .setTitle("Choose your Wi-Fi address")
                          .setItems(list, (d, i) -> start(true, list[i], CareLink.token()))
                          .show();
                  });
            },
            "LocalAddresses")
        .start();
  }

  void join() {
    LinearLayout box = a.box(false);
    box.setPadding(a.dp(20), 0, a.dp(20), 0);
    EditText ip = a.add(box, new EditText(a), 4);
    ip.setHint("Wi-Fi address, e.g. 192.168.1.5");
    ip.setSingleLine();
    EditText key = a.add(box, new EditText(a), 8);
    key.setHint("20-character pairing code");
    key.setSingleLine();
    key.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
    new AlertDialog.Builder(a)
        .setTitle("Connect to caregiver")
        .setView(box)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Share confirmed phrases",
            (d, i) -> {
              String secret =
                  key.getText().toString().replaceAll("[ -]", "").toUpperCase(Locale.ROOT);
              if (!secret.matches("[0-9A-F]{20}")) {
                a.toast("Enter all 20 characters");
                return;
              }
              start(false, ip.getText().toString().trim(), secret);
            })
        .show();
  }

  void page() {
    a.text(a.body, "Caregiver", 26, INK, true, 10);
    a.info(
        a.body,
        "Connect two phones on the same trusted Wi-Fi. Only confirmed phrases go to the paired"
            + " receiver.");
    LinearLayout card = a.panel(INK);
    a.text(
        card,
        link == null ? "PRIVATE SESSION" : receiving() ? "RECEIVER" : "SENDER",
        12,
        APRICOT,
        true,
        0);
    a.text(card, status, 21, WHITE, true, 8)
        .setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    if (link == null) {
      a.add(card, a.button("Receive requests", APRICOT, INK, this::receive), 16);
      a.add(card, a.button("Connect to caregiver", WHITE, INK, this::join), 9);
    } else {
      if (receiving()) {
        if (!link.ready) {
          a.infoLight(
              card, "Enter this address and code on the sender phone. Keep the code private.");
          a.text(card, hostIp, 22, WHITE, true, 10);
          a.text(card, code.replaceAll("(.{4})(?!$)", "$1 "), 17, APRICOT, true, 8)
              .setTextIsSelectable(true);
        } else if (!incoming.isEmpty()) {
          a.text(card, incoming, 27, WHITE, true, 12);
          a.add(
              card,
              a.button(
                  "Reply  ·  On my way",
                  APRICOT,
                  INK,
                  () -> {
                    if (link == null || !link.ready) return;
                    link.acknowledge();
                    incoming = "";
                    status = "Reply sent";
                    log("Replied · On my way");
                    a.show(3);
                  }),
              14);
        }
        a.infoLight(card, "Keep this screen open. Leaving the receiver ends pairing.");
      } else if (link.ready)
        a.add(card, a.button("Open phrase board", APRICOT, INK, () -> a.show(0)), 12);
      a.add(
          card,
          a.button(
              "Disconnect",
              0xff504943,
              WHITE,
              () -> {
                close();
                a.show(3);
              }),
          12);
    }
    LinearLayout help = a.panel(WHITE);
    a.text(help, "How to pair", 18, INK, true, 0);
    a.info(
        help,
        "1   On the caregiver phone, choose Receive requests.\n\n"
            + "2   On the speaker phone, choose Connect to caregiver and enter the details.\n\n"
            + "3   Confirm a phrase on Speak. The caregiver can reply once per request.");
    a.info(
        help,
        "One request at a time. Later phrases stay local until a reply. For routine requests only."
            + " Use another method for urgent needs.");
    if (!history.isEmpty()) {
      LinearLayout h = a.panel(WHITE);
      a.text(h, "This session", 17, INK, true, 0);
      for (String s : history) a.info(h, s);
    }
  }
}
