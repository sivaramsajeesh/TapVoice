package in.tapvoice.app;

import java.util.*;

/** A small fixed protocol. No simulated results or decisions are added. */
final class FieldRun {
  static final int[] PLAN = {-1, 0, -1, 1, 3, -1, 0, -1, 1, -1};
  int index;
  boolean active;
  String id = "";
  long resumeAt;

  void start(String run) {
    id = run;
    index = 0;
    active = true;
    resumeAt = 0;
  }

  void stop() {
    active = false;
    resumeAt = 0;
  }

  void advance(long t) {
    index++;
    if (index == PLAN.length) stop();
    else resumeAt = t + 1650;
  }

  static String report(List<String> rows, String id) {
    if (id.isEmpty()) return "";
    int tap = 0, hit = 0, noise = 0, falseAccept = 0, blocked = 0, lost = 0, blank = 0;
    boolean paired = false;
    List<Long> times = new ArrayList<>();
    for (String row : rows) {
      String[] f = row.split(",", -1);
      if (f.length < 19 || !f[18].equals(id)) continue;
      boolean good = f[3].equals("1"), mic = f[5].equals("1");
      paired = f[1].equals("paired");
      if (f[7].equals("0")) blank++;
      if (f[2].equals("tap")) {
        tap++;
        if (good) {
          hit++;
          times.add(Long.parseLong(f[4]));
        } else if (mic) lost++;
      } else {
        noise++;
        if (good) falseAccept++;
        else if (mic) blocked++;
      }
    }
    Collections.sort(times);
    int n = times.size();
    String median = n == 0 ? "—" : ((times.get(n / 2) + times.get((n - 1) / 2)) / 2) + " ms";
    return "Run "
        + id
        + "   ·   "
        + (tap + noise)
        + " / 10 completed\n"
        + hit
        + " / "
        + tap
        + " movements detected\n"
        + falseAccept
        + " / "
        + noise
        + " distractions accepted\nMedian decision   "
        + median
        + (paired
            ? "\nMotion blocked " + blocked + " distractions and " + lost + " intended movements."
            : "\nMicrophone only. No motion comparison.")
        + (blank > 0 ? "\nNo sound detected in " + blank + " windows." : "");
  }
}
