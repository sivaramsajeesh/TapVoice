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
  boolean waiting, withdrawing, delivered;
  String outgoing = "";
  Button withdrawButton;
  static final String[][] LOCAL_REPLIES = {
    CareLink.REPLIES,
    {"मैं आ रहा हूँ", "मैंने आपकी बात सुन ली", "कृपया फिर से कहें", "मैं अभी नहीं आ सकता"},
    {"ഞാൻ വരുന്നു", "ഞാൻ കേട്ടു", "വീണ്ടും പറയൂ", "എനിക്ക് ഇപ്പോൾ വരാൻ കഴിയില്ല"},
    {"நான் வருகிறேன்", "நான் கேட்டேன்", "மீண்டும் சொல்லுங்கள்", "இப்போது என்னால் வர முடியாது"}
  };
  int replyIndex = -1;

  void clearRequest() {
    waiting = false;
    withdrawing = false;
    delivered = false;
    outgoing = "";
  }

  void update() {
    if (a.page == 3) a.show(3);
    else if (a.page == 0) {
      a.set(banner, status);
      if (withdrawButton != null)
        withdrawButton.setVisibility(waiting && !withdrawing ? View.VISIBLE : View.GONE);
    }
  }

  void withdraw() {
    if (link == null || !waiting || withdrawing) return;
    if (link.withdraw()) {
      withdrawing = true;
      status = "Withdrawing request…";
      update();
    }
  }

  void reply(int i) {
    if (link == null || !link.reply(i)) return;
    incoming = "";
    status = "Sending reply…";
    log("Reply selected");
    update();
  }

  void scanned(String value) {
    Pairing data = Pairing.parse(value);
    if (data == null) {
      a.toast("Invalid pairing code");
      return;
    }
    new AlertDialog.Builder(a)
        .setTitle("Share confirmed phrases?")
        .setMessage(
            "Connect to " + data.ip + " for this session. Only pair with a caregiver you trust.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Connect",
            (d, i) -> {
              if (a.page == 3 && link == null) start(false, data.ip, data.code);
            })
        .show();
  }

  void qr(LinearLayout card) {
    try {
      int size = 512;
      android.graphics.Bitmap b =
          android.graphics.Bitmap.createBitmap(
              new Pairing(hostIp, code).pixels(size),
              size,
              size,
              android.graphics.Bitmap.Config.ARGB_8888);
      ImageView img = a.add(card, new ImageView(a), 10);
      img.setImageBitmap(b);
      img.setContentDescription("Temporary pairing code. Manual details below.");
      img.getLayoutParams().height = a.dp(218);
      img.setScaleType(ImageView.ScaleType.FIT_CENTER);
    } catch (Exception e) {
      a.infoLight(card, "Use the manual details below.");
    }
  }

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
    clearRequest();
    replyIndex = -1;
    announcement = "";
    incoming = "";
    code = "";
    status = "Local only";
    history.clear();
    a.getWindow()
        .clearFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SECURE);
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
    if (host) {
      a.getWindow()
          .addFlags(
              WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                  | WindowManager.LayoutParams.FLAG_SECURE);
      a.handler.postDelayed(
          () -> {
            if (generation == session && receiving() && !link.ready) {
              close();
              status = "Pairing code expired. Tap Receive for a new one.";
              update();
            }
          },
          180000);
    }
    link.start(ip);
    a.show(3);
  }

  void event(String type, String msg) {
    status = msg;
    if (type.equals("lost") || type.equals("ready") && !receiving())
      a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    if (type.equals("delivered")) {
      delivered = true;
      status = withdrawing ? "Withdrawing request…" : "Delivered · Awaiting a reply";
      log("Delivered to phone");
    }
    if (type.equals("cancelled")) {
      boolean sender = !receiving();
      clearRequest();
      incoming = "";
      log("Request withdrawn");
      if (sender) {
        announcement = "Request withdrawn";
        replyIndex = -1;
      }
    }
    if (type.equals("seen")) log("Reply delivered");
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
      clearRequest();
      replyIndex = Arrays.asList(CareLink.REPLIES).indexOf(msg);
      announcement = replyIndex >= 0 ? LOCAL_REPLIES[a.language][replyIndex] : msg;
      status = "Caregiver · " + announcement;
      log("Caregiver acknowledged");
    }
    if (type.equals("lost")) {
      replyIndex = -1;
      if (waiting) {
        status = "Disconnected · No acknowledgement";
        announcement = "No acknowledgement. Connection lost.";
      } else if (!receiving()) announcement = "Caregiver disconnected";
      clearRequest();
      incoming = "";
      link = null;
      code = "";
      session++;
      if (a.mic == null) a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    update();
  }

  void send(String phrase) {
    if (link == null || link.host || !link.ready) {
      if (link != null && !link.host) {
        status = "Not connected · Phrase stayed local";
        update();
      }
      return;
    }
    if (waiting) {
      status = "Previous request pending · New phrase local only";
      replyIndex = -1;
      announcement = "Previous request pending. New phrase local only.";
      update();
      return;
    }
    if (!link.request(phrase)) {
      status = "Previous request pending · New phrase local only";
      announcement = "Previous request pending. New phrase local only.";
      a.set(banner, status);
      return;
    }
    waiting = true;
    delivered = false;
    withdrawing = false;
    outgoing = phrase;
    status = "Sending to caregiver…";
    log("Request queued");
    update();
    String id = link.pending;
    CareLink current = link;
    a.handler.postDelayed(
        () -> {
          if (link == current && waiting && id.equals(current.pending)) {
            status =
                delivered
                    ? "No reply yet · Check directly"
                    : "Delivery unconfirmed · Check directly";
            replyIndex = -1;
            announcement = "No reply yet";
            update();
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
    ip.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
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
              String addr = ip.getText().toString().trim();
              if (Pairing.parse(new Pairing(addr, secret).payload()) == null) {
                a.toast("Enter a local Wi-Fi address");
                return;
              }
              start(false, addr, secret);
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
      a.add(
          card,
          a.button(
              "Scan caregiver QR",
              WHITE,
              INK,
              () ->
                  a.startActivityForResult(new android.content.Intent(a, ScanActivity.class), 37)),
          9);
      a.add(card, a.button("Enter details manually", 0xff504943, WHITE, this::join), 9);
    } else {
      if (receiving()) {
        if (!link.ready) {
          if (link.server != null && link.server.isBound()) qr(card);
          a.infoLight(
              card, "Scan from the other phone or enter these details. Code expires in 3 minutes.");
          a.text(card, hostIp, 22, WHITE, true, 10);
          a.text(card, code.replaceAll("(.{4})(?!$)", "$1 "), 17, APRICOT, true, 8)
              .setTextIsSelectable(true);
        } else if (!incoming.isEmpty()) {
          a.text(card, incoming, 27, WHITE, true, 12);
          for (int k = 0; k < CareLink.REPLIES.length; k++) {
            int index = k;
            a.add(
                card,
                a.button(CareLink.REPLIES[k], k == 0 ? APRICOT : WHITE, INK, () -> reply(index)),
                10);
          }
        }
        a.infoLight(card, "Keep this screen open. Leaving the receiver ends pairing.");
      } else if (link.ready) {
        if (waiting) {
          a.text(card, outgoing, 21, WHITE, true, 10);
          if (!withdrawing)
            a.add(card, a.button("Withdraw request", WHITE, INK, this::withdraw), 12);
        }
        a.add(card, a.button("Open phrase board", APRICOT, INK, () -> a.show(0)), 12);
      }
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
            + "2   On the speaker phone, choose Scan caregiver QR and confirm sharing.\n\n"
            + "3   Confirm a phrase on Speak. Delivered means it reached the phone. Wait for a"
            + " personal reply.");
    a.info(
        help,
        "Use version 1.4 on both phones. One request at a time. Later phrases stay local until a"
            + " reply. For routine requests only. Use another method for urgent needs.");
    if (!history.isEmpty()) {
      LinearLayout h = a.panel(WHITE);
      a.text(h, "This session", 17, INK, true, 0);
      for (String s : history) a.info(h, s);
    }
  }
}
