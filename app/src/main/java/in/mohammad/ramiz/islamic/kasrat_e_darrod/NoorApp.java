package in.mohammad.ramiz.islamic.kasrat_e_darrod;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

import in.mohammad.ramiz.islamic.kasrat_e_darrod.fcm.NoorMessagingService;
import in.mohammad.ramiz.islamic.kasrat_e_darrod.monitor.Monitor;

/** Applies persisted UI settings and sets up push notifications at process start. */
public class NoorApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Crashes, use and speed, from the first moment (switch: Settings → About).
        Monitor.start(this);
        // Slide / fade transitions between every screen (ui/util/ScreenMotion).
        in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.ScreenMotion.install(this);
        // Hijri dates follow the user's moon-sighting adjustment (Islamic calendar screen).
        in.mohammad.ramiz.islamic.kasrat_e_darrod.ui.util.Dates.init(this);
        // Settings → Theme: Light (default), Dark or System. The per-app locale is restored by AppCompat.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs.applyTheme(
                new in.mohammad.ramiz.islamic.kasrat_e_darrod.util.AppPrefs(this).theme());

        // Push notifications: create the channel and subscribe to the broadcast topic.
        NoorMessagingService.ensureChannel(this);
        NoorMessagingService.syncTopics(this);
        // Counts, favourites and bookmarks are kept per account from 3.0.5 on.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.local.UserPrefs.upgrade(this);
        // Restore the recitation cart saved before the app was last closed.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.Cart.get().attach(this);
        // Counts kept on this phone: load them and send what still waits.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.data.offline.OfflineStore.get(this).attach();
        // The Home screen widget keeps up with every count.
        in.mohammad.ramiz.islamic.kasrat_e_darrod.widget.TodayWidget.watch(this);
    }
}
