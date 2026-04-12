package com.pcmp.strongdata.util;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class DateSliceUtil {
  public enum Mode { DAY, WEEK, MONTH }

  public record Slice(LocalDate from, LocalDate to) {}

  public static List<Slice> split(LocalDate from, LocalDate to, Mode mode) {
    if (from == null || to == null) throw new IllegalArgumentException("from/to 不能为空");
    if (to.isBefore(from)) throw new IllegalArgumentException("to 不能早于 from");

    List<Slice> out = new ArrayList<>();
    LocalDate cur = from;
    while (!cur.isAfter(to)) {
      LocalDate end;
      switch (mode) {
        case DAY -> end = cur;
        case WEEK -> {
          // 以周日为周末（可按需要调整），并且不跨越 to
          int add = DayOfWeek.SUNDAY.getValue() - cur.getDayOfWeek().getValue();
          if (add < 0) add += 7;
          end = cur.plusDays(add);
        }
        case MONTH -> end = cur.withDayOfMonth(cur.lengthOfMonth());
        default -> throw new IllegalArgumentException("未知 mode: " + mode);
      }
      if (end.isAfter(to)) end = to;
      out.add(new Slice(cur, end));
      cur = end.plusDays(1);
    }
    return out;
  }
}

