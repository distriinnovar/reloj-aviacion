package com.distriinnovar.relojaviacion;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebView;

import org.json.JSONObject;

import java.util.Locale;

/** Pantalla completa del reloj con el clima. Pide la ubicación y la guarda para el widget. */
public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(0xFF111111);
        getWindow().setNavigationBarColor(0xFF111111);

        web = new WebView(this);
        web.setBackgroundColor(0xFF111111);
        web.getSettings().setJavaScriptEnabled(true);
        String hash = "";
        if (Weather.hasLocation(this)) {
            hash = "#" + Uri.encode(String.format(Locale.US, "%.4f,%.4f,%s",
                    Weather.lat(this), Weather.lon(this), Weather.city(this)));
        }
        web.loadUrl("file:///android_asset/index.html" + hash);
        setContentView(web);

        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locate();
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        for (int r : results) {
            if (r == PackageManager.PERMISSION_GRANTED) {
                locate();
                return;
            }
        }
    }

    private void locate() {
        LocationManager lm = getSystemService(LocationManager.class);
        if (lm == null) return;
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {
            }
        }
        if (best != null) onLocation(best);

        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (provider == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(provider, null, getMainExecutor(), l -> {
                    if (l != null) onLocation(l);
                });
            } else {
                lm.requestSingleUpdate(provider, new LocationListener() {
                    @Override public void onLocationChanged(Location l) { onLocation(l); }
                    @Override public void onStatusChanged(String p, int s, Bundle b) { }
                    @Override public void onProviderEnabled(String p) { }
                    @Override public void onProviderDisabled(String p) { }
                }, null);
            }
        } catch (SecurityException ignored) {
        }
    }

    private void onLocation(Location l) {
        new Thread(() -> {
            Weather.saveLocation(this, l);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                String js = String.format(Locale.US, "window.setLoc && setLoc(%.4f,%.4f,%s)",
                        Weather.lat(this), Weather.lon(this), JSONObject.quote(Weather.city(this)));
                web.evaluateJavascript(js, null);
                ClockWidget.updateAll(this);
            });
        }).start();
    }
}
