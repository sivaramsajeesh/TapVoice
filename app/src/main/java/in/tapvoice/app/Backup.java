package in.tapvoice.app;

import android.app.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import org.json.*;

final class Backup {
  static final String BOARD = "(en|hi|ml|ta)(_b[12]_)?";
  static final String RH =
      "rhythm\\.profile\\.(Desk|Counter|Other|Tray)(\\.[1-5])?\\." + BOARD + "\\.[0-9]{1,3}";

  static boolean allowed(String k) {
    return k.matches(
        BOARD
            + "[0-5]|pin\\."
            + BOARD
            + "|"
            + RH
            + "|concept[.][0-3][.][0-7]|shortcuts|readScan|learnChoices|large|voice|paired|shortSetup|haptic|fastSend|mode|board|lang|speed|window|movement|timerPattern");
  }

  static JSONObject export(SharedPreferences p) throws Exception {
    JSONObject data = new JSONObject();
    for (Map.Entry<String, ?> entry : p.getAll().entrySet())
      if (allowed(entry.getKey())) data.put(entry.getKey(), entry.getValue());
    if (data.length() == 0) data.put("board", 0);
    return new JSONObject().put("tapvoice", 2).put("settings", data);
  }

  static Map<String, Object> validate(JSONObject root) throws Exception {
    if (!Integer.valueOf(2).equals(root.get("tapvoice"))
            && !Integer.valueOf(1).equals(root.get("tapvoice"))
        || root.length() != 2) throw new IOException();
    JSONObject data = root.getJSONObject("settings");
    Map<String, Object> values = new HashMap<>();
    for (Iterator<String> it = data.keys(); it.hasNext(); ) {
      String k = it.next();
      Object v = data.get(k);
      boolean ok = false;
      if (!allowed(k)) throw new IOException();
      if (k.startsWith("concept."))
        ok = v instanceof String && !v.toString().trim().isEmpty() && v.toString().length() <= 24;
      else if (k.matches(BOARD + "[0-5]"))
        ok = v instanceof String && !v.toString().trim().isEmpty() && v.toString().length() <= 60;
      else if (k.matches(RH) || k.equals("timerPattern")) {
        if (!(v instanceof String) || !v.toString().matches("[0-9]{3,4}(,[0-9]{3,4}){0,4}"))
          throw new IOException();
        double[] x = Rhythm.decode(v.toString());
        for (double gap : x)
          if (gap < 150 || gap > (k.equals("timerPattern") ? 1200 : Rhythm.MAX_GAP))
            throw new IOException();
        if (k.equals("timerPattern")) ok = x.length >= 3;
        else {
          String prefix = k.substring(0, k.lastIndexOf(".") + 1);
          int id = Integer.parseInt(k.substring(prefix.length()));
          if (!Lex.valid(id) || !k.equals(prefix + id)) throw new IOException();
          for (String other : values.keySet())
            if (other.startsWith(prefix)) {
              double[] y = Rhythm.decode(values.get(other).toString());
              if (Rhythm.overlap(x, y)) throw new IOException();
            }
          ok = true;
        }
      } else if (k.matches("pin\\..*|lang|board|window|movement|mode|speed")) {
        int max =
            k.equals("mode")
                ? 5
                : k.equals("board") ? 2 : k.startsWith("pin.") || k.equals("movement") ? 5 : 3;
        ok = v instanceof Integer && (int) v >= 0 && (int) v <= max;
      } else ok = v instanceof Boolean;
      if (!ok) throw new IOException();
      values.put(k, v);
    }
    if (values.isEmpty()) throw new IOException();
    return values;
  }

  static void pick(MainActivity a, boolean write) {
    Intent i =
        new Intent(write ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json");
    if (write) i.putExtra(Intent.EXTRA_TITLE, "TapVoice-boards.json");
    try {
      a.startActivityForResult(i, write ? 60 : 61);
    } catch (ActivityNotFoundException e) {
      a.toast("No document picker available");
    }
  }

  static void file(MainActivity a, Uri uri, boolean write) {
    if (uri == null || !"content".equals(uri.getScheme())) return;
    new Thread(
            () -> {
              try {
                if (write) {
                  try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
                    out.write(export(a.prefs).toString(2).getBytes("UTF-8"));
                  }
                  a.handler.post(() -> a.toast("Backup saved"));
                  return;
                }
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                try (InputStream in = a.getContentResolver().openInputStream(uri)) {
                  byte[] buf = new byte[4096];
                  int n;
                  while ((n = in.read(buf)) != -1) {
                    if (b.size() + n > 131072) throw new IOException();
                    b.write(buf, 0, n);
                  }
                }
                Map<String, Object> values = validate(new JSONObject(b.toString("UTF-8")));
                int phrases = 0, rhythms = 0;
                for (String k : values.keySet()) {
                  if (k.startsWith("concept.") || k.matches(BOARD + "[0-5]")) phrases++;
                  if (k.matches(RH)) rhythms++;
                }
                String msg =
                    phrases
                        + " custom phrases and "
                        + rhythms
                        + " rhythms. Replaces boards and preferences. Keeps surface calibrations"
                        + " and tests. Quick Send will be off.";
                a.handler.post(
                    () -> {
                      if (a.isDestroyed() || a.isFinishing() || a.page != 2) return;
                      new AlertDialog.Builder(a)
                          .setTitle("Restore backup?")
                          .setMessage(msg)
                          .setNegativeButton("Cancel", null)
                          .setPositiveButton(
                              "Replace",
                              (d, i) -> {
                                SharedPreferences.Editor edit = a.prefs.edit();
                                for (String k : a.prefs.getAll().keySet())
                                  if (allowed(k) || k.equals("quick")) edit.remove(k);
                                for (String k : values.keySet()) {
                                  Object v = values.get(k);
                                  if (v instanceof Integer) edit.putInt(k, (int) v);
                                  else if (v instanceof Boolean) edit.putBoolean(k, (boolean) v);
                                  else edit.putString(k, (String) v);
                                }
                                edit.putBoolean(
                                        "quick", Integer.valueOf(1).equals(values.get("mode")))
                                    .putBoolean("fastSend", false)
                                    .apply();
                                a.recreate();
                              })
                          .show();
                    });
              } catch (Exception ex) {
                a.handler.post(
                    () ->
                        a.toast(
                            write
                                ? "Could not save backup"
                                : "Invalid or incompatible backup. Nothing changed."));
              }
            },
            "BoardFiles")
        .start();
  }
}
