package in.mohammad.ramiz.islamic.kasrat_e_darrod.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.dto;

/** Helpers over your recent submissions (the "recent:100" list). */
public final class Submissions {

    private Submissions() { }

    /** Server timestamps in the shapes it sends; -1 when unreadable. */
    public static long parseTime(@Nullable String iso) {
        if (iso == null) return -1;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss.SSSSSS", "yyyy-MM-dd'T'HH:mm:ss"};
        for (String p : patterns) {
            try {
                SimpleDateFormat f = new SimpleDateFormat(p, Locale.US);
                if (!p.endsWith("XXX")) f.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = f.parse(iso);
                if (d != null) return d.getTime();
            } catch (ParseException ignored) {
                // try the next shape
            }
        }
        return -1;
    }

    /** How many of each recitation you logged today (local day). */
    @NonNull
    public static Map<String, Long> todayByRecitation(@Nullable List<dto.MySubmissionDto> subs) {
        Map<String, Long> out = new HashMap<>();
        if (subs == null) return out;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long start = c.getTimeInMillis();
        for (dto.MySubmissionDto s : subs) {
            if (s.recitationId == null || parseTime(s.createdAt) < start) continue;
            Long prev = out.get(s.recitationId);
            out.put(s.recitationId, (prev == null ? 0 : prev) + Math.max(0, s.count));
        }
        return out;
    }
}
