package com.oddlylabs.image;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.ConsoleMessage;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.json.JSONObject;

public final class MainActivity extends Activity {
  static final String ORIGIN = "https://appassets.androidplatform.net";
  static final String START_URL = ORIGIN + "/web/index.html";
  private static final int PICK_FILE = 10;
  private static final int SAVE_FILE = 11;
  private static final int NOTIFY_PERMISSION = 12;
  private static final int TAKE_PHOTO = 13;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final ExecutorService io = Executors.newCachedThreadPool();
  private final ArrayDeque<SaveRequest> saveQueue = new ArrayDeque<>();
  private WebView webView;
  private NativeHttp http;
  private NativeFiles files;
  private ValueCallback<Uri[]> filePicker;
  private Uri cameraPhoto;
  private SaveRequest activeSave;
  private Reply permissionReply;
  private String pendingImportLink;
  private int busyCount;
  private boolean resumed;

  private final class Reply {
    final String id;
    final JavaScriptReplyProxy proxy;
    Reply(String id, JavaScriptReplyProxy proxy) { this.id = id; this.proxy = proxy; }
    @android.annotation.SuppressLint("RequiresFeature")
    void send(Object value, String error) {
      main.post(() -> {
        if (isDestroyed()) return;
        try {
          JSONObject message = new JSONObject().put("id", id);
          if (error == null) message.put("value", value == null ? JSONObject.NULL : value);
          else message.put("error", error);
          proxy.postMessage(message.toString());
        } catch (JSONException | IllegalStateException exception) {
          android.util.Log.w("OddlyImage", "发送系统响应失败", exception);
        }
      });
    }
  }

  private static final class SaveRequest {
    final JSONObject args;
    final Reply reply;
    SaveRequest(JSONObject args, Reply reply) { this.args = args; this.reply = reply; }
  }

  @android.annotation.SuppressLint({"SetJavaScriptEnabled", "RequiresFeature"})
  @Override public void onCreate(Bundle state) {
    super.onCreate(state);
    http = new NativeHttp(getCacheDir());
    files = new NativeFiles(getContentResolver());
    captureImportLink(getIntent());

    android.content.pm.PackageInfo engine = WebView.getCurrentWebViewPackage();
    int engineVersion = 0;
    if (engine != null && engine.versionName != null) {
      try { engineVersion = Integer.parseInt(engine.versionName.split("\\.")[0]); }
      catch (NumberFormatException ignored) { }
    }
    if (engineVersion < 105 || !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
      new AlertDialog.Builder(this).setTitle("请更新 Android System WebView")
        .setMessage("当前系统网页组件版本过旧，更新后即可使用 Oddly Image。")
        .setPositiveButton("前往更新", (dialog, which) -> openExternal("https://play.google.com/store/apps/details?id=com.google.android.webview"))
        .setNegativeButton("关闭", (dialog, which) -> finish()).show();
      return;
    }

    FrameLayout root = new FrameLayout(this);
    root.setBackgroundColor(Color.rgb(250, 250, 250));
    webView = new WebView(this);
    webView.setBackgroundColor(Color.rgb(250, 250, 250));
    root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
    setContentView(root);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      root.setOnApplyWindowInsetsListener((view, insets) -> {
        android.graphics.Insets safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
        view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
        return WindowInsets.CONSUMED;
      });
      root.requestApplyInsets();
    } else {
      root.setFitsSystemWindows(true);
    }
    if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::handleBack);

    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(true);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    settings.setSupportMultipleWindows(false);
    settings.setMediaPlaybackRequiresUserGesture(true);
    settings.setUserAgentString(settings.getUserAgentString() + " OddlyImage/" + BuildConfig.VERSION_NAME);
    WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
      .addPathHandler("/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
    WebViewCompat.addWebMessageListener(webView, "OddlyNative", Collections.singleton(ORIGIN), (view, message, sourceOrigin, isMainFrame, reply) -> {
      if (!isMainFrame || !ORIGIN.equals(sourceOrigin.toString())) return;
      String raw = message.getData();
      if (raw == null || raw.length() > 600000) return;
      try {
        JSONObject call = new JSONObject(raw);
        dispatch(call.getString("method"), call.optJSONObject("args") == null ? new JSONObject() : call.getJSONObject("args"), new Reply(call.getString("id"), reply));
      } catch (JSONException error) {
        android.util.Log.w("OddlyImage", "无效的系统请求", error);
      }
    });
    webView.setWebViewClient(new WebViewClient() {
      @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
        return loader.shouldInterceptRequest(request.getUrl());
      }

      @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
        Uri url = request.getUrl();
        if ("https".equals(url.getScheme()) && "appassets.androidplatform.net".equals(url.getHost()) && url.getPath().startsWith("/web/")) return false;
        if (request.isForMainFrame()) openExternal(url.toString());
        return true;
      }

      @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
        if (!request.isForMainFrame()) return;
        new AlertDialog.Builder(MainActivity.this).setTitle("页面加载失败")
          .setMessage("请重新打开页面；若仍然失败，请更新 Android System WebView。")
          .setPositiveButton("重试", (dialog, which) -> webView.loadUrl(START_URL))
          .setNegativeButton("关闭", (dialog, which) -> finish()).show();
      }

      @Override public void onPageFinished(WebView view, String url) {
        view.evaluateJavascript("window.dispatchEvent(new Event('oddly-import-link'))", null);
      }
    });
    webView.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
        if (filePicker != null) filePicker.onReceiveValue(null);
        filePicker = callback;
        if (params.isCaptureEnabled()) {
          try {
            File cameraDir = new File(getCacheDir(), "camera");
            if (!cameraDir.isDirectory() && !cameraDir.mkdirs()) throw new IOException("无法创建拍照缓存");
            File[] previous = cameraDir.listFiles();
            if (previous != null) for (File photo : previous) {
              if (System.currentTimeMillis() - photo.lastModified() > 86400000) photo.delete();
            }
            File photo = File.createTempFile("reference-", ".jpg", cameraDir);
            cameraPhoto = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".files", photo);
            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, cameraPhoto)
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(camera, TAKE_PHOTO);
            return true;
          } catch (ActivityNotFoundException | IOException error) {
            cameraPhoto = null;
            Toast.makeText(MainActivity.this, "无法打开相机，请选择已有图片", Toast.LENGTH_SHORT).show();
          }
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        String[] accepted = java.util.Arrays.stream(params.getAcceptTypes()).filter((type) -> type.contains("/")).toArray(String[]::new);
        intent.setType(accepted.length == 1 ? accepted[0] : "*/*");
        if (accepted.length > 1) intent.putExtra(Intent.EXTRA_MIME_TYPES, accepted);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
        try { startActivityForResult(intent, PICK_FILE); }
        catch (ActivityNotFoundException error) {
          filePicker.onReceiveValue(null);
          filePicker = null;
          Toast.makeText(MainActivity.this, "请安装系统文件管理器", Toast.LENGTH_LONG).show();
        }
        return true;
      }

      @Override public boolean onConsoleMessage(ConsoleMessage message) {
        if (BuildConfig.DEBUG) android.util.Log.d("OddlyWeb", message.message());
        return true;
      }
    });
    // 页面中的常规下载链接也走系统文件选择器，Blob 下载由桥接脚本处理。
    webView.setDownloadListener((url, userAgent, disposition, mime, length) -> openExternal(url));
    webView.loadUrl(START_URL);
  }

  private void dispatch(String method, JSONObject args, Reply reply) {
    switch (method) {
      case "saveOpen":
        saveQueue.add(new SaveRequest(args, reply));
        showNextSave();
        return;
      case "openExternal":
        openExternal(args.optString("url"));
        reply.send(null, null);
        return;
      case "notificationPermission":
        reply.send(notificationPermission(), null);
        return;
      case "requestNotifications":
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
          reply.send("granted", null);
        } else if (permissionReply != null) {
          reply.send(null, "请先完成当前通知权限请求");
        } else {
          permissionReply = reply;
          requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY_PERMISSION);
        }
        return;
      case "notify":
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("completed", "任务完成", NotificationManager.IMPORTANCE_DEFAULT));
        if (notificationPermission().equals("granted")) manager.notify(2, GenerationService.notification(this, "completed", args.optString("title", "任务完成"), args.optString("body")));
        reply.send(null, null);
        return;
      case "setBusy":
        busyCount = Math.max(0, args.optInt("count"));
        updateGenerationService();
        reply.send(null, null);
        return;
      case "theme":
        boolean dark = args.optBoolean("dark");
        if (Build.VERSION.SDK_INT >= 30) {
          int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
          android.view.WindowInsetsController controller = getWindow().getInsetsController();
          if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
        } else {
          getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        ((View) webView.getParent()).setBackgroundColor(dark ? Color.rgb(9, 9, 11) : Color.rgb(250, 250, 250));
        reply.send(null, null);
        return;
      case "consumeImportLink":
        reply.send(pendingImportLink, null);
        pendingImportLink = null;
        return;
      case "minimize":
        moveTaskToBack(true);
        reply.send(null, null);
        return;
      default:
        io.execute(() -> {
          try {
            Object value = null;
            String id = args.optString("id");
            switch (method) {
              case "httpOpen": value = http.open(args); break;
              case "httpWrite": http.write(id, args.getString("data")); break;
              case "httpSend": value = http.send(id, args.optString("redirect", "follow")); break;
              case "httpRead": value = http.read(id); break;
              case "httpCancel": http.cancel(id); break;
              case "saveWrite": files.write(id, args.getString("data")); break;
              case "saveCommit": value = files.commit(id); break;
              case "saveAbort": files.abort(id); break;
              default: throw new IllegalArgumentException("不支持的系统操作：" + method);
            }
            reply.send(value, null);
          } catch (Exception error) {
            reply.send(null, error.getMessage() == null ? "系统操作失败" : error.getMessage());
          }
        });
    }
  }

  private String notificationPermission() {
    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      return shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) ? "denied" : "default";
    }
    return getSystemService(NotificationManager.class).areNotificationsEnabled() ? "granted" : "denied";
  }

  private void updateGenerationService() {
    Intent service = new Intent(this, GenerationService.class).putExtra("count", busyCount);
    try {
      if (busyCount == 0) stopService(service);
      else if (resumed) startForegroundService(service);
    } catch (RuntimeException error) {
      android.util.Log.w("OddlyImage", "系统未允许任务保活", error);
    }
  }

  private void showNextSave() {
    if (activeSave != null || saveQueue.isEmpty()) return;
    activeSave = saveQueue.remove();
    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType(activeSave.args.optString("mime", "application/octet-stream"))
      .putExtra(Intent.EXTRA_TITLE, activeSave.args.optString("name", "image.png").replaceAll("[/\\\\]", "_"));
    try { startActivityForResult(intent, SAVE_FILE); }
    catch (ActivityNotFoundException error) {
      activeSave.reply.send(null, "请安装系统文件管理器");
      activeSave = null;
      showNextSave();
    }
  }

  @Override protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == PICK_FILE && filePicker != null) {
      filePicker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
      filePicker = null;
    }
    if (request == TAKE_PHOTO && filePicker != null) {
      filePicker.onReceiveValue(result == RESULT_OK && cameraPhoto != null ? new Uri[]{cameraPhoto} : null);
      filePicker = null;
      cameraPhoto = null;
    }
    if (request == SAVE_FILE && activeSave != null) {
      SaveRequest save = activeSave;
      activeSave = null;
      if (result != RESULT_OK || data == null || data.getData() == null) save.reply.send(null, null);
      else {
        Uri uri = data.getData();
        io.execute(() -> {
          try { save.reply.send(files.open(uri), null); }
          catch (Exception error) { save.reply.send(null, "无法保存文件：" + error.getMessage()); }
        });
      }
      showNextSave();
    }
  }

  @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    if (request == NOTIFY_PERMISSION && permissionReply != null) {
      permissionReply.send(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED ? "granted" : "denied", null);
      permissionReply = null;
    }
  }

  private void openExternal(String raw) {
    Uri uri = Uri.parse(raw);
    String scheme = uri.getScheme();
    if (!"https".equals(scheme) && !"http".equals(scheme) && !"mailto".equals(scheme)) return;
    try { startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)); }
    catch (ActivityNotFoundException error) { Toast.makeText(this, "未找到可以打开此链接的应用", Toast.LENGTH_SHORT).show(); }
  }

  private void captureImportLink(Intent intent) {
    if (intent != null && intent.getData() != null && "gpt-image-playground".equals(intent.getData().getScheme())) pendingImportLink = intent.getDataString();
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    captureImportLink(intent);
    if (webView != null) webView.evaluateJavascript("window.dispatchEvent(new Event('oddly-import-link'))", null);
  }

  private void handleBack() {
    if (webView == null) { moveTaskToBack(true); return; }
    webView.evaluateJavascript("window.OddlyAndroid ? window.OddlyAndroid.handleBack() : false", (handled) -> {
      if (!"true".equals(handled)) moveTaskToBack(true);
    });
  }

  // Android 13 及以上使用 onCreate 中注册的 OnBackInvokedCallback。
  @android.annotation.SuppressLint("GestureBackNavigation")
  @SuppressWarnings("deprecation") @Override public void onBackPressed() { handleBack(); }

  @Override protected void onResume() {
    super.onResume();
    resumed = true;
    updateGenerationService();
  }

  @Override protected void onPause() { resumed = false; super.onPause(); }

  @Override protected void onDestroy() {
    if (filePicker != null) filePicker.onReceiveValue(null);
    // TLS 连接关闭也可能发送数据，必须与文件清理一起留在 I/O 线程。
    io.execute(() -> {
      if (http != null) http.close();
      if (files != null) files.close();
    });
    stopService(new Intent(this, GenerationService.class));
    io.shutdown();
    if (webView != null) { webView.stopLoading(); webView.destroy(); }
    super.onDestroy();
  }
}
