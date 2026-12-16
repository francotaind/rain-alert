package com.sca.rainalert;

import android.content.Context;
import android.content.SharedPreferences;

/** Small wrapper around SharedPreferences for saved location and alert state. */
final class Prefs {
    private static final String NAME = "rain_alert";
    private final SharedPreferences sp;

    Prefs(Context c) { sp = c.getSharedPreferences(NAME, Context.MODE_PRIVATE); }

    boolean hasLocation() { return sp.contains("lat") && sp.contains("lon"); }
    double lat() { return Double.longBitsToDouble(sp.getLong("lat", 0)); }
    double lon() { return Double.longBitsToDouble(sp.getLong("lon", 0)); }
    void setLocation(double lat, double lon) {
        sp.edit().putLong("lat", Double.doubleToRawLongBits(lat))
                 .putLong("lon", Double.doubleToRawLongBits(lon)).apply();
    }

    boolean enabled() { return sp.getBoolean("enabled", true); }
    void setEnabled(boolean v) { sp.edit().putBoolean("enabled", v).apply(); }

    /** Probability (%) at which an hour counts as rainy. */
    int threshold() { return sp.getInt("threshold", 60); }
    void setThreshold(int v) { sp.edit().putInt("threshold", v).apply(); }

    /** True once we alerted for the current rain event; reset when the forecast dries up. */
    boolean alerted() { return sp.getBoolean("alerted", false); }
    void setAlerted(boolean v) { sp.edit().putBoolean("alerted", v).apply(); }

    String lastStatus() { return sp.getString("last_status", "Not checked yet"); }
    void setLastStatus(String s) { sp.edit().putString("last_status", s).apply(); }
}
