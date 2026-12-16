package com.sca.rainalert;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Single screen: location, on/off switch, sensitivity and a manual "check now". */
public class MainActivity extends Activity {
    private static final int REQ_PERMS = 7;

    private Prefs prefs;
    private TextView statusView, locationView, thresholdLabel;
    private EditText latInput, lonInput;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        RainChecker.createChannel(this);
        setContentView(buildUi());
        if (prefs.enabled()) RainChecker.schedule(this);
        askPermissions();
        refreshUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUi();
    }

    private ScrollView buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = text("Rain Alert", 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        root.addView(text("Notifies you when rain is expected within the next hour. "
                + "Checks every 15 minutes using the free Open-Meteo forecast.", 14));

        root.addView(header("Latest check"));
        statusView = text("", 16);
        root.addView(statusView);
        Button check = new Button(this);
        check.setText("Check now");
        check.setOnClickListener(v -> checkNow());
        root.addView(check);

        root.addView(header("Location"));
        locationView = text("", 14);
        root.addView(locationView);
        Button useLoc = new Button(this);
        useLoc.setText("Use my location");
        useLoc.setOnClickListener(v -> useMyLocation());
        root.addView(useLoc);

        root.addView(text("Or enter coordinates:", 14));
        LinearLayout row = new LinearLayout(this);
        latInput = number("Latitude");
        lonInput = number("Longitude");
        row.addView(latInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(lonInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(row);
        Button save = new Button(this);
        save.setText("Save coordinates");
        save.setOnClickListener(v -> saveManual());
        root.addView(save);

        root.addView(header("Alerts"));
        Switch enabled = new Switch(this);
        enabled.setText("Rain notifications on");
        enabled.setChecked(prefs.enabled());
        enabled.setOnCheckedChangeListener((b, on) -> {
            prefs.setEnabled(on);
            if (on) RainChecker.schedule(this); else RainChecker.cancel(this);
        });
        root.addView(enabled);

        thresholdLabel = text("", 14);
        root.addView(thresholdLabel);
        SeekBar bar = new SeekBar(this);
        bar.setMax(8); // 10%..90% in steps of 10
        bar.setProgress(prefs.threshold() / 10 - 1);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                prefs.setThreshold((p + 1) * 10);
                refreshUi();
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(bar);
        root.addView(text("You also get an alert whenever the 15-minute forecast shows actual "
                + "rain in the next hour, whatever the chance setting.", 12));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        return scroll;
    }

    private void refreshUi() {
        statusView.setText(prefs.lastStatus());
        locationView.setText(prefs.hasLocation()
                ? String.format(Locale.US, "Checking at %.4f, %.4f", prefs.lat(), prefs.lon())
                : "No location set yet.");
        thresholdLabel.setText("Also alert when chance of rain is at least " + prefs.threshold() + "%");
    }

    private void checkNow() {
        statusView.setText("Checking…");
        new Thread(() -> {
            String s = RainChecker.runCheck(getApplicationContext(), true);
            main.post(() -> { statusView.setText(s); refreshUi(); });
        }).start();
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED && !prefs.hasLocation()) {
            useMyLocation();
        }
    }

    @SuppressWarnings({"deprecation", "MissingPermission"})
    private void useMyLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            askPermissions();
            return;
        }
        LocationManager lm = getSystemService(LocationManager.class);
        RainChecker.refreshLocation(this, prefs);
        refreshUi();
        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) {
            Toast.makeText(this, "Turn on location in your phone settings", Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Finding your location…", Toast.LENGTH_SHORT).show();
        try {
            lm.requestSingleUpdate(provider, new LocationListener() {
                @Override public void onLocationChanged(Location l) {
                    prefs.setLocation(l.getLatitude(), l.getLongitude());
                    refreshUi();
                    checkNow();
                }
                @Override public void onStatusChanged(String p, int s, Bundle e) {}
                @Override public void onProviderEnabled(String p) {}
                @Override public void onProviderDisabled(String p) {}
            }, Looper.getMainLooper());
        } catch (SecurityException e) {
            askPermissions();
        }
    }

    private void saveManual() {
        try {
            double lat = Double.parseDouble(latInput.getText().toString().trim());
            double lon = Double.parseDouble(lonInput.getText().toString().trim());
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) throw new NumberFormatException();
            prefs.setLocation(lat, lon);
            refreshUi();
            checkNow();
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Enter a valid latitude and longitude", Toast.LENGTH_SHORT).show();
        }
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    private TextView header(String s) {
        TextView t = text(s, 18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(18), 0, dp(4));
        return t;
    }

    private EditText number(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
