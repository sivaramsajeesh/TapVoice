package in.tapvoice.app;

/** Every physical or touch selection must be explicitly confirmed. */
final class Choice {
  int pending = -1, count, duration = 8000;
  long start, until, lock, last, first;

  void clear(long now) {
    pending = -1;
    start = now;
    until = lock = 0;
    count = 0;
  }

  int index(long time, int step) {
    return (int) (Math.max(0, time - start) / step % 6);
  }

  int choose(int i, long t, long now) {
    if (t < lock) return -1;
    if (pending == i && t <= until) {
      clear(now);
      return i;
    }
    pending = i;
    until = now + duration;
    lock = now + 480;
    count = 0;
    return -1;
  }

  int tap(long t, long now, int step, boolean quick) {
    if (t < lock || t < start) return -1;
    if (!quick) return choose(pending >= 0 ? pending : index(t, step), t, now);
    if (count == 0 || t - last > 680) {
      first = t;
      count = 0;
    }
    count++;
    last = t;
    return -1;
  }

  int update(long now) {
    if (count > 0 && now - last > 825) {
      int n = count;
      count = 0;
      if (n == 2 || n == 3) return choose(n - 2, first, now);
      clear(now);
      return -2;
    }
    if (pending >= 0 && now > until + 170 && count == 0) {
      clear(now);
      return -2;
    }
    return -1;
  }
}
