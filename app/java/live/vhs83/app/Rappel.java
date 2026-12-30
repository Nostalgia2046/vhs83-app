package live.vhs83.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.time.LocalDate;
import java.time.ZonedDateTime;

/** Le rappel du dimanche. */
public class Rappel extends BroadcastReceiver {

    private static final String SONNER = "live.vhs83.app.SONNER";
    private static final String CANAL = "seance";

    @Override
    public void onReceive(final Context c, Intent i) {
        if (!SONNER.equals(i.getAction())) {
            programmer(c);
            return;
        }
        final Context app = c.getApplicationContext();
        final PendingResult fin = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // on relit le programme : une séance a pu être annulée entre temps
                    String frais = Seance.telecharger(app);
                    String s = frais != null ? frais : Seance.lire(app);
                    String t = Seance.texteRappel(s, LocalDate.now(Seance.PARIS));
                    if (t != null && Seance.memoire(app).getBoolean("rappel", false)) afficher(app, t);
                    programmer(app);
                } finally {
                    fin.finish();
                }
            }
        }).start();
    }

    /** Pose (ou retire) la prochaine alarme. */
    static void programmer(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(c, 1,
                new Intent(c, Rappel.class).setAction(SONNER),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(p);
        SharedPreferences m = Seance.memoire(c);
        if (!m.getBoolean("rappel", false)) return;
        ZonedDateTime q = Seance.prochainRappel(Seance.lire(c), m.getString("heure", "20H15"),
                ZonedDateTime.now(Seance.PARIS));
        long t = q.toInstant().toEpochMilli();
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p);
        }
    }

    static void afficher(Context c, String texte) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CANAL, "Rappel du dimanche",
                NotificationManager.IMPORTANCE_HIGH));
        Intent ouvre = new Intent(c, MainActivity.class).putExtra("ecran", "salle")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification n = new Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.cassette)
                .setColor(0xFFFF2D3D)
                .setContentTitle("La séance va commencer")
                .setContentText(texte)
                .setStyle(new Notification.BigTextStyle().bigText(texte))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 2, ouvre,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .build();
        nm.notify(1, n);
    }
}
