package com.oddlylabs.image;

import static org.junit.Assert.*;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class UpgradePersistenceTest {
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

  @Test public void reinstallKeepsGeneratedHistoryAndSettings() throws Exception {
    Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("verifyUpgrade")));
    var instrumentation = InstrumentationRegistry.getInstrumentation();
    AtomicReference<WebView> view = new AtomicReference<>();
    try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
      scenario.onActivity((activity) -> view.set(findWebView(activity.getWindow().getDecorView())));
      assertNotNull(view.get());
      long deadline = SystemClock.elapsedRealtime() + 30000;
      while (SystemClock.elapsedRealtime() < deadline) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> view.get().evaluateJavascript(
          "Boolean(document.querySelector('button[aria-label=生成图像]') && document.querySelector('.gallery-card') && [...document.querySelectorAll('.gallery-card img[data-image-id]')].some((image) => image.complete && image.naturalWidth > 0) && localStorage.getItem('oddly-upgrade-check') === 'preserved')",
          (value) -> { result.set(value); done.countDown(); }));
        assertTrue(done.await(10, TimeUnit.SECONDS));
        if ("true".equals(result.get())) return;
        SystemClock.sleep(200);
      }
      fail("覆盖安装后未恢复已生成的图片、API 配置及持久化标记");
    }
  }
}
