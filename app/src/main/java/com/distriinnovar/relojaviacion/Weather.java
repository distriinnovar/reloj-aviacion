package com.distriinnovar.relojaviacion;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

/** Ubicación guardada y clima actual (Open-Meteo, sin clave). */
final class Weather {
    static final String PREFS = "reloj";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean hasLocation(Context c) {
        return prefs(c).contains("lat");
    }

    static double lat(Context c) { return Double.longBitsToDouble(prefs(c).getLong("lat", 0)); }
    static double lon(Context c) { return Double.longBitsToDouble(prefs(c).getLong("lon", 0)); }
    static String city(Context c) { return prefs(c).getString("city", ""); }

    /** Guarda la ubicación y, si se puede, el nombre de la ciudad. Llamar fuera del hilo principal. */
    static void saveLocation(Context c, Location l) {
        String city = city(c);
        try {
            Geocoder g = new Geocoder(c, Locale.getDefault());
            @SuppressWarnings("deprecation")
            List<Address> list = g.getFromLocation(l.getLatitude(), l.getLongitude(), 1);
            if (list != null && !list.isEmpty()) {
                Address a = list.get(0);
                String name = a.getLocality() != null ? a.getLocality()
                        : a.getSubAdminArea() != null ? a.getSubAdminArea() : a.getAdminArea();
                if (name != null) city = name;
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit()
                .putLong("lat", Double.doubleToRawLongBits(l.getLatitude()))
                .putLong("lon", Double.doubleToRawLongBits(l.getLongitude()))
                .putLong("locTime", l.getTime())
                .putString("city", city)
                .apply();
    }

    /** Si el permiso está dado, toma la última ubicación conocida del teléfono si es más nueva. */
    static void tryLastKnown(Context c) {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null) return;
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
            }
        }
        if (best != null && best.getTime() > prefs(c).getLong("locTime", 0)) saveLocation(c, best);
    }

    static String describe(int code) {
        if (code == 0) return "Despejado";
        if (code == 1) return "Mayormente despejado";
        if (code == 2) return "Parcialmente nublado";
        if (code == 3) return "Nublado";
        if (code == 45 || code == 48) return "Niebla";
        if (code >= 51 && code <= 57) return "Llovizna";
        if (code >= 61 && code <= 67) return "Lluvia";
        if (code >= 71 && code <= 77) return "Nieve";
        if (code >= 80 && code <= 82) return "Chubascos";
        if (code == 85 || code == 86) return "Chubascos de nieve";
        if (code >= 95) return "Tormenta";
        return "—";
    }

    /** Baja el clima actual y lo guarda. Llamar fuera del hilo principal. */
    static boolean refresh(Context c) {
        if (!hasLocation(c)) return false;
        HttpURLConnection con = null;
        try {
            URL url = new URL(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                            + "&current=temperature_2m,weather_code,wind_speed_10m,wind_direction_10m"
                            + "&wind_speed_unit=kn&timezone=auto", lat(c), lon(c)));
            con = (HttpURLConnection) url.openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(15000);
            String body;
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                body = out.toString("UTF-8");
            }
            JSONObject cur = new JSONObject(body).getJSONObject("current");
            long temp = Math.round(cur.getDouble("temperature_2m"));
            long dir = Math.round(cur.getDouble("wind_direction_10m")) % 360;
            long kt = Math.round(cur.getDouble("wind_speed_10m"));
            prefs(c).edit()
                    .putString("temp", temp + "°")
                    .putString("cond", describe(cur.getInt("weather_code")))
                    .putString("wind", String.format(Locale.US, "Viento %03d° %d kt", dir, kt))
                    .putLong("wxTime", System.currentTimeMillis())
                    .apply();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
