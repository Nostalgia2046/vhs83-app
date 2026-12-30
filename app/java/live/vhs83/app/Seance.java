package live.vhs83.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/** Le programme de la prochaine séance : lecture en ligne, copie sur le téléphone, calcul du rappel. */
final class Seance {

    /** Le fichier que tu modifies chaque semaine (et plus tard AUTOMATRON). */
    static final String ADRESSE =
            "https://raw.githubusercontent.com/Nostalgia2046/vhs83-app/main/seance.json";

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final LocalTime PRESHOW = LocalTime.of(20, 30);

    private Seance() {}

    static SharedPreferences memoire(Context c) {
        return c.getSharedPreferences("vhs83", Context.MODE_PRIVATE);
    }

    /** Dernier programme connu, ou celui livré avec l'appli. */
    static String lire(Context c) {
        String s = memoire(c).getString("seance", null);
        if (s != null) return s;
        try {
            return texte(c.getAssets().open("seance.json"));
        } catch (Exception e) {
            return "{}";
        }
    }

    /** Télécharge le programme. Renvoie null si rien de valable (on garde alors l'ancien). */
    static String telecharger(Context c) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(ADRESSE + "?t=" + System.currentTimeMillis() / 60000).openConnection();
            h.setConnectTimeout(6000);
            h.setReadTimeout(6000);
            h.setUseCaches(false);
            if (h.getResponseCode() != 200) return null;
            String s = texte(h.getInputStream());
            if (!new JSONObject(s).has("statut")) return null;
            memoire(c).edit().putString("seance", s).apply();
            return s;
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    static String texte(InputStream in) throws java.io.IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) {
                o.write(b, 0, n);
                if (o.size() > 200000) throw new java.io.IOException("fichier trop gros");
            }
            return o.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    /** "20H15" devient 20:15. */
    static LocalTime heure(String s, LocalTime defaut) {
        try {
            String[] p = s.trim().toUpperCase().split("[H:]");
            return LocalTime.of(Integer.parseInt(p[0].trim()), p.length > 1 ? Integer.parseInt(p[1].trim()) : 0);
        } catch (Exception e) {
            return defaut;
        }
    }

    /**
     * Prochain rappel. Chaque dimanche à l'heure choisie, ou le jour annoncé si la séance
     * tombe un autre jour. Si le preshow commence plus tôt, le rappel avance d'autant.
     */
    static ZonedDateTime prochainRappel(String json, String choix, ZonedDateTime maintenant) {
        LocalTime voulu = heure(choix, LocalTime.of(20, 15));
        LocalDate jour = maintenant.toLocalDate();
        ZonedDateTime normal = jour.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(voulu).atZone(PARIS);
        if (!normal.isAfter(maintenant)) normal = normal.plusWeeks(1);
        try {
            JSONObject o = new JSONObject(json);
            if ("annonce".equals(o.optString("statut"))) {
                LocalDate d = LocalDate.parse(o.getString("date"));
                LocalTime pre = heure(o.optString("preshow"), PRESHOW);
                long avance = Math.max(0, PRESHOW.toSecondOfDay() - pre.toSecondOfDay());
                ZonedDateTime r = d.atTime(voulu).atZone(PARIS).minusSeconds(avance);
                boolean memeJour = d.equals(normal.toLocalDate());
                if (r.isAfter(maintenant) && (memeJour || r.isBefore(normal))) return r;
                // le rappel avancé de ce soir est déjà passé : ne pas sonner une deuxième fois
                if (memeJour && avance > 0) return normal.plusWeeks(1);
            }
        } catch (Exception ignore) {
        }
        return normal;
    }

    /** Texte de la notification, ou null si relâche ce jour là. */
    static String texteRappel(String json, LocalDate jour) {
        try {
            JSONObject o = new JSONObject(json);
            boolean aujourdhui = jour.toString().equals(o.optString("date"));
            if (aujourdhui && "relache".equals(o.optString("statut"))) return null;
            if (aujourdhui && "annonce".equals(o.optString("statut"))) {
                StringBuilder s = new StringBuilder("Preshow à ").append(o.optString("preshow", "20H30"));
                org.json.JSONArray f = o.optJSONArray("films");
                if (f != null) {
                    for (int i = 0; i < f.length(); i++) {
                        JSONObject x = f.getJSONObject(i);
                        s.append(", ").append(x.optString("titre")).append(" à ").append(x.optString("heure"));
                    }
                }
                return s.toString();
            }
        } catch (Exception ignore) {
        }
        return "Preshow à 20H30, premier film à 21H00";
    }
}
