package live.vhs83.app;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.RenderProcessGoneDetail;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Deux pages empilées :
 *   decor : l'accueil, le club, les réglages (fichiers livrés avec l'appli)
 *   salle : le salon CyTube, posé entre la barre du haut et la navigation
 */
public class MainActivity extends Activity implements SensorEventListener {

    private static final String SALON = "https://cytu.be/r/vhs1983";
    private static final String CONNEXION = "https://cytu.be/login";
    private static final String INSCRIPTION = "https://cytu.be/register";
    private static final int HAUT_DP = 60, BAS_DP = 74;
    private static final int DEMANDE_NOTIF = 1, DEMANDE_FICHIER = 2;

    private final Handler main = new Handler(Looper.getMainLooper());
    private SharedPreferences memoire;
    private FrameLayout racine;
    private WebView decor, salle;
    private String ecran = "accueil", scriptSalle = "";
    private boolean salleChargee, salleErreur, clavier, actif, decorPret, connexionEnCours, voile;
    private long deboutJusqua;
    private int hauteurMax;
    private View pleinEcran;
    private WebChromeClient.CustomViewCallback finPleinEcran;
    private ValueCallback<Uri[]> choixFichier;
    private SensorManager capteurs;
    private Sensor gravite;
    private long dernierPenche;

    // ------------------------------------------------------------------ vie de l'appli

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        memoire = Seance.memoire(this);
        capteurs = (SensorManager) getSystemService(SENSOR_SERVICE);
        gravite = capteurs.getDefaultSensor(Sensor.TYPE_GRAVITY);
        try {
            scriptSalle = Seance.texte(getAssets().open("salle.js"));
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }

        racine = new FrameLayout(this);
        racine.setBackgroundColor(0xFF0A0A0C);
        decor = new WebView(this);
        decor.setBackgroundColor(0xFF0A0A0C);
        racine.addView(decor, new FrameLayout.LayoutParams(-1, -1));
        setContentView(racine);
        racine.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int bas, int ol, int ot, int or, int ob) {
                surveillerClavier(bas - t);
            }
        });

        preparerDecor();
        if (getIntent().hasExtra("ecran")) ecran = "salle";
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        Rappel.programmer(this);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra("ecran")) dire("ouvrirEcran('salle')");
    }

    @Override
    protected void onStart() {
        super.onStart();
        actif = true;
        rafraichir();
        direSalle("vapp.veille(false)");
    }

    @Override
    protected void onStop() {
        actif = false;
        // l'appli n'est plus à l'écran : on coupe le film, le chat reste connecté
        direSalle("vapp.veille(true)");
        CookieManager.getInstance().flush();
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        decor.onResume();
        if (gravite != null) capteurs.registerListener(this, gravite, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    protected void onPause() {
        capteurs.unregisterListener(this);
        decor.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        racine.removeAllViews();
        decor.destroy();
        if (salle != null) salle.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (pleinEcran != null) {
            fermerPleinEcran();
        } else if (couche()) {
            redresser();
        } else if ("salle".equals(ecran) && salle != null && !dansLeSalon(salle.getUrl())) {
            retourSalon();
        } else {
            decor.evaluateJavascript("retour()", new ValueCallback<String>() {
                @Override
                public void onReceiveValue(String v) {
                    if (!"true".equals(v)) moveTaskToBack(true);
                }
            });
        }
    }

    // ------------------------------------------------------------------ le décor

    private void preparerDecor() {
        decor.getSettings().setJavaScriptEnabled(true);
        decor.getSettings().setDomStorageEnabled(true);
        decor.getSettings().setTextZoom(100);
        decor.setOverScrollMode(View.OVER_SCROLL_NEVER);
        decor.addJavascriptInterface(new Pont(), "Appli");
        decor.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                ouvrirDehors(r.getUrl());
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                decorPret = true;
                if ("salle".equals(ecran)) dire("ouvrirEcran('salle')");
                rafraichir();
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                recreate();
                return true;
            }
        });
        decor.loadUrl("file:///android_asset/index.html");
    }

    private void dire(String js) {
        if (decorPret) decor.evaluateJavascript(js, null);
    }

    private void direSalle(String js) {
        if (salle != null) salle.evaluateJavascript("window.vapp&&" + js, null);
    }

    /** Va chercher le programme de la semaine. */
    private void rafraichir() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String s = Seance.telecharger(getApplicationContext());
                if (s == null) return;
                Rappel.programmer(getApplicationContext());
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!isDestroyed()) dire("majSeance(" + JSONObject.quote(s) + ")");
                    }
                });
            }
        }).start();
    }

    /** Ce que le décor a le droit de demander au téléphone. La salle, elle, n'y a pas accès. */
    private final class Pont {
        @JavascriptInterface
        public String seance() {
            return Seance.lire(MainActivity.this);
        }

        @JavascriptInterface
        public String lire(String cle, String defaut) {
            return memoire.getString(cle, defaut);
        }

        @JavascriptInterface
        public boolean rappelActif() {
            return memoire.getBoolean("rappel", false) && notifPermise();
        }

        @JavascriptInterface
        public void ecran(final String e) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    ecran = e;
                    if ("salle".equals(e)) ouvrirSalle();
                    disposer();
                }
            });
        }

        /** Une fenêtre du décor est ouverte : la salle s'efface le temps de la lire. */
        @JavascriptInterface
        public void voile(final boolean oui) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    voile = oui;
                    disposer();
                }
            });
        }

        @JavascriptInterface
        public void mode(String m) {
            memoire.edit().putString("mode", m).apply();
            surSalle();
        }

        @JavascriptInterface
        public void cassette(String v) {
            memoire.edit().putString("cassette", v).apply();
            surSalle();
        }

        @JavascriptInterface
        public void allume(String v) {
            memoire.edit().putString("allume", v).apply();
            surSalle();
        }

        @JavascriptInterface
        public void heure(String h) {
            memoire.edit().putString("heure", h).apply();
            Rappel.programmer(MainActivity.this);
        }

        @JavascriptInterface
        public void rappel(final boolean oui) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    memoire.edit().putBoolean("rappel", oui).apply();
                    if (oui && !notifPermise()) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, DEMANDE_NOTIF);
                        } else {
                            refusNotif();
                        }
                        return;
                    }
                    Rappel.programmer(MainActivity.this);
                }
            });
        }

        @JavascriptInterface
        public void essaiRappel() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (!notifPermise()) {
                        rappel(true);
                        return;
                    }
                    String t = Seance.texteRappel(Seance.lire(MainActivity.this),
                            java.time.LocalDate.now(Seance.PARIS));
                    Rappel.afficher(MainActivity.this, t == null ? "Preshow à 20H30, premier film à 21H00" : t);
                }
            });
        }

        @JavascriptInterface
        public void coucher() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    main.removeCallbacks(libre);
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                }
            });
        }

        @JavascriptInterface
        public void connexion(final String page) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    connexionEnCours = true;
                    creerSalle();
                    salleChargee = false;
                    disposer();
                    dire("etatSalle('charge')");
                    // l'adresse d'origine dit à CyTube de revenir au salon une fois connecté
                    salle.loadUrl("register".equals(page) ? INSCRIPTION : CONNEXION,
                            java.util.Collections.singletonMap("Referer", SALON));
                }
            });
        }

        @JavascriptInterface
        public void retourSalon() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    MainActivity.this.retourSalon();
                }
            });
        }

        @JavascriptInterface
        public void partager() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                            "Rejoins moi au ciné club VHS83, chaque dimanche soir : https://www.cytu.be/r/vhs1983");
                    startActivity(Intent.createChooser(i, "Inviter un ami"));
                }
            });
        }

        private void surSalle() {
            main.post(new Runnable() {
                @Override
                public void run() {
                    reglerSalle();
                    disposer();
                }
            });
        }
    }

    // ------------------------------------------------------------------ la salle

    private void creerSalle() {
        if (salle != null) return;
        salle = new WebView(this);
        salle.setBackgroundColor(0xFF0A0A0C);
        salle.setVisibility(View.INVISIBLE);
        WebSettings s = salle.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);
        CookieManager.getInstance().setAcceptThirdPartyCookies(salle, true);
        salle.setWebViewClient(new ClientSalle());
        salle.setWebChromeClient(new ChromeSalle());
        salle.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String cd, String mime, long taille) {
                Toast.makeText(MainActivity.this, "Cet enregistrement se fait depuis un ordinateur.",
                        Toast.LENGTH_LONG).show();
            }
        });
        racine.addView(salle, new FrameLayout.LayoutParams(-1, -1));
        disposer();
    }

    private void ouvrirSalle() {
        if (salle == null) {
            creerSalle();
            salle.loadUrl(SALON);
        } else if (salleErreur) {
            retourSalon();
        }
    }

    private void retourSalon() {
        connexionEnCours = false;
        salleErreur = false;
        salleChargee = false;
        creerSalle();
        salle.loadUrl(SALON);
        disposer();
        dire("etatSalle('charge')");
    }

    private static boolean chezCytube(Uri u) {
        String h = u == null ? null : u.getHost();
        return h != null && (h.equals("cytu.be") || h.endsWith(".cytu.be")) && "https".equals(u.getScheme());
    }

    private static boolean dansLeSalon(String url) {
        Uri u = url == null ? null : Uri.parse(url);
        return chezCytube(u) && u.getPath() != null
                && u.getPath().toLowerCase(Locale.ROOT).startsWith("/r/vhs1983");
    }

    private void reglerSalle() {
        if (salle == null || !dansLeSalon(salle.getUrl())) return;
        salle.evaluateJavascript(scriptSalle, null);
        direSalle("vapp.regler(" + JSONObject.quote(memoire.getString("mode", "film")) + ","
                + JSONObject.quote(memoire.getString("cassette", "neuve")) + "," + !actif + ")");
    }

    private final class ClientSalle extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            if (!r.isForMainFrame() || chezCytube(r.getUrl())) return false;
            if ("vhs83:debout".equals(r.getUrl().toString())) {
                redresser();
                return true;
            }
            ouvrirDehors(r.getUrl());
            return true;
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap f) {
            salleErreur = false;
        }

        @Override
        public void onPageCommitVisible(WebView v, String url) {
            montrer(url);
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            montrer(url);
        }

        private void montrer(String url) {
            if (salleErreur) return;
            // connexion réussie : CyTube quitte la page de connexion, on revient au salon
            if (connexionEnCours && chezCytube(Uri.parse(url)) && "/".equals(Uri.parse(url).getPath())) {
                retourSalon();
                return;
            }
            boolean salon = dansLeSalon(url);
            if (salon) connexionEnCours = false;
            salleChargee = true;
            reglerSalle();
            dire("etatSalle('" + (salon ? "salon" : "ailleurs") + "')");
            disposer();
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame()) return;
            salleErreur = true;
            salleChargee = false;
            dire("etatSalle('erreur')");
            disposer();
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            // Android a repris la mémoire : on rouvre la salle proprement
            racine.removeView(salle);
            salle.destroy();
            salle = null;
            salleChargee = false;
            if ("salle".equals(ecran)) retourSalon();
            return true;
        }
    }

    private final class ChromeSalle extends WebChromeClient {
        @Override
        public void onShowCustomView(View v, CustomViewCallback cb) {
            if (pleinEcran != null) {
                cb.onCustomViewHidden();
                return;
            }
            pleinEcran = v;
            finPleinEcran = cb;
            v.setBackgroundColor(Color.BLACK);
            racine.addView(v, new FrameLayout.LayoutParams(-1, -1));
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            barres(false);
        }

        @Override
        public void onHideCustomView() {
            fermerPleinEcran();
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (choixFichier != null) choixFichier.onReceiveValue(null);
            choixFichier = cb;
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i, DEMANDE_FICHIER);
                return true;
            } catch (ActivityNotFoundException e) {
                choixFichier = null;
                return false;
            }
        }
    }

    private void fermerPleinEcran() {
        if (pleinEcran == null) return;
        racine.removeView(pleinEcran);
        pleinEcran = null;
        finPleinEcran.onCustomViewHidden();
        finPleinEcran = null;
        redresser();
    }

    @Override
    protected void onActivityResult(int code, int res, Intent d) {
        if (code == DEMANDE_FICHIER && choixFichier != null) {
            choixFichier.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, d));
            choixFichier = null;
        }
    }

    // ------------------------------------------------------------------ mise en place à l'écran

    private boolean couche() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    private void redresser() {
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        deboutJusqua = System.currentTimeMillis() + 3000;
        main.removeCallbacks(libre);
        main.postDelayed(libre, 3000);
    }

    /** Dans la salle avec le film, l'écran suit le téléphone. Partout ailleurs il reste debout. */
    private final Runnable libre = new Runnable() {
        @Override
        public void run() {
            if (pleinEcran != null) return;
            setRequestedOrientation(filmAffiche() ? ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
    };

    private boolean filmAffiche() {
        return "salle".equals(ecran) && salleChargee && salle != null && dansLeSalon(salle.getUrl())
                && "film".equals(memoire.getString("mode", "film"));
    }

    private int px(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void disposer() {
        boolean dans = "salle".equals(ecran), large = couche();
        if (salle != null) {
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) salle.getLayoutParams();
            int haut = large || clavier ? 0 : px(HAUT_DP), bas = large || clavier ? 0 : px(BAS_DP);
            if (p.topMargin != haut || p.bottomMargin != bas) {
                p.topMargin = haut;
                p.bottomMargin = bas;
                salle.setLayoutParams(p);
            }
            salle.setVisibility(dans && salleChargee && !voile ? View.VISIBLE : View.INVISIBLE);
        }
        barres(!(large && dans));
        boolean allume = dans && "oui".equals(memoire.getString("allume", "oui"));
        if (allume) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // ne pas défaire un « plein écran » demandé au bouton
        if (!(large && filmAffiche())) {
            main.removeCallbacks(libre);
            main.postDelayed(libre, Math.max(300, deboutJusqua - System.currentTimeMillis()));
        }
    }

    @SuppressWarnings("deprecation")
    private void barres(boolean visibles) {
        getWindow().getDecorView().setSystemUiVisibility(visibles ? View.SYSTEM_UI_FLAG_VISIBLE
                : View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /** Clavier ouvert dans la salle : on cache nos barres pour laisser la place au chat. */
    private void surveillerClavier(int h) {
        if (couche()) return;
        hauteurMax = Math.max(hauteurMax, h);
        boolean ouvert = h < hauteurMax * 0.78f;
        if (ouvert == clavier) return;
        clavier = ouvert;
        main.post(new Runnable() {
            @Override
            public void run() {
                disposer();
                direSalle("vapp.enBas()");
            }
        });
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        clavier = false;
        disposer();
        direSalle("vapp.enBas()");
    }

    @Override
    public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) barres(pleinEcran == null && !(couche() && "salle".equals(ecran)));
    }

    // ------------------------------------------------------------------ divers

    private void ouvrirDehors(Uri u) {
        String s = u.getScheme();
        if (!"https".equals(s) && !"http".equals(s)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, u.toString(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean notifPermise() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        return ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();
    }

    private void refusNotif() {
        memoire.edit().putBoolean("rappel", false).apply();
        dire("majRappel(false)");
        Toast.makeText(this, "Autorise les notifications de VHS83 dans les réglages du téléphone.",
                Toast.LENGTH_LONG).show();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code != DEMANDE_NOTIF) return;
        if (notifPermise()) {
            Rappel.programmer(this);
            dire("majRappel(true)");
        } else {
            refusNotif();
        }
    }

    /** Le logo s'incline avec le téléphone. */
    @Override
    public void onSensorChanged(SensorEvent e) {
        long t = System.currentTimeMillis();
        if (!"accueil".equals(ecran) || t - dernierPenche < 66) return;
        dernierPenche = t;
        dire(String.format(Locale.US, "pencher(%.2f,%.2f)", e.values[0] / 9.81f, e.values[1] / 9.81f));
    }

    @Override
    public void onAccuracyChanged(Sensor s, int a) {}
}
