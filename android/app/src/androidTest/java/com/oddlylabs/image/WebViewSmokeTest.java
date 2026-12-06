package com.oddlylabs.image;

import static org.junit.Assert.*;
import android.app.Instrumentation;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import android.webkit.WebView;
import android.view.View;
import android.view.ViewGroup;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject;
import androidx.test.uiautomator.UiSelector;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class WebViewSmokeTest {
  private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
  private WebView webView;
  private MainActivity activity;

  private WebView findWebView(View view) {
    if (view instanceof WebView) return (WebView) view;
    if (view instanceof ViewGroup group) {
      for (int i = 0; i < group.getChildCount(); i++) {
        WebView found = findWebView(group.getChildAt(i));
        if (found != null) return found;
      }
    }
    return null;
  }

  private String evaluate(String script) throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    AtomicReference<String> result = new AtomicReference<>();
    instrumentation.runOnMainSync(() -> webView.evaluateJavascript(script, (value) -> { result.set(value); done.countDown(); }));
    assertTrue("WebView 未返回脚本结果", done.await(10, TimeUnit.SECONDS));
    return result.get();
  }

  private void waitFor(String expression) throws Exception {
    long deadline = SystemClock.elapsedRealtime() + 30000;
    while (SystemClock.elapsedRealtime() < deadline) {
      if ("true".equals(evaluate("Boolean(" + expression + ")"))) return;
      SystemClock.sleep(200);
    }
    fail("等待超时：" + expression + "；页面：" + evaluate("document.body.innerText"));
  }

  private void tap(String selector) throws Exception {
    String encoded = evaluate("(() => { const box = document.querySelector(" + JSONObject.quote(selector) + ").getBoundingClientRect(); return JSON.stringify({ x: box.x + box.width / 2, y: box.y + box.height / 2, ratio: devicePixelRatio }) })()");
    JSONObject point = new JSONObject(new org.json.JSONTokener(encoded).nextValue().toString());
    int[] offset = new int[2];
    instrumentation.runOnMainSync(() -> webView.getLocationOnScreen(offset));
    UiDevice.getInstance(instrumentation).click(offset[0] + (int) (point.getDouble("x") * point.getDouble("ratio")), offset[1] + (int) (point.getDouble("y") * point.getDouble("ratio")));
  }

  private void reload() throws Exception {
    evaluate("window.__oddlyBeforeReload = true");
    instrumentation.runOnMainSync(() -> webView.reload());
    waitFor("window.__oddlyBeforeReload !== true && window.OddlyAndroid && document.querySelector('[contenteditable=true]')");
  }

  private JSONObject asyncResult(String expression) throws Exception {
    evaluate("window.__oddlyResult = null; (async () => { try { window.__oddlyResult = { value: await (" + expression + ") } } catch (error) { window.__oddlyResult = { error: String(error) } } })()");
    waitFor("window.__oddlyResult !== null");
    String encoded = evaluate("JSON.stringify(window.__oddlyResult)");
    JSONObject result = new JSONObject(new org.json.JSONTokener(encoded).nextValue().toString());
    assertFalse(result.optString("error"), result.has("error"));
    return result;
  }

  @Test public void installedAppCanGenerateStreamSaveImportAndRestore() throws Exception {
    MockWebServer server = new MockWebServer();
    server.start();
    Intent launch = new Intent(instrumentation.getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(launch)) {
      scenario.onActivity((current) -> { activity = current; webView = findWebView(current.getWindow().getDecorView()); });
      assertNotNull(webView);
      waitFor("window.OddlyAndroid && document.querySelector('[contenteditable=true]')");
      assertEquals("true", evaluate("window.isSecureContext"));
      evaluate("localStorage.setItem('dismissed-announcements', JSON.stringify(['2026-11-seedream', '2026-10-desktop-client']))");
      reload();

      Bitmap bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
      bitmap.eraseColor(0xff3b82f6);
      ByteArrayOutputStream image = new ByteArrayOutputStream();
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, image);
      bitmap.recycle();
      byte[] png = image.toByteArray();
      String base = server.url("/").toString();
      assertEquals("原生 fetch 未安装：" + evaluate("fetch.toString()"), "true", evaluate("fetch.toString().includes('httpOpen')"));

      server.enqueue(new MockResponse().setBody("data: first\n\ndata: second\n\n").addHeader("Content-Type", "text/event-stream").throttleBody(13, 2, TimeUnit.SECONDS));
      JSONObject streaming = asyncResult("(async () => { const response = await fetch('" + base + "stream'); const reader = response.body.getReader(); const chunk = await reader.read(); await reader.cancel(); return new TextDecoder().decode(chunk.value) })()");
      assertTrue(streaming.getString("value").contains("data: first"));
      server.takeRequest(5, TimeUnit.SECONDS);

      server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{\"data\":[{\"b64_json\":\"" + android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP) + "\"}]}"));
      String query = "provider=openai&apiUrl=" + Uri.encode(base) + "&apiKey=mock&apiMode=images&model=gpt-image-1&profileName=" + Uri.encode("安卓验证");
      instrumentation.runOnMainSync(() -> {
        Intent original = activity.getIntent();
        activity.onNewIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("gpt-image-playground://import?" + query)));
        // ActivityScenario 通过启动 Intent 匹配生命周期回调。
        activity.setIntent(original);
      });
      waitFor("[...document.querySelectorAll('button')].some((button) => button.textContent.trim() === '导入')");
      evaluate("[...document.querySelectorAll('button')].find((button) => button.textContent.trim() === '导入').click()");
      waitFor("document.querySelector('button[aria-label=生成图像]')");
      evaluate("(() => { const input = document.querySelector('[contenteditable=true]'); input.textContent = '画一只蓝色小猫'; input.dispatchEvent(new Event('input', { bubbles: true })) })()");
      waitFor("!document.querySelector('button[aria-label=生成图像]').disabled");
      evaluate("document.querySelector('button[aria-label=生成图像]').click()");
      waitFor("[...document.querySelectorAll('.gallery-card img[data-image-id]')].some((image) => image.complete && image.naturalWidth > 0)");
      RecordedRequest generation = server.takeRequest(10, TimeUnit.SECONDS);
      assertNotNull(generation);
      assertTrue(generation.getPath().endsWith("/images/generations"));
      assertEquals("Bearer mock", generation.getHeader("Authorization"));

      // 系统保存对话框写出的 URI 再交给文件选择器，检查 content:// 图片导入。
      evaluate("window.__oddlySaved = null; window.OddlyAndroid.saveFile(new Blob([Uint8Array.from(atob('" + android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP) + "'), (char) => char.charCodeAt(0))], { type: 'image/png' }), 'oddly-test-reference.png').then((uri) => window.__oddlySaved = uri)");
      UiDevice device = UiDevice.getInstance(instrumentation);
      UiObject save = device.findObject(new UiSelector().textMatches("(?i)save|保存"));
      if (!save.waitForExists(30000)) {
        device.dumpWindowHierarchy(new File(activity.getExternalFilesDir(null), "save-dialog.xml"));
        device.takeScreenshot(new File(activity.getExternalFilesDir(null), "save-dialog.png"));
        fail("系统保存对话框未打开");
      }
      save.click();
      waitFor("typeof window.__oddlySaved === 'string'");
      String saved = new org.json.JSONTokener(evaluate("window.__oddlySaved")).nextValue().toString();
      try (var input = activity.getContentResolver().openInputStream(Uri.parse(saved))) {
        assertNotNull(input);
        assertArrayEquals(png, input.readAllBytes());
      }

      // 用系统文件选择器回调携带的 content:// URI 验证 WebView 文件读取。
      android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
      filter.addCategory(Intent.CATEGORY_OPENABLE);
      filter.addDataType("image/*");
      Instrumentation.ActivityMonitor picker = instrumentation.addMonitor(filter,
        new Instrumentation.ActivityResult(Activity.RESULT_OK, new Intent().setData(Uri.parse(saved)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)), true);
      try {
        tap("[data-add-image-menu] > button");
        waitFor("[...document.querySelectorAll('[data-add-image-menu] button')].some((button) => button.textContent.includes('上传图片'))");
        evaluate("window.__oddlyUploadButton = [...document.querySelectorAll('[data-add-image-menu] button')].find((button) => button.textContent.includes('上传图片')); window.__oddlyUploadButton.id = 'oddly-upload-test'");
        tap("#oddly-upload-test");
        waitFor("document.querySelector('button[aria-label=查看参考图]')");
        assertTrue("文件选择器未调用", picker.getHits() > 0);
      } finally { instrumentation.removeMonitor(picker); }

      // 返回键须关闭页面弹窗，不能刷新历史或退出正在运行的页面。
      evaluate("window.OddlyAndroid.handleBack()");
      evaluate("[...document.querySelectorAll('button')].find((button) => button.getAttribute('aria-label') === '设置')?.click()");
      if ("true".equals(evaluate("Boolean(document.querySelector('#app-dialogs').lastElementChild)"))) {
        assertEquals("true", evaluate("window.OddlyAndroid.handleBack()"));
      }
      reload();
      waitFor("[...document.querySelectorAll('.gallery-card img[data-image-id]')].some((image) => image.complete && image.naturalWidth > 0)");
      assertEquals("true", evaluate("document.documentElement.scrollWidth <= innerWidth"));
      evaluate("localStorage.setItem('oddly-upgrade-check', 'preserved')");

      Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
      File artifact = new File(activity.getExternalFilesDir(null), "android-gallery.png");
      try (FileOutputStream output = new FileOutputStream(artifact)) { screenshot.compress(Bitmap.CompressFormat.PNG, 100, output); }
      screenshot.recycle();
    } finally { server.shutdown(); }
  }
}
