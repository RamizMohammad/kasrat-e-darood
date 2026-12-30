package in.mohammad.ramiz.islamic.kasrat_e_darrod.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.LocalLog;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

/** Me's and History's numbers from the counts on this phone, for someone without an account. */
public final class LocalStats {

    private LocalStats() { }

    /** {@code recitationId}: only that one, or null for everything. */
    @NonNull
    public static dto.MyStats of(@NonNull List<LocalLog> logs, @Nullable String recitationId,
                                 @NonNull LocalDate today, @NonNull ZoneId zone) {
        TreeMap<LocalDate, Long> days = new TreeMap<>();
        for (LocalLog l : logs) {
            if (recitationId != null && !recitationId.equals(l.recitationId)) continue;
            days.merge(Instant.ofEpochMilli(l.recitedAt).atZone(zone).toLocalDate(), (long) l.count, Long::sum);
        }
        dto.MyStats s = new dto.MyStats();
        s.days = new ArrayList<>();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), last = null;
        int row = 0;
        for (Map.Entry<LocalDate, Long> d : days.entrySet()) {
            dto.DayTotal t = new dto.DayTotal();
            t.date = d.getKey().toString();
            t.total = d.getValue();
            s.days.add(t);
            s.lifetime += t.total;
            if (!d.getKey().isBefore(monday)) s.week += t.total;
            if (d.getKey().equals(today)) s.today = t.total;
            row = last != null && last.plusDays(1).equals(d.getKey()) ? row + 1 : 1;
            s.bestStreak = Math.max(s.bestStreak, row);
            last = d.getKey();
        }
        s.activeDays = days.size();
        // Still going until the end of the day after.
        s.currentStreak = last != null && !last.isBefore(today.minusDays(1)) ? row : 0;
        return s;
    }

    /** The most on one day. */
    public static long best(@NonNull dto.MyStats s) {
        long best = 0;
        for (dto.DayTotal d : s.days) best = Math.max(best, d.total);
        return best;
    }
}
