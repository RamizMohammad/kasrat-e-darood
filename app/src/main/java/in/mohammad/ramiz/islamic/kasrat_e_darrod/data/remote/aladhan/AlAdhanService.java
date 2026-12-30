package in.mohammad.ramiz.islamic.kasrat_e_darrod.data.remote.aladhan;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** Retrofit interface for the AlAdhan prayer-times API. */
public interface AlAdhanService {

    /**
     * Prayer times for every day of a Gregorian month, the 1st first.
     *
     * @param method calculation method (1 = Karachi, 2 = ISNA, 3 = MWL, 4 = Makkah ...)
     * @param school 0 = Shafi, 1 = Hanafi
     */
    @GET("v1/calendar/{year}/{month}")
    Call<AlAdhanDto.MonthResponse> month(
            @Path("year") int year,
            @Path("month") int month,
            @Query("latitude") double latitude,
            @Query("longitude") double longitude,
            @Query("method") int method,
            @Query("school") int school);
}
