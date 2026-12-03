package com.manw.tm;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ApplicationInfo;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> fileCallback;
    private Uri lastSelectedUri;
    private static final int FILE_PICKER = 41;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.addJavascriptInterface(new AndroidSave(), "AndroidSave");
        webView.addJavascriptInterface(new AndroidInfo(), "AndroidInfo");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/vnd.android.package-archive", "application/zip",
                    "image/png", "image/jpeg", "image/webp"
                });
                startActivityForResult(intent, FILE_PICKER);
                return true;
            }
        });
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_PICKER && fileCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) { lastSelectedUri = data.getData(); result = new Uri[]{lastSelectedUri}; }
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }


    public class AndroidInfo {
        @JavascriptInterface public String inspectLastApk() {
            JSONObject out = new JSONObject();
            File temp = null;
            try {
                if (lastSelectedUri == null) { out.put("ok", false); return out.toString(); }
                temp = new File(getCacheDir(), "manw-inspect.apk");
                try (InputStream in = getContentResolver().openInputStream(lastSelectedUri);
                     FileOutputStream os = new FileOutputStream(temp)) {
                    if (in == null) throw new Exception("Cannot read APK");
                    byte[] buffer = new byte[8192]; int count;
                    while ((count = in.read(buffer)) > 0) os.write(buffer, 0, count);
                }
                PackageManager pm = getPackageManager();
                PackageInfo pi = pm.getPackageArchiveInfo(temp.getAbsolutePath(), PackageManager.GET_PERMISSIONS);
                if (pi == null || pi.applicationInfo == null) throw new Exception("Invalid APK");
                ApplicationInfo ai = pi.applicationInfo;
                ai.sourceDir = temp.getAbsolutePath(); ai.publicSourceDir = temp.getAbsolutePath();
                CharSequence label = pm.getApplicationLabel(ai);
                out.put("ok", true);
                out.put("packageName", pi.packageName);
                out.put("versionName", pi.versionName == null ? "" : pi.versionName);
                out.put("versionCode", pi.versionCode);
                out.put("appName", label == null ? "" : label.toString());
                out.put("permissionCount", pi.requestedPermissions == null ? 0 : pi.requestedPermissions.length);
            } catch (Exception ex) {
                try { out.put("ok", false); out.put("error", ex.getMessage() == null ? "inspect failed" : ex.getMessage()); } catch (Exception ignored) {}
            } finally { if (temp != null) temp.delete(); }
            return out.toString();
        }
    }

    public class AndroidSave {
        @JavascriptInterface public void saveBase64(String dataUrl, String fileName) {
            try {
                String encoded = dataUrl.substring(dataUrl.indexOf(",") + 1);
                byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new Exception("Cannot create download");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) { out.write(bytes); }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "تم حفظ الملف في التنزيلات", Toast.LENGTH_LONG).show());
            } catch (Exception ex) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "فشل حفظ الملف", Toast.LENGTH_LONG).show());
            }
        }
    }
}
