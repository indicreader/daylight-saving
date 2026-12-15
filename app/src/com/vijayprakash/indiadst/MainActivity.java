package com.vijayprakash.indiadst;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);

        SharedPreferences sp = getSharedPreferences(DstWidgetProvider.PREFS, MODE_PRIVATE);
        applySystemBars(sp.getString("theme", "system"));

        webView.addJavascriptInterface(new AppBridge(), "AndroidApp");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && !"file".equals(uri.getScheme())) {
                    Intent i = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(i);
                    return true;
                }
                return false;
            }
        });

        setContentView(webView);
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void applySystemBars(final String themeMode) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                boolean isLight;
                if ("light".equals(themeMode)) {
                    isLight = true;
                } else if ("dark".equals(themeMode)) {
                    isLight = false;
                } else {
                    int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                    isLight = (night != Configuration.UI_MODE_NIGHT_YES);
                }
                Window w = getWindow();
                int bg = isLight ? 0xFFF1F5F9 : 0xFF0B1120;
                w.setStatusBarColor(bg);
                w.setNavigationBarColor(bg);
                if (Build.VERSION.SDK_INT >= 23) {
                    int flags = w.getDecorView().getSystemUiVisibility();
                    if (isLight) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    w.getDecorView().setSystemUiVisibility(flags);
                }
            }
        });
    }

    private void postStatus(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                String safe = msg.replace("\\", "\\\\").replace("'", "\\'");
                webView.evaluateJavascript("if(window.__onUpdateStatus)window.__onUpdateStatus('" + safe + "');", null);
            }
        });
    }

    public class AppBridge {
        @JavascriptInterface
        public void syncPrefs(boolean use12h, String themeMode, int offsetMin, String stateName, boolean summerOn) {
            getSharedPreferences(DstWidgetProvider.PREFS, MODE_PRIVATE).edit()
                    .putBoolean("use12h", use12h)
                    .putString("theme", themeMode)
                    .putInt("offsetMin", offsetMin)
                    .putString("stateName", stateName)
                    .putBoolean("summerOn", summerOn)
                    .apply();
            applySystemBars(themeMode);
            DstWidgetProvider.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public void syncLocation(double lat, double lon) {
            getSharedPreferences(DstWidgetProvider.PREFS, MODE_PRIVATE).edit()
                    .putFloat("lat", (float) lat)
                    .putFloat("lon", (float) lon)
                    .apply();
            DstWidgetProvider.updateAll(MainActivity.this);
        }

        @JavascriptInterface
        public void requestPinWidget() {
            if (Build.VERSION.SDK_INT >= 26) {
                AppWidgetManager mgr = AppWidgetManager.getInstance(MainActivity.this);
                if (mgr.isRequestPinAppWidgetSupported()) {
                    ComponentName provider = new ComponentName(MainActivity.this, DstWidgetProvider.class);
                    mgr.requestPinAppWidget(provider, null, null);
                    return;
                }
            }
            postStatus("Long-press your home screen -> Widgets -> India DST Clock.");
        }

        @JavascriptInterface
        public void downloadAndInstallApk(final String apkUrl) {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                postStatus("Please allow 'Install unknown apps' for India DST, then tap Install again.");
                Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                startActivity(perm);
                return;
            }
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        postStatus("Downloading APK...");
                        URL url = new URL(apkUrl);
                        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                        conn.setInstanceFollowRedirects(true);
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(30000);
                        int code = conn.getResponseCode();
                        if (code < 200 || code >= 300) {
                            postStatus("Download failed: HTTP " + code);
                            return;
                        }
                        File out = new File(getCacheDir(), "update.apk");
                        InputStream in = conn.getInputStream();
                        FileOutputStream fos = new FileOutputStream(out);
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            fos.write(buf, 0, n);
                        }
                        fos.close();
                        in.close();
                        conn.disconnect();

                        postStatus("Launching installer...");
                        Uri apkUri = Uri.parse("content://com.vijayprakash.indiadst.fileprovider/update.apk");
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(install);
                    } catch (Exception e) {
                        postStatus("Update error: " + e.getMessage());
                    }
                }
            }).start();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
