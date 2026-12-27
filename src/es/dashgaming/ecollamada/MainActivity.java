package es.dashgaming.ecollamada;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Interfaz completa en código, solo con vistas del propio Android.
 * Tres pestañas: Grabaciones, Ajustes y Ayuda/diagnóstico.
 */
public final class MainActivity extends Activity implements RecordingEngine.Listener {
    private static final int REQ_PERMISSIONS = 1;
    private static final int REQ_EXPORT_ONE = 2;
    private static final int REQ_EXPORT_ALL = 3;
    private static final int REQ_IMPORT = 4;

    private static final String APP_VERSION = "1.1.2";
    private static final String CONTACT_EMAIL = "Dashgamingx@gmail.com";
    private static final String DONATE_URL = "https://paypal.me/DarkSchneideR";

    // Paleta activa. Se inicializa en onCreate según el tema elegido:
    // oscuro gris casi negro con letras doradas, o claro arena suave.
    private boolean darkTheme = true;
    private int BG;
    private int SURFACE;
    private int SURFACE_2;
    private int TEXT;
    private int MUTED;
    private int ACCENT;
    private int SELECTED_BG;
    private int ON_ACCENT;
    private int BORDER;
    private int DANGER_BG;
    private int AMBER;
    private int RED;
    private int GREEN;
    private int currentTab = 0;

    private Prefs prefs;
    private RecordingStore store;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private LinearLayout setupCard;
    private LinearLayout banner;
    private TextView bannerText;
    private Button manualButton;
    private EditText searchEdit;
    private TextView statsText;
    private TextView emptyText;
    private ListView listView;
    private RecordingAdapter adapter;
    private final List<Recording> currentList = new ArrayList<>();

    private View recordingsTab;
    private View settingsTab;
    private View helpTab;
    private Button tabRecordingsButton;
    private Button tabSettingsButton;
    private Button tabHelpButton;
    private LinearLayout settingsContainer;
    private TextView diagnosticsText;
    private boolean buildingSettings;
    private boolean themeUserTouched;
    private boolean crashScreenShown;

    private LinearLayout playerPanel;
    private TextView playerTitle;
    private TextView playerTime;
    private SeekBar playerSeek;
    private Button playPauseButton;
    private Button speedButton;
    private MediaPlayer player;
    private long playingId = -1;
    private float playbackSpeed = 1.0f;
    private boolean seeking;

    private long pendingExportId = -1;

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (crashScreenShown) return;
            try {
                updateBanner();
                updatePlayerProgress();
            } catch (Throwable error) {
                EcoLlamadaApp.writeCrashLog(MainActivity.this, error);
                showCrashScreen(EcoLlamadaApp.stackTrace(error));
                return;
            }
            handler.postDelayed(this, 500);
        }
    };

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            String previousCrash = EcoLlamadaApp.readCrashLog(this);
            if (previousCrash != null && !previousCrash.trim().isEmpty()) {
                showCrashScreen(previousCrash);
                return;
            }
            onCreateInternal(savedInstanceState);
        } catch (Throwable error) {
            EcoLlamadaApp.writeCrashLog(this, error);
            showCrashScreen(EcoLlamadaApp.stackTrace(error));
        }
    }

    private void onCreateInternal(Bundle savedInstanceState) {
        prefs = new Prefs(this);
        initPalette();
        applySystemBars();
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("current_tab", 0);
        }
        store = RecordingStore.get(this);
        Util.ensureChannels(this);
        buildUi();
        RecordingEngine.get().addListener(this);
        refreshAll();
        handler.post(ticker);
        if (!prefs.legalNoticeSeen()) showLegalNotice();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("current_tab", currentTab);
    }

    private void initPalette() {
        int mode = prefs.themeMode();
        if (mode == 2) {
            darkTheme = false;
        } else if (mode == 0) {
            int night = getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK;
            darkTheme = night != Configuration.UI_MODE_NIGHT_NO;
        } else {
            darkTheme = true;
        }
        if (darkTheme) {
            BG = Color.parseColor("#121212");
            SURFACE = Color.parseColor("#1E1E1E");
            SURFACE_2 = Color.parseColor("#2A2A2A");
            TEXT = Color.parseColor("#EAD9A8");
            MUTED = Color.parseColor("#C9A86A");
            ACCENT = Color.parseColor("#D4AF37");
            SELECTED_BG = Color.parseColor("#3A2E12");
            ON_ACCENT = Color.parseColor("#17130A");
            BORDER = Color.parseColor("#4A3F28");
            DANGER_BG = Color.parseColor("#3A211D");
            AMBER = Color.parseColor("#FFC857");
            RED = Color.parseColor("#FF7B72");
            GREEN = Color.parseColor("#A8D08D");
        } else {
            BG = Color.parseColor("#EFE7D8");
            SURFACE = Color.parseColor("#F7F0E1");
            SURFACE_2 = Color.parseColor("#E4D8BF");
            TEXT = Color.parseColor("#3B2F16");
            MUTED = Color.parseColor("#75613A");
            ACCENT = Color.parseColor("#8C6A12");
            SELECTED_BG = Color.parseColor("#E8D39A");
            ON_ACCENT = Color.parseColor("#FFF8E6");
            BORDER = Color.parseColor("#CDBB92");
            DANGER_BG = Color.parseColor("#F3D9D2");
            AMBER = Color.parseColor("#9A6200");
            RED = Color.parseColor("#B3261E");
            GREEN = Color.parseColor("#2E6B30");
        }
    }

    private void applySystemBars() {
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        int flags = getWindow().getDecorView().getSystemUiVisibility();
        if (darkTheme) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void showCrashScreen(final String details) {
        crashScreenShown = true;
        handler.removeCallbacks(ticker);
        try {
            getWindow().setStatusBarColor(Color.parseColor("#121212"));
            getWindow().setNavigationBarColor(Color.parseColor("#121212"));
        } catch (Throwable ignored) {
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#121212"));
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(18), dp(18), dp(18), dp(24));

        TextView title = new TextView(this);
        title.setText("EcoLlamada encontró un error al abrir");
        title.setTextSize(22);
        title.setTextColor(Color.parseColor("#EAD9A8"));
        title.setTypeface(Typeface.DEFAULT_BOLD);
        container.addView(title);

        TextView explanation = new TextView(this);
        explanation.setText("Tus grabaciones no se han borrado. Haz una captura de esta "
                + "pantalla o comparte el registro para poder corregir la causa exacta. "
                + "No desinstales la app ni borres sus datos.");
        explanation.setTextSize(15);
        explanation.setTextColor(Color.parseColor("#C9A86A"));
        explanation.setPadding(0, dp(10), 0, dp(14));
        container.addView(explanation);

        Button share = new Button(this);
        share.setText("Compartir registro del error");
        share.setAllCaps(false);
        share.setTextColor(Color.parseColor("#17130A"));
        share.setBackgroundColor(Color.parseColor("#D4AF37"));
        share.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent intent = new Intent(Intent.ACTION_SEND);
                intent.setType("text/plain");
                intent.putExtra(Intent.EXTRA_SUBJECT, "Error de EcoLlamada " + APP_VERSION);
                intent.putExtra(Intent.EXTRA_TEXT, details);
                try {
                    startActivity(Intent.createChooser(intent, "Compartir registro"));
                } catch (ActivityNotFoundException ignored) {
                    Toast.makeText(MainActivity.this,
                            "No hay una app para compartir el registro",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
        container.addView(share);

        Button retry = new Button(this);
        retry.setText("Borrar registro e intentar abrir de nuevo");
        retry.setAllCaps(false);
        retry.setTextColor(Color.parseColor("#EAD9A8"));
        retry.setBackgroundColor(Color.parseColor("#2A2A2A"));
        LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        retryParams.setMargins(0, dp(10), 0, dp(16));
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                EcoLlamadaApp.clearCrashLog(MainActivity.this);
                recreate();
            }
        });
        container.addView(retry, retryParams);

        TextView log = new TextView(this);
        log.setText(details);
        log.setTextSize(12);
        log.setTextColor(Color.parseColor("#EAD9A8"));
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        container.addView(log);

        scroll.addView(container);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (crashScreenShown || prefs == null || store == null) return;
        try {
            refreshAll();
        } catch (Throwable error) {
            EcoLlamadaApp.writeCrashLog(this, error);
            showCrashScreen(EcoLlamadaApp.stackTrace(error));
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        RecordingEngine.get().removeListener(this);
        releasePlayer();
        super.onDestroy();
    }

    private void refreshAll() {
        CallAccessibilityService.refreshRegistrationIfRunning();
        refreshSetup();
        refreshList();
        refreshSettings();
        refreshDiagnostics();
        updateBanner();
    }

    // ------------------------------------------------------------------ construcción UI

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        return rounded(color, radiusDp, BORDER, 1);
    }

    private GradientDrawable rounded(int color, int radiusDp, int strokeColor, int strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    private TextView text(String value, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLineSpacing(0, 1.12f);
        return tv;
    }

    private Button button(String label, int bgColor, int textColor) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setTextColor(textColor);
        b.setAllCaps(false);
        b.setBackground(rounded(bgColor, 12));
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setMinHeight(dp(48));
        return b;
    }

    private LinearLayout verticalCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(SURFACE, 16));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        return card;
    }

    private void addSpacer(LinearLayout parent, int heightDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(18), dp(16), dp(18), dp(8));
        TextView title = text("● EcoLlamada", 28, TEXT, true);
        TextView subtitle = text(
                "Tus llamadas, guardadas solo en tu móvil. Sin internet, sin cuentas, sin dependencias.",
                14, MUTED, false);
        header.addView(title);
        header.addView(subtitle);
        root.addView(header);

        FrameLayout content = new FrameLayout(this);
        recordingsTab = buildRecordingsTab();
        settingsTab = buildSettingsTab();
        helpTab = buildHelpTab();
        content.addView(recordingsTab);
        content.addView(settingsTab);
        content.addView(helpTab);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        playerPanel = buildPlayerPanel();
        playerPanel.setVisibility(View.GONE);
        root.addView(playerPanel);

        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(dp(10), dp(8), dp(10), dp(12));
        tabBar.setBackgroundColor(SURFACE);
        tabRecordingsButton = button("Grabaciones", SELECTED_BG, TEXT);
        tabSettingsButton = button("Ajustes", SURFACE_2, MUTED);
        tabHelpButton = button("Ayuda", SURFACE_2, MUTED);
        LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabParams.setMargins(dp(4), 0, dp(4), 0);
        tabBar.addView(tabRecordingsButton, tabParams);
        tabBar.addView(tabSettingsButton, tabParams);
        tabBar.addView(tabHelpButton, tabParams);
        tabRecordingsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(0); }
        });
        tabSettingsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(1); }
        });
        tabHelpButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTab(2); }
        });
        root.addView(tabBar);

        setContentView(root);
        showTab(currentTab);
    }

    private void showTab(int index) {
        currentTab = index;
        recordingsTab.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        settingsTab.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        helpTab.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        styleTab(tabRecordingsButton, index == 0);
        styleTab(tabSettingsButton, index == 1);
        styleTab(tabHelpButton, index == 2);
        if (index == 2) refreshDiagnostics();
    }

    private void styleTab(Button b, boolean selected) {
        b.setBackground(rounded(selected ? SELECTED_BG : SURFACE_2, 12,
                selected ? ACCENT : BORDER, selected ? 2 : 1));
        b.setTextColor(selected ? (darkTheme ? ACCENT : TEXT) : MUTED);
        b.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private View buildRecordingsTab() {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setPadding(dp(14), dp(6), dp(14), dp(6));

        setupCard = verticalCard();
        tab.addView(setupCard);
        addSpacer(tab, 10);

        banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.VERTICAL);
        banner.setBackground(rounded(DANGER_BG, 16, RED, 1));
        banner.setPadding(dp(16), dp(12), dp(16), dp(12));
        bannerText = text("", 16, TEXT, true);
        banner.addView(bannerText);
        banner.setVisibility(View.GONE);
        tab.addView(banner);
        addSpacer(tab, 10);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        manualButton = button("● Grabación manual", RED, Color.WHITE);
        Button importButton = button("Importar audio", SURFACE_2, TEXT);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f);
        half.setMargins(0, 0, dp(8), 0);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actions.addView(manualButton, half);
        actions.addView(importButton, half2);
        manualButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onManualButton(); }
        });
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { importAudio(); }
        });
        tab.addView(actions);
        addSpacer(tab, 10);

        searchEdit = new EditText(this);
        searchEdit.setHint("Buscar por nombre, número o nota…");
        searchEdit.setHintTextColor(MUTED);
        searchEdit.setTextColor(TEXT);
        searchEdit.setTextSize(16);
        searchEdit.setSingleLine(true);
        searchEdit.setBackground(rounded(SURFACE, 12));
        searchEdit.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { refreshList(); }
        });
        tab.addView(searchEdit);
        addSpacer(tab, 8);

        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        Spinner filterSpinner = makeSpinner(
                new String[]{"Todas", "Favoritas", "Entrantes", "Salientes", "Manuales", "Con notas"},
                prefs.filterMode(),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        prefs.setFilterMode(pos);
                        refreshList();
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
        Spinner sortSpinner = makeSpinner(
                new String[]{"Más recientes", "Más antiguas", "Nombre", "Duración", "Tamaño"},
                prefs.sortMode(),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        prefs.setSortMode(pos);
                        refreshList();
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        spinnerParams.setMargins(0, 0, dp(8), 0);
        filters.addView(filterSpinner, spinnerParams);
        filters.addView(sortSpinner, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tab.addView(filters);
        addSpacer(tab, 6);

        statsText = text("", 13, MUTED, false);
        tab.addView(statsText);
        addSpacer(tab, 6);

        emptyText = text("Todavía no hay grabaciones.\n\n"
                        + "Completa la puesta en marcha de arriba y haz una llamada de prueba: "
                        + "se guardará aquí automáticamente con el nombre y el número.",
                15, MUTED, false);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(18), dp(28), dp(18), dp(28));
        tab.addView(emptyText);

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(10));
        listView.setBackgroundColor(Color.TRANSPARENT);
        adapter = new RecordingAdapter();
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                openActions(currentList.get(pos));
            }
        });
        listView.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                openActions(currentList.get(pos));
                return true;
            }
        });
        tab.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return tab;
    }

    private Spinner makeSpinner(String[] items, int selected,
                                AdapterView.OnItemSelectedListener listener) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_spinner_item, items) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convert, parent);
                tv.setTextColor(TEXT);
                tv.setTextSize(15);
                tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                return tv;
            }
            @Override public View getDropDownView(int pos, View convert, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(pos, convert, parent);
                tv.setTextColor(TEXT);
                tv.setBackgroundColor(SURFACE_2);
                tv.setPadding(dp(14), dp(14), dp(14), dp(14));
                return tv;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(rounded(SURFACE, 12));
        if (selected >= 0 && selected < items.length) spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(listener);
        return spinner;
    }

    private LinearLayout buildPlayerPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(SURFACE);
        panel.setPadding(dp(16), dp(10), dp(16), dp(10));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        playerTitle = text("", 16, TEXT, true);
        Button close = button("✕", SURFACE_2, MUTED);
        close.setMinHeight(dp(40));
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                releasePlayer();
                playerPanel.setVisibility(View.GONE);
            }
        });
        titleRow.addView(playerTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleRow.addView(close);
        panel.addView(titleRow);

        playerSeek = new SeekBar(this);
        playerSeek.setProgressTintList(ColorStateList.valueOf(ACCENT));
        playerSeek.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));
        playerSeek.setThumbTintList(ColorStateList.valueOf(ACCENT));
        playerSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && player != null) {
                    playerTime.setText(Util.formatDuration(progress) + " / "
                            + Util.formatDuration(player.getDuration()));
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (player != null) player.seekTo(sb.getProgress());
            }
        });
        panel.addView(playerSeek);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        Button back = button("−10 s", SURFACE_2, TEXT);
        playPauseButton = button("⏸ Pausa", SELECTED_BG, TEXT);
        Button forward = button("+10 s", SURFACE_2, TEXT);
        speedButton = button("1×", SURFACE_2, TEXT);
        playerTime = text("0:00 / 0:00", 13, MUTED, false);
        playerTime.setGravity(Gravity.END);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.setMargins(0, 0, dp(8), 0);
        controls.addView(back, cp);
        controls.addView(playPauseButton, cp);
        controls.addView(forward, cp);
        controls.addView(speedButton, cp);
        controls.addView(playerTime, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { seekBy(-10000); }
        });
        forward.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { seekBy(10000); }
        });
        playPauseButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlayPause(); }
        });
        speedButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleSpeed(); }
        });
        panel.addView(controls);
        return panel;
    }

    // ------------------------------------------------------------------ ajustes

    private View buildSettingsTab() {
        ScrollView scroll = new ScrollView(this);
        settingsContainer = new LinearLayout(this);
        settingsContainer.setOrientation(LinearLayout.VERTICAL);
        settingsContainer.setPadding(dp(14), dp(6), dp(14), dp(20));
        scroll.addView(settingsContainer);
        return scroll;
    }

    private void addSectionTitle(LinearLayout parent, String title) {
        TextView tv = text(title, 18, ACCENT, true);
        tv.setPadding(0, dp(14), 0, dp(8));
        parent.addView(tv);
    }

    private ColorStateList switchColors(int checkedColor, int uncheckedColor) {
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_checked},
                        new int[]{-android.R.attr.state_checked}
                },
                new int[]{checkedColor, uncheckedColor});
    }

    private void updateSwitchAppearance(LinearLayout card, TextView stateText,
                                        Switch sw, String title) {
        boolean checked = sw.isChecked();
        stateText.setText(checked ? "● Activado" : "○ Desactivado");
        stateText.setTextColor(checked ? ACCENT : MUTED);
        card.setBackground(rounded(SURFACE, 16,
                checked ? ACCENT : BORDER, checked ? 2 : 1));
        sw.setContentDescription(title + ": " + (checked ? "activado" : "desactivado"));
    }

    private void addSwitchRow(LinearLayout parent, final String title, String description,
                              boolean checked, final Switch.OnCheckedChangeListener listener) {
        final LinearLayout card = verticalCard();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 16, TEXT, true));
        if (description != null && !description.isEmpty()) {
            texts.addView(text(description, 13, MUTED, false));
        }

        LinearLayout switchColumn = new LinearLayout(this);
        switchColumn.setOrientation(LinearLayout.VERTICAL);
        switchColumn.setGravity(Gravity.CENTER_HORIZONTAL);
        final Switch sw = new Switch(this);
        sw.setChecked(checked);
        // Activado: pulgar dorado vivo sobre pista dorada oscura.
        // Desactivado: pulgar y pista grises, sin dorado.
        sw.setThumbTintList(switchColors(
                darkTheme ? Color.parseColor("#FFD166") : ACCENT,
                darkTheme ? Color.parseColor("#8A8A8A") : Color.parseColor("#8D8574")));
        sw.setTrackTintList(switchColors(
                darkTheme ? Color.parseColor("#8A6D1F") : Color.parseColor("#D9BE72"),
                darkTheme ? Color.parseColor("#3A3A3A") : Color.parseColor("#CFC4AC")));
        final TextView stateText = text("", 12, MUTED, true);
        stateText.setGravity(Gravity.CENTER);
        updateSwitchAppearance(card, stateText, sw, title);
        sw.setOnCheckedChangeListener(new Switch.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                updateSwitchAppearance(card, stateText, sw, title);
                if (listener != null) listener.onCheckedChanged(b, v);
            }
        });
        switchColumn.addView(sw);
        switchColumn.addView(stateText);

        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(
                dp(92), ViewGroup.LayoutParams.WRAP_CONTENT);
        switchParams.setMargins(dp(10), 0, 0, 0);
        row.addView(switchColumn, switchParams);
        card.addView(row);
        parent.addView(card);
        addSpacer(parent, 8);
    }

    private Spinner addSpinnerRow(LinearLayout parent, String title, String description,
                               String[] labels, int selectedIndex,
                               AdapterView.OnItemSelectedListener listener) {
        LinearLayout card = verticalCard();
        card.addView(text(title, 16, TEXT, true));
        if (description != null && !description.isEmpty()) {
            card.addView(text(description, 13, MUTED, false));
            addSpacer(card, 8);
        }
        Spinner spinner = makeSpinner(labels, selectedIndex, listener);
        card.addView(spinner);
        parent.addView(card);
        addSpacer(parent, 8);
        return spinner;
    }

    private int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) if (values[i] == value) return i;
        return 0;
    }

    private void refreshSettings() {
        if (settingsContainer == null) return;
        buildingSettings = true;
        settingsContainer.removeAllViews();

        addSectionTitle(settingsContainer, "Apariencia");
        themeUserTouched = false;
        Spinner themeSpinner = addSpinnerRow(settingsContainer, "Tema",
                "Oscuro dorado: gris casi negro con letras doradas. "
                        + "Claro suave: fondo arena cálido, sin blanco cegador.",
                new String[]{"Seguir el sistema", "Oscuro dorado", "Claro suave"},
                Math.max(0, Math.min(2, prefs.themeMode())),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        // Spinner also reports its initial selection without
                        // user interaction. Only a real touch/key press may
                        // change the theme; otherwise recreate() can loop.
                        if (!themeUserTouched || buildingSettings
                                || pos == prefs.themeMode()
                                || isFinishing() || isDestroyed()) return;
                        prefs.setThemeMode(pos);
                        recreate();
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
        themeSpinner.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    themeUserTouched = true;
                }
                return false;
            }
        });
        themeSpinner.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                                || keyCode == KeyEvent.KEYCODE_ENTER
                                || keyCode == KeyEvent.KEYCODE_SPACE)) {
                    themeUserTouched = true;
                }
                return false;
            }
        });

        addSectionTitle(settingsContainer, "Grabación automática");
        addSwitchRow(settingsContainer, "Grabar llamadas automáticamente",
                "Al descolgar empieza a grabar y al colgar guarda el archivo con nombre y número.",
                prefs.autoRecord(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                        if (!buildingSettings) prefs.setAutoRecord(v);
                    }
                });
        addSwitchRow(settingsContainer, "Llamadas entrantes", null, prefs.recordIncoming(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                        if (!buildingSettings) prefs.setRecordIncoming(v);
                    }
                });
        addSwitchRow(settingsContainer, "Llamadas salientes", null, prefs.recordOutgoing(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                        if (!buildingSettings) prefs.setRecordOutgoing(v);
                    }
                });
        final int[] minValues = {0, 2, 5, 10};
        addSpinnerRow(settingsContainer, "Descartar grabaciones muy cortas",
                "Útil para no guardar descuelgues accidentales.",
                new String[]{"Guardar todas", "Menos de 2 segundos",
                        "Menos de 5 segundos", "Menos de 10 segundos"},
                indexOf(minValues, prefs.minDurationSec()),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        if (!buildingSettings) prefs.setMinDurationSec(minValues[pos]);
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
        addSwitchRow(settingsContainer, "Activar altavoz automáticamente",
                "La voz del interlocutor se graba mucho mejor, pero la llamada sonará por el altavoz. "
                        + "Desactivado por defecto.",
                prefs.autoSpeaker(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, final boolean v) {
                        if (buildingSettings) return;
                        if (!v) {
                            prefs.setAutoSpeaker(false);
                            return;
                        }
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("¿Activar el altavoz en cada llamada?")
                                .setMessage("Al empezar a grabar, EcoLlamada pondrá el altavoz y lo "
                                        + "restaurará al colgar. Se oirá a la otra persona en la habitación. "
                                        + "Es la forma más fiable de que su voz quede clara en la grabación.")
                                .setPositiveButton("Activar", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) {
                                        prefs.setAutoSpeaker(true);
                                    }
                                })
                                .setNegativeButton("Cancelar", new DialogInterface.OnClickListener() {
                                    @Override public void onClick(DialogInterface d, int w) {
                                        refreshSettings();
                                    }
                                })
                                .show();
                    }
                });

        addSectionTitle(settingsContainer, "Calidad de audio");
        addSwitchRow(settingsContainer, "Nivelación automática de volumen",
                "Sube la voz floja del interlocutor y contiene la tuya para que se oigan parejas.",
                prefs.gainEnabled(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                        if (!buildingSettings) prefs.setGainEnabled(v);
                    }
                });
        addSpinnerRow(settingsContainer, "Fuerza de la nivelación",
                "Fuerte ayuda con el auricular pegado a la oreja, pero sube también el ruido.",
                new String[]{"Suave", "Normal", "Fuerte"},
                Math.max(0, Math.min(2, prefs.gainStrength() - 1)),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        if (!buildingSettings) prefs.setGainStrength(pos + 1);
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });
        final int[] bitrates = {24000, 32000, 48000, 64000};
        addSpinnerRow(settingsContainer, "Calidad AAC (M4A)",
                "48 kbps ≈ 21 MB por hora. 24 kbps ≈ 11 MB por hora, suficiente para voz.",
                new String[]{"24 kbps · muy ligero", "32 kbps · ligero",
                        "48 kbps · recomendado", "64 kbps · máxima"},
                indexOf(bitrates, prefs.bitrate()),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        if (!buildingSettings) prefs.setBitrate(bitrates[pos]);
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });

        addSectionTitle(settingsContainer, "Organización y avisos");
        addSwitchRow(settingsContainer, "Avisar al guardar una grabación",
                "Notificación con el nombre y la duración al terminar la llamada.",
                prefs.notifyOnFinish(),
                new Switch.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean v) {
                        if (!buildingSettings) prefs.setNotifyOnFinish(v);
                    }
                });
        final int[] retentions = {0, 30, 90, 180, 365};
        addSpinnerRow(settingsContainer, "Borrar grabaciones antiguas",
                "Las favoritas nunca se borran automáticamente.",
                new String[]{"Conservar siempre", "A los 30 días", "A los 90 días",
                        "A los 180 días", "Al año"},
                indexOf(retentions, prefs.retentionDays()),
                new AdapterView.OnItemSelectedListener() {
                    @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                        if (!buildingSettings) prefs.setRetentionDays(retentions[pos]);
                    }
                    @Override public void onNothingSelected(AdapterView<?> p) {}
                });

        Button exportAll = button("Exportar todas en un ZIP", SURFACE_2, TEXT);
        exportAll.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportAllZip(); }
        });
        settingsContainer.addView(exportAll);
        addSpacer(settingsContainer, 8);

        Button deleteNonFavorites = button("Borrar todas excepto favoritas", SURFACE_2, RED);
        deleteNonFavorites.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDeleteNonFavorites(); }
        });
        settingsContainer.addView(deleteNonFavorites);
        addSpacer(settingsContainer, 8);

        addSectionTitle(settingsContainer, "Permisos y sistema");
        Button permissions = button("Permisos de la app", SURFACE_2, TEXT);
        permissions.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openAppInfo(); }
        });
        settingsContainer.addView(permissions);
        addSpacer(settingsContainer, 8);
        Button accessibility = button("Servicio de accesibilidad", SURFACE_2, TEXT);
        accessibility.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openAccessibilitySettings(); }
        });
        settingsContainer.addView(accessibility);
        addSpacer(settingsContainer, 8);
        Button battery = button("Batería: no suspender EcoLlamada", SURFACE_2, TEXT);
        battery.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openBatterySettings(); }
        });
        settingsContainer.addView(battery);

        addSectionTitle(settingsContainer, "Contacto y apoyo");
        LinearLayout supportCard = verticalCard();
        supportCard.addView(text(
                "EcoLlamada es gratuita y todas sus funciones están disponibles sin pagar. "
                        + "Si algo falla o tienes una sugerencia, escríbeme a " + CONTACT_EMAIL + ".\n\n"
                        + "Si te resulta útil y quieres apoyar su mantenimiento, puedes hacer una "
                        + "donación voluntaria con PayPal. No desbloquea funciones ni ventajas: "
                        + "quien dona y quien no dona usan exactamente la misma aplicación.",
                14, TEXT, false));
        addSpacer(supportCard, 12);
        Button contact = button("✉ Contactar por correo", SELECTED_BG, TEXT);
        contact.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openContactEmail(); }
        });
        supportCard.addView(contact);
        addSpacer(supportCard, 8);
        Button donate = button("♥ Donar con PayPal", ACCENT, ON_ACCENT);
        donate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openDonationPage(); }
        });
        supportCard.addView(donate);
        supportCard.addView(text("paypal.me/DarkSchneideR", 13, MUTED, false));
        settingsContainer.addView(supportCard);

        buildingSettings = false;
    }

    private void openContactEmail() {
        String subject = "EcoLlamada " + APP_VERSION + ": ayuda o sugerencia";
        String body = "Hola Oscar,\n\n"
                + "Describe aquí el problema o la sugerencia:\n\n\n"
                + "--- Datos para ayudar a diagnosticar (puedes borrarlos) ---\n"
                + "EcoLlamada: " + APP_VERSION + "\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Dispositivo: " + Build.MANUFACTURER + " " + Build.MODEL + "\n";
        Uri uri = Uri.parse("mailto:" + CONTACT_EMAIL
                + "?subject=" + Uri.encode(subject)
                + "&body=" + Uri.encode(body));
        Intent intent = new Intent(Intent.ACTION_SENDTO, uri);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "No hay una app de correo configurada. Escríbeme a " + CONTACT_EMAIL,
                    Toast.LENGTH_LONG).show();
        }
    }

    private void openDonationPage() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    "No se pudo abrir el navegador. La dirección es paypal.me/DarkSchneideR",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ ayuda

    private View buildHelpTab() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(14), dp(6), dp(14), dp(24));

        addSectionTitle(container, "Diagnóstico");
        LinearLayout diagCard = verticalCard();
        diagnosticsText = text("", 14, TEXT, false);
        diagCard.addView(diagnosticsText);
        container.addView(diagCard);

        addSectionTitle(container, "La verdad sobre grabar llamadas en Android");
        container.addView(helpCard(
                "Android reserva el audio interno de la llamada (ambas voces en digital) "
                        + "a las apps del sistema. Ninguna app instalable, ni esta ni las de la tienda, "
                        + "puede obtener ese permiso: por eso casi todas graban solo tu voz o silencio.\n\n"
                        + "EcoLlamada usa la vía que Android deja a la accesibilidad: captura el micrófono "
                        + "sin que el sistema lo silencie durante la llamada y nivela el volumen. "
                        + "Tu voz se oye clara. La del interlocutor llega al micrófono desde el auricular: "
                        + "débil pegado a la oreja, buena con el altavoz/manos libres y casi nula con "
                        + "auriculares Bluetooth o de cable.\n\n"
                        + "Si tu Samsung ofrece grabación nativa en Teléfono → ⋮ → Ajustes → Grabar llamadas, "
                        + "úsala: es la única vía digital perfecta. En muchos Galaxy europeos esa opción "
                        + "viene oculta por región."));
        addSectionTitle(container, "Puesta en marcha paso a paso");
        container.addView(helpCard(
                "1. Concede los permisos desde la tarjeta de la pestaña Grabaciones.\n"
                        + "2. Como la app se instala fuera de la tienda, Android puede bloquear la accesibilidad: "
                        + "ve a Ajustes → Aplicaciones → EcoLlamada → ⋮ → «Permitir ajustes restringidos» "
                        + "y confirma con tu PIN/huella.\n"
                        + "3. Activa Ajustes → Accesibilidad → Aplicaciones instaladas → EcoLlamada.\n"
                        + "4. En Samsung, protege la app de la batería: Ajustes → Batería → Límites de uso "
                        + "en segundo plano → Aplicaciones que nunca se suspenden → añade EcoLlamada.\n"
                        + "5. Haz una llamada de prueba de 20 segundos hablando ambas personas. "
                        + "Al colgar debe aparecer aquí con nombre, número y duración."));
        addSectionTitle(container, "Permisos: solo los mínimos");
        container.addView(helpCard(
                "• Micrófono: grabar el audio.\n"
                        + "• Teléfono: saber cuándo se descuelga y se cuelga.\n"
                        + "• Registro de llamadas: poner nombre, número y dirección al archivo.\n"
                        + "• Notificaciones: avisarte de que se está grabando y de que se guardó.\n"
                        + "• Accesibilidad (sin leer la pantalla): que Android no silencie el micrófono en llamada.\n\n"
                        + "No pide internet, contactos, almacenamiento, ubicación, SMS ni cámara. "
                        + "Sin permiso de internet, nada puede salir del móvil salvo que tú compartas "
                        + "o exportes un archivo."));
        addSectionTitle(container, "Dónde se guardan y cómo sacarlas");
        container.addView(helpCard(
                "En el espacio privado de la app, organizadas por año y mes, con nombres como "
                        + "2026-12-26_15-30-00_Entrante_María_600123123.m4a. Al desinstalar la app se borran: "
                        + "exporta antes lo importante.\n\n"
                        + "Toca una grabación para reproducirla, renombrarla, ponerle nota o favorita, "
                        + "compartirla con otra app o exportarla a la carpeta que elijas. "
                        + "En Ajustes puedes exportar todas en un ZIP con un índice CSV."));
        addSectionTitle(container, "Si algo falla");
        container.addView(helpCard(
                "• No graba nada: revisa permisos y que la accesibilidad sigue activada "
                        + "(las actualizaciones del sistema a veces la apagan).\n"
                        + "• Solo se te oye a ti: estabas con auriculares o el auricular muy pegado. "
                        + "Prueba con altavoz o activa «Activar altavoz automáticamente» en Ajustes.\n"
                        + "• Se oye muy flojo al otro: sube la nivelación a «Fuerte».\n"
                        + "• Sin nombre/número: falta el permiso de registro de llamadas, o el número era oculto.\n"
                        + "• La app se cierra en segundo plano: quítala de la suspensión de batería de Samsung.\n"
                        + "• Llamadas de WhatsApp/Telegram: esta versión graba llamadas telefónicas normales, "
                        + "no llamadas dentro de otras apps."));
        addSectionTitle(container, "Legalidad en España");
        container.addView(helpCard(
                "En España, grabar una conversación en la que participas no vulnera el secreto de las "
                        + "comunicaciones, aunque la otra persona no lo sepa. Otra cosa es difundirla: "
                        + "publicar o reenviar el audio puede vulnerar la intimidad de la otra persona. "
                        + "Grabar conversaciones ajenas en las que no participas sí puede ser delito. "
                        + "Esto es orientación general, no asesoramiento jurídico."));

        addSectionTitle(container, "Privacidad y términos de uso");
        container.addView(helpCard(
                "Privacidad: EcoLlamada no tiene cuentas, publicidad, analítica ni permiso de internet. "
                        + "Las grabaciones, nombres, números y notas se guardan solo en el espacio privado "
                        + "de la app en tu móvil y no se envían a ningún servidor. Solo salen del dispositivo "
                        + "si tú las compartes o exportas. Si escribes al correo de contacto o donas con PayPal, "
                        + "esos servicios externos tratarán los datos que tú les facilites según sus propias políticas.\n\n"
                        + "Uso responsable: usa EcoLlamada solo en llamadas en las que participes y cumpliendo la ley "
                        + "de tu país, incluido pedir consentimiento cuando sea obligatorio. No la uses para grabar "
                        + "conversaciones ajenas ni para difundir grabaciones vulnerando la intimidad de otras personas.\n\n"
                        + "Limitaciones: la grabación depende del móvil, de Android y de los permisos concedidos; "
                        + "no se garantiza que todas las llamadas se graben ni que ambas voces se oigan igual en todos "
                        + "los dispositivos. Exporta las grabaciones importantes, porque al desinstalar la app o borrar "
                        + "sus datos se eliminan las copias internas.\n\n"
                        + "Contacto: " + CONTACT_EMAIL + ". La donación de PayPal es voluntaria, no es una compra "
                        + "y no desbloquea funciones ni ventajas."));
        TextView version = text("EcoLlamada " + APP_VERSION
                        + " · Java puro, APIs de Android, cero dependencias.",
                13, MUTED, false);
        version.setPadding(0, dp(18), 0, 0);
        container.addView(version);

        scroll.addView(container);
        return scroll;
    }

    private LinearLayout helpCard(String body) {
        LinearLayout card = verticalCard();
        card.addView(text(body, 14, TEXT, false));
        return card;
    }

    private void refreshDiagnostics() {
        if (diagnosticsText == null) return;
        boolean mic = Util.hasPermission(this, Manifest.permission.RECORD_AUDIO);
        boolean phone = Util.hasPermission(this, Manifest.permission.READ_PHONE_STATE);
        boolean callLog = Util.hasPermission(this, Manifest.permission.READ_CALL_LOG);
        boolean notifications = Build.VERSION.SDK_INT < 33
                || Util.hasPermission(this, Manifest.permission.POST_NOTIFICATIONS);
        boolean accessibility = Util.isAccessibilityEnabled(this);
        long free = 0;
        try {
            free = new StatFs(getFilesDir().getAbsolutePath()).getAvailableBytes();
        } catch (Exception ignored) {
        }
        StringBuilder sb = new StringBuilder();
        sb.append(Util.androidVersionLabel()).append("\n\n");
        sb.append(check(mic)).append(" Micrófono\n");
        sb.append(check(phone)).append(" Estado del teléfono\n");
        sb.append(check(callLog)).append(" Registro de llamadas (nombre y número)\n");
        sb.append(check(notifications)).append(" Notificaciones\n");
        sb.append(check(accessibility)).append(" Accesibilidad EcoLlamada\n\n");
        sb.append("Grabaciones: ").append(store.count())
                .append(" · ").append(Util.formatSize(store.totalSizeBytes())).append("\n");
        sb.append("Espacio libre: ").append(Util.formatSize(free)).append("\n");
        sb.append("Estado: ").append(RecordingEngine.get().isRecording()
                ? "grabando ahora" : "en espera");
        String error = RecordingEngine.get().lastError();
        if (error != null && !error.isEmpty()) {
            sb.append("\nÚltimo error: ").append(error);
        }
        diagnosticsText.setText(sb.toString());
    }

    private String check(boolean ok) {
        return ok ? "✓" : "✗";
    }

    // ------------------------------------------------------------------ puesta en marcha

    private void refreshSetup() {
        if (setupCard == null) return;
        setupCard.removeAllViews();
        boolean mic = Util.hasPermission(this, Manifest.permission.RECORD_AUDIO);
        boolean phone = Util.hasPermission(this, Manifest.permission.READ_PHONE_STATE);
        boolean callLog = Util.hasPermission(this, Manifest.permission.READ_CALL_LOG);
        boolean accessibility = Util.isAccessibilityEnabled(this);
        boolean essentialOk = mic && phone && callLog && accessibility;

        if (essentialOk) {
            setupCard.addView(text("✓ Listo para grabar llamadas automáticamente",
                    16, GREEN, true));
            setupCard.addView(text(
                    "Consejo: con el altavoz/manos libres la otra voz se graba mucho mejor "
                            + "que con auriculares.", 13, MUTED, false));
            return;
        }

        setupCard.addView(text("Puesta en marcha", 17, TEXT, true));
        setupCard.addView(text(
                check(mic) + " Micrófono   " + check(phone) + " Teléfono   "
                        + check(callLog) + " Registro de llamadas   "
                        + check(accessibility) + " Accesibilidad",
                14, MUTED, false));
        addSpacer(setupCard, 10);

        if (!mic || !phone || !callLog) {
            Button permissions = button("1 · Conceder permisos", SELECTED_BG, TEXT);
            permissions.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { requestNeededPermissions(); }
            });
            setupCard.addView(permissions);
            addSpacer(setupCard, 8);
        }
        if (!accessibility) {
            Button restricted = button("2 · Permitir ajustes restringidos (info de la app)",
                    SURFACE_2, TEXT);
            restricted.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Toast.makeText(MainActivity.this,
                            "Toca ⋮ arriba a la derecha y elige «Permitir ajustes restringidos»",
                            Toast.LENGTH_LONG).show();
                    openAppInfo();
                }
            });
            setupCard.addView(restricted);
            addSpacer(setupCard, 8);
            Button acc = button("3 · Activar accesibilidad EcoLlamada", SELECTED_BG, TEXT);
            acc.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openAccessibilitySettings(); }
            });
            setupCard.addView(acc);
            addSpacer(setupCard, 8);
            setupCard.addView(text(
                    "La accesibilidad no lee tu pantalla: solo evita que Android silencie "
                            + "el micrófono durante la llamada.",
                    13, MUTED, false));
        }
    }

    private void requestNeededPermissions() {
        List<String> needed = new ArrayList<>();
        needed.add(Manifest.permission.RECORD_AUDIO);
        needed.add(Manifest.permission.READ_PHONE_STATE);
        needed.add(Manifest.permission.READ_CALL_LOG);
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        refreshAll();
    }

    private void openAppInfo() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void openAccessibilitySettings() {
        Toast.makeText(this,
                "Busca «EcoLlamada» en Aplicaciones instaladas y actívala",
                Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            Toast.makeText(this,
                    "En Samsung: Batería → Límites de uso en segundo plano → "
                            + "Aplicaciones que nunca se suspenden → EcoLlamada",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            openAppInfo();
        }
    }

    private void showLegalNotice() {
        new AlertDialog.Builder(this)
                .setTitle("Antes de grabar")
                .setMessage("EcoLlamada graba tus llamadas telefónicas y las guarda solo en tu móvil, "
                        + "con una notificación visible mientras graba.\n\n"
                        + "En España puedes grabar conversaciones en las que participas, pero difundir "
                        + "el audio puede vulnerar la intimidad de la otra persona. Úsala con cabeza.\n\n"
                        + "Aviso técnico honesto: Android no deja a ninguna app instalable acceder al audio "
                        + "interno de la llamada. Tu voz quedará clara; la del interlocutor se oirá mejor "
                        + "con el altavoz que con auriculares.")
                .setPositiveButton("Entendido", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        prefs.setLegalNoticeSeen();
                    }
                })
                .setCancelable(false)
                .show();
    }

    // ------------------------------------------------------------------ lista

    private void refreshList() {
        if (adapter == null) return;
        String query = searchEdit == null ? "" : searchEdit.getText().toString();
        List<Recording> result = store.list(query, prefs.filterMode(), prefs.sortMode());
        currentList.clear();
        currentList.addAll(result);
        adapter.notifyDataSetChanged();
        emptyText.setVisibility(currentList.isEmpty() ? View.VISIBLE : View.GONE);
        listView.setVisibility(currentList.isEmpty() ? View.GONE : View.VISIBLE);
        statsText.setText(store.count() + " grabaciones · "
                + Util.formatSize(store.totalSizeBytes()) + " en total"
                + (currentList.size() != store.count()
                        ? " · mostrando " + currentList.size() : ""));
        refreshDiagnostics();
    }

    private final class RecordingAdapter extends BaseAdapter {
        @Override public int getCount() { return currentList.size(); }
        @Override public Object getItem(int pos) { return currentList.get(pos); }
        @Override public long getItemId(int pos) { return currentList.get(pos).id; }

        @Override
        public View getView(int pos, View convertView, ViewGroup parent) {
            Recording rec = currentList.get(pos);
            LinearLayout card;
            TextView titleView;
            TextView whoView;
            TextView metaView;
            TextView extraView;
            if (convertView instanceof LinearLayout
                    && convertView.getTag() instanceof TextView[]) {
                card = (LinearLayout) convertView;
                TextView[] views = (TextView[]) convertView.getTag();
                titleView = views[0];
                whoView = views[1];
                metaView = views[2];
                extraView = views[3];
            } else {
                card = verticalCard();
                titleView = text("", 17, TEXT, true);
                whoView = text("", 14, ACCENT, false);
                metaView = text("", 13, MUTED, false);
                extraView = text("", 13, AMBER, false);
                card.addView(titleView);
                card.addView(whoView);
                card.addView(metaView);
                card.addView(extraView);
                card.setTag(new TextView[]{titleView, whoView, metaView, extraView});
            }
            titleView.setText((rec.favorite ? "★ " : "") + rec.title);
            whoView.setText(rec.directionLabel() + " · " + rec.whoLabel());
            metaView.setText(Util.formatDateTime(rec.startedAt)
                    + " · " + Util.formatDuration(rec.durationMs)
                    + " · " + Util.formatSize(rec.sizeBytes));
            StringBuilder extra = new StringBuilder();
            if (rec.notes != null && !rec.notes.trim().isEmpty()) {
                extra.append("Nota: ").append(rec.notes.trim());
            }
            if (rec.wasSilenced) {
                if (extra.length() > 0) extra.append("\n");
                extra.append("⚠ Android silenció parte de la captura");
            }
            extraView.setText(extra.toString());
            extraView.setVisibility(extra.length() == 0 ? View.GONE : View.VISIBLE);
            card.setBackground(rounded(
                    rec.id == playingId ? SELECTED_BG : SURFACE, 16,
                    rec.id == playingId ? ACCENT : BORDER,
                    rec.id == playingId ? 2 : 1));
            return card;
        }
    }

    // ------------------------------------------------------------------ acciones sobre una grabación

    private void addActionButton(LinearLayout parent, String label,
                                 int bgColor, int textColor, final Runnable action) {
        Button b = button(label, bgColor, textColor);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, 0, 0, dp(8));
        parent.addView(b, params);
    }

    private void openActions(final Recording rec) {
        StringBuilder details = new StringBuilder();
        details.append(rec.directionLabel()).append(" · ").append(rec.whoLabel()).append("\n");
        details.append(Util.formatDateTime(rec.startedAt))
                .append(" · ").append(Util.formatDuration(rec.durationMs))
                .append(" · ").append(Util.formatSize(rec.sizeBytes)).append("\n");
        details.append("Archivo: ").append(new File(rec.relativePath).getName());
        if (rec.wasSilenced) {
            details.append("\n⚠ Android silenció parte de la captura.");
        }
        if (rec.notes != null && !rec.notes.trim().isEmpty()) {
            details.append("\nNota: ").append(rec.notes.trim());
        }
        // Diálogo con botones explícitos dentro de un ScrollView.
        // No usar setMessage()+setItems(): en algunos Samsung la lista de
        // acciones quedaba fuera de la zona visible y solo se veía la info.
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(4));
        content.addView(text(details.toString(), 14, MUTED, false));
        addSpacer(content, 14);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(rec.title)
                .setView(new ScrollView(this) {{
                    addView(content);
                }})
                .setNegativeButton("Cerrar", null)
                .create();

        String playLabel = rec.id == playingId && player != null && player.isPlaying()
                ? "⏸ Pausar" : "▶ Reproducir";
        addActionButton(content, playLabel, ACCENT, ON_ACCENT, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                if (rec.id == playingId && player != null) togglePlayPause();
                else playRecording(rec);
            }
        });
        addActionButton(content, "Renombrar", SURFACE_2, TEXT, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                renameDialog(rec);
            }
        });
        addActionButton(content, "Editar nota", SURFACE_2, TEXT, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                noteDialog(rec);
            }
        });
        addActionButton(content,
                rec.favorite ? "Quitar de favoritas" : "★ Marcar favorita",
                SURFACE_2, TEXT, new Runnable() {
                    @Override public void run() {
                        dialog.dismiss();
                        rec.favorite = !rec.favorite;
                        store.update(rec);
                        refreshList();
                    }
                });
        addActionButton(content, "Compartir con otra app", SURFACE_2, TEXT, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                shareRecording(rec);
            }
        });
        addActionButton(content, "Exportar archivo…", SURFACE_2, TEXT, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                exportRecording(rec);
            }
        });
        addActionButton(content, "Eliminar", SURFACE_2, RED, new Runnable() {
            @Override public void run() {
                dialog.dismiss();
                confirmDelete(rec);
            }
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(rounded(SURFACE, 20, ACCENT, 1));
        }
    }

    private void styleDialogInput(EditText input) {
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setBackground(rounded(SURFACE_2, 12));
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
    }

    private void renameDialog(final Recording rec) {
        final EditText input = new EditText(this);
        input.setText(rec.title);
        input.setSelectAllOnFocus(true);
        input.setSingleLine(true);
        styleDialogInput(input);
        new AlertDialog.Builder(this)
                .setTitle("Renombrar grabación")
                .setMessage("También se renombrará el archivo de audio.")
                .setView(input)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String newTitle = input.getText().toString().trim();
                        if (newTitle.isEmpty()) {
                            Toast.makeText(MainActivity.this,
                                    "El nombre no puede quedar vacío", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (rec.id == playingId) {
                            releasePlayer();
                            playerPanel.setVisibility(View.GONE);
                        }
                        Recording renamed = store.rename(rec.id, newTitle);
                        Toast.makeText(MainActivity.this,
                                renamed == null ? "No se pudo renombrar" : "Renombrada",
                                Toast.LENGTH_SHORT).show();
                        refreshList();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void noteDialog(final Recording rec) {
        final EditText input = new EditText(this);
        input.setText(rec.notes == null ? "" : rec.notes);
        input.setHint("Ej.: me confirmaron el precio y la cita del martes");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(3);
        styleDialogInput(input);
        new AlertDialog.Builder(this)
                .setTitle("Nota")
                .setView(input)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        rec.notes = input.getText().toString().trim();
                        store.update(rec);
                        refreshList();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmDelete(final Recording rec) {
        new AlertDialog.Builder(this)
                .setTitle("¿Eliminar esta grabación?")
                .setMessage(rec.title + "\n\nSe borrará el archivo de audio. No se puede deshacer.")
                .setPositiveButton("Eliminar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        if (rec.id == playingId) {
                            releasePlayer();
                            playerPanel.setVisibility(View.GONE);
                        }
                        store.delete(rec.id);
                        refreshList();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void confirmDeleteNonFavorites() {
        List<Recording> all = store.list(null, RecordingStore.FILTER_ALL,
                RecordingStore.SORT_NEWEST);
        int count = 0;
        for (Recording r : all) if (!r.favorite) count++;
        if (count == 0) {
            Toast.makeText(this, "No hay grabaciones sin favorita", Toast.LENGTH_SHORT).show();
            return;
        }
        final int total = count;
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar " + total + " grabaciones?")
                .setMessage("Se conservarán solo las favoritas. No se puede deshacer. "
                        + "Si quieres una copia, exporta antes el ZIP.")
                .setPositiveButton("Borrar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        releasePlayer();
                        playerPanel.setVisibility(View.GONE);
                        List<Recording> list = store.list(null,
                                RecordingStore.FILTER_ALL, RecordingStore.SORT_NEWEST);
                        for (Recording r : list) if (!r.favorite) store.delete(r.id);
                        refreshList();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void shareRecording(Recording rec) {
        File file = store.fileFor(rec);
        if (!file.exists()) {
            Toast.makeText(this, "El archivo ya no existe", Toast.LENGTH_SHORT).show();
            refreshList();
            return;
        }
        Uri uri = FileShareProvider.uriFor(rec);
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType(Util.mimeForExtension(Util.extensionOf(file.getName())));
        intent.putExtra(Intent.EXTRA_STREAM, uri);
        intent.putExtra(Intent.EXTRA_SUBJECT, rec.title);
        intent.putExtra(Intent.EXTRA_TEXT, rec.title + " · "
                + Util.formatDateTime(rec.startedAt) + " · "
                + Util.formatDuration(rec.durationMs));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, "Compartir grabación"));
    }

    private void exportRecording(Recording rec) {
        pendingExportId = rec.id;
        File file = store.fileFor(rec);
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(Util.mimeForExtension(Util.extensionOf(file.getName())));
        intent.putExtra(Intent.EXTRA_TITLE, file.getName());
        startActivityForResult(intent, REQ_EXPORT_ONE);
    }

    private void exportAllZip() {
        if (store.count() == 0) {
            Toast.makeText(this, "No hay grabaciones que exportar", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE,
                "EcoLlamada_" + Util.fileTimestamp(System.currentTimeMillis()) + ".zip");
        startActivityForResult(intent, REQ_EXPORT_ALL);
    }

    private void importAudio() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        startActivityForResult(intent, REQ_IMPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (requestCode == REQ_EXPORT_ONE) {
            final long id = pendingExportId;
            runIo(new IoTask() {
                @Override public void run() throws Exception {
                    Recording rec = store.getById(id);
                    if (rec == null) throw new IllegalStateException("Grabación no encontrada");
                    File file = store.fileFor(rec);
                    InputStream in = new FileInputStream(file);
                    try {
                        OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                        if (out == null) throw new IOException("No se pudo abrir el destino");
                        try {
                            copyStream(in, out);
                        } finally {
                            out.close();
                        }
                    } finally {
                        in.close();
                    }
                }
            }, "Grabación exportada");
        } else if (requestCode == REQ_EXPORT_ALL) {
            runIo(new IoTask() {
                @Override public void run() throws Exception {
                    exportAllTo(uri);
                }
            }, "ZIP exportado con todas las grabaciones");
        } else if (requestCode == REQ_IMPORT) {
            runIo(new IoTask() {
                @Override public void run() throws Exception {
                    importFrom(uri);
                }
            }, "Audio importado");
        }
    }

    private interface IoTask {
        void run() throws Exception;
    }

    private void runIo(final IoTask task, final String successMessage) {
        new Thread(new Runnable() {
            @Override public void run() {
                String error = null;
                try {
                    task.run();
                } catch (Exception e) {
                    error = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                final String finalError = error;
                handler.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this,
                                finalError == null ? successMessage : "Error: " + finalError,
                                Toast.LENGTH_LONG).show();
                        refreshList();
                    }
                });
            }
        }, "ecollamada-io").start();
    }

    private void copyStream(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }

    private void exportAllTo(Uri destination) throws Exception {
        List<Recording> all = store.list(null, RecordingStore.FILTER_ALL,
                RecordingStore.SORT_OLDEST);
        OutputStream rawOut = getContentResolver().openOutputStream(destination, "wt");
        if (rawOut == null) throw new IOException("No se pudo abrir el destino");
        ZipOutputStream zip = new ZipOutputStream(rawOut);
        try {
            StringBuilder csv = new StringBuilder();
            csv.append("archivo,titulo,fecha,direccion,contacto,numero,duracion_segundos,tamano_bytes,favorita,nota\n");
            java.util.Set<String> usedNames = new java.util.HashSet<>();
            for (Recording rec : all) {
                File file = store.fileFor(rec);
                if (!file.exists()) continue;
                String entryName = file.getName();
                int suffix = 2;
                while (usedNames.contains(entryName)) {
                    entryName = Util.baseNameOf(file.getName()) + " (" + suffix + ")."
                            + Util.extensionOf(file.getName());
                    suffix++;
                }
                usedNames.add(entryName);
                zip.putNextEntry(new ZipEntry(entryName));
                InputStream in = new FileInputStream(file);
                try {
                    copyStream(in, zip);
                } finally {
                    in.close();
                }
                zip.closeEntry();
                csv.append(csvField(entryName)).append(',')
                        .append(csvField(rec.title)).append(',')
                        .append(csvField(Util.formatDateTime(rec.startedAt))).append(',')
                        .append(csvField(rec.directionLabel())).append(',')
                        .append(csvField(rec.contactName)).append(',')
                        .append(csvField(rec.number)).append(',')
                        .append(rec.durationMs / 1000).append(',')
                        .append(rec.sizeBytes).append(',')
                        .append(rec.favorite ? "si" : "no").append(',')
                        .append(csvField(rec.notes)).append('\n');
            }
            zip.putNextEntry(new ZipEntry("indice.csv"));
            zip.write(csv.toString().getBytes("UTF-8"));
            zip.closeEntry();
        } finally {
            zip.close();
        }
    }

    private String csvField(String value) {
        if (value == null) value = "";
        return "\"" + value.replace("\"", "\"\"").replace("\n", " ") + "\"";
    }

    private void importFrom(Uri source) throws Exception {
        String displayName = "Audio importado.m4a";
        Cursor cursor = getContentResolver().query(source,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
        if (cursor != null) {
            try {
                if (cursor.moveToFirst() && cursor.getString(0) != null) {
                    displayName = cursor.getString(0);
                }
            } finally {
                cursor.close();
            }
        }
        String ext = Util.extensionOf(displayName);
        if (ext.isEmpty() || ext.length() > 5) ext = "m4a";
        long now = System.currentTimeMillis();
        File folder = store.importedFolder(now);
        File destination = Util.uniqueFile(folder, Util.baseNameOf(displayName), ext);
        InputStream in = getContentResolver().openInputStream(source);
        if (in == null) throw new IOException("No se pudo leer el audio elegido");
        try {
            OutputStream out = new FileOutputStream(destination);
            try {
                copyStream(in, out);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        long durationMs = 0;
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(destination.getAbsolutePath());
            String duration = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (duration != null) durationMs = Long.parseLong(duration);
        } catch (Exception ignored) {
        } finally {
            try { retriever.release(); } catch (Exception ignored) {}
        }
        Recording rec = new Recording();
        rec.relativePath = store.relativePathOf(destination);
        rec.title = Util.baseNameOf(displayName);
        rec.direction = Recording.DIR_IMPORTED;
        rec.startedAt = now;
        rec.endedAt = now + durationMs;
        rec.durationMs = durationMs;
        rec.sizeBytes = destination.length();
        rec.autoTitle = false;
        store.insert(rec);
    }

    // ------------------------------------------------------------------ reproductor

    private void playRecording(Recording rec) {
        File file = store.fileFor(rec);
        if (!file.exists()) {
            Toast.makeText(this, "El archivo ya no existe", Toast.LENGTH_SHORT).show();
            refreshList();
            return;
        }
        try {
            releasePlayer();
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) {
                    playPauseButton.setText("▶ Reproducir");
                    updatePlayerProgress();
                }
            });
            player.prepare();
            applySpeed();
            player.start();
            playingId = rec.id;
            playerTitle.setText(rec.title);
            playerSeek.setMax(Math.max(1, player.getDuration()));
            playerSeek.setProgress(0);
            playPauseButton.setText("⏸ Pausa");
            playerPanel.setVisibility(View.VISIBLE);
            adapter.notifyDataSetChanged();
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo reproducir: " + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            releasePlayer();
        }
    }

    private void togglePlayPause() {
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
            playPauseButton.setText("▶ Reproducir");
        } else {
            if (player.getCurrentPosition() >= player.getDuration() - 200) {
                player.seekTo(0);
            }
            player.start();
            playPauseButton.setText("⏸ Pausa");
        }
    }

    private void seekBy(int deltaMs) {
        if (player == null) return;
        int target = Math.max(0, Math.min(player.getDuration(),
                player.getCurrentPosition() + deltaMs));
        player.seekTo(target);
        updatePlayerProgress();
    }

    private void cycleSpeed() {
        if (playbackSpeed < 1.2f) playbackSpeed = 1.25f;
        else if (playbackSpeed < 1.4f) playbackSpeed = 1.5f;
        else if (playbackSpeed < 1.9f) playbackSpeed = 2.0f;
        else playbackSpeed = 1.0f;
        speedButton.setText(String.format(Locale.ROOT, "%s×",
                playbackSpeed == 1.0f ? "1" : String.valueOf(playbackSpeed)));
        applySpeed();
    }

    private void applySpeed() {
        if (player == null) return;
        try {
            boolean wasPlaying = player.isPlaying();
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(playbackSpeed));
            if (!wasPlaying) player.pause();
        } catch (Exception ignored) {
        }
    }

    private void updatePlayerProgress() {
        if (player == null || playerPanel.getVisibility() != View.VISIBLE) return;
        try {
            int duration = player.getDuration();
            int position = player.getCurrentPosition();
            if (!seeking) {
                playerSeek.setMax(Math.max(1, duration));
                playerSeek.setProgress(position);
            }
            playerTime.setText(Util.formatDuration(position) + " / "
                    + Util.formatDuration(duration));
            playPauseButton.setText(player.isPlaying() ? "⏸ Pausa" : "▶ Reproducir");
        } catch (IllegalStateException ignored) {
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
        playingId = -1;
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    // ------------------------------------------------------------------ grabación manual y motor

    private void onManualButton() {
        RecordingEngine engine = RecordingEngine.get();
        if (engine.isRecording()) {
            engine.stop();
            return;
        }
        if (!Util.hasPermission(this, Manifest.permission.RECORD_AUDIO)) {
            requestNeededPermissions();
            Toast.makeText(this, "Primero concede el permiso de micrófono",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(this, ManualRecordingService.class);
        intent.setAction(ManualRecordingService.ACTION_START);
        startForegroundService(intent);
    }

    private void updateBanner() {
        if (banner == null) return;
        RecordingEngine engine = RecordingEngine.get();
        if (engine.isRecording()) {
            banner.setVisibility(View.VISIBLE);
            String kind = engine.isCallRecording()
                    ? ("Grabando llamada " + engine.currentDirection())
                    : "Grabación manual";
            String who = engine.currentContactName().isEmpty()
                    ? engine.currentNumber() : engine.currentContactName();
            bannerText.setText("● " + kind
                    + (who == null || who.isEmpty() ? "" : " · " + who)
                    + "\n" + Util.formatDuration(engine.elapsedMs())
                    + " · nivel " + String.format(Locale.ROOT, "%.0f dB", engine.currentLevelDb())
                    + (engine.isCurrentlySilenced()
                            ? "\n⚠ Android está silenciando la captura" : ""));
            manualButton.setText("■ Detener grabación");
        } else {
            banner.setVisibility(View.GONE);
            manualButton.setText("● Grabación manual");
        }
    }

    @Override
    public void onRecordingStateChanged() {
        updateBanner();
        refreshSetup();
    }

    @Override
    public void onRecordingFinished(Recording recording, boolean discarded, String error) {
        updateBanner();
        if (recording != null) {
            Toast.makeText(this, "Guardada: " + recording.title, Toast.LENGTH_LONG).show();
            refreshList();
            // El nombre/número puede completarse unos segundos después
            // desde el registro de llamadas: se refresca la lista.
            handler.postDelayed(new Runnable() {
                @Override public void run() { refreshList(); }
            }, 2500);
            handler.postDelayed(new Runnable() {
                @Override public void run() { refreshList(); }
            }, 9500);
        } else if (discarded) {
            Toast.makeText(this, "Grabación descartada por ser muy corta",
                    Toast.LENGTH_SHORT).show();
        } else if (error != null) {
            Toast.makeText(this, "No se pudo grabar: " + error, Toast.LENGTH_LONG).show();
        }
        refreshDiagnostics();
    }
}
