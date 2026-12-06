package com.oddlylabs.image;

import static org.junit.Assert.*;
import android.util.Base64;
import java.io.File;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class NativeHttpTest {
  private MockWebServer server;
  private NativeHttp http;

  @Before public void setUp() throws Exception {
    server = new MockWebServer();
    server.start();
    http = new NativeHttp(new File(System.getProperty("java.io.tmpdir")));
  }

  @After public void tearDown() throws Exception { http.close(); server.shutdown(); }

  private String open(String path, String method) throws Exception {
    return http.open(new JSONObject().put("url", server.url(path).toString()).put("method", method)
      .put("headers", new JSONArray().put(new JSONArray().put("Authorization").put("Bearer test")))).getString("id");
  }

  @Test public void binaryUploadDownloadAndHeadersWithoutCors() throws Exception {
    byte[] bytes = new byte[400000];
    for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) i;
    server.enqueue(new MockResponse().setResponseCode(201).addHeader("Content-Type", "image/png").setBody(new Buffer().write(bytes)));
    String id = open("/edit", "POST");
    http.write(id, Base64.encodeToString(bytes, Base64.NO_WRAP));
    JSONObject head = http.send(id, "follow");
    assertEquals(201, head.getInt("status"));
    RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
    assertNotNull(request);
    assertEquals("Bearer test", request.getHeader("Authorization"));
    assertArrayEquals(bytes, request.getBody().readByteArray());
    Buffer received = new Buffer();
    for (;;) {
      JSONObject chunk = http.read(id);
      if (chunk.getBoolean("done")) break;
      received.write(Base64.decode(chunk.getString("data"), Base64.DEFAULT));
    }
    assertArrayEquals(bytes, received.readByteArray());
    assertEquals(0, http.activeCount());
  }

  @Test public void webDavMethodAndRedirectAndHead() throws Exception {
    server.enqueue(new MockResponse().setResponseCode(207).setBody("<multistatus/>"));
    String id = open("/dav", "PROPFIND");
    http.write(id, Base64.encodeToString("<propfind/>".getBytes(), Base64.NO_WRAP));
    assertEquals(207, http.send(id, "follow").getInt("status"));
    assertEquals("PROPFIND", server.takeRequest().getMethod());
    http.cancel(id);
    server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/image.png"));
    server.enqueue(new MockResponse().setBody("png"));
    id = open("/redirect", "GET");
    JSONObject head = http.send(id, "follow");
    assertTrue(head.getBoolean("redirected"));
    assertTrue(head.getString("url").endsWith("/image.png"));
    http.cancel(id);
    server.enqueue(new MockResponse().setResponseCode(204));
    id = open("/head", "HEAD");
    assertEquals(204, http.send(id, "follow").getInt("status"));
    http.cancel(id);
    assertEquals(0, http.activeCount());
  }

  @Test public void readsStreamingBodyBeforeItFinishes() throws Exception {
    server.enqueue(new MockResponse().setHeader("Content-Type", "text/event-stream")
      .setBody("data: first\n\ndata: last\n\n").throttleBody(13, 2, TimeUnit.SECONDS));
    String id = open("/stream", "GET");
    http.send(id, "follow");
    long start = System.nanoTime();
    JSONObject chunk = http.read(id);
    assertFalse(chunk.getBoolean("done"));
    assertTrue(new String(Base64.decode(chunk.getString("data"), Base64.DEFAULT)).startsWith("data:"));
    assertTrue("首块数据必须在整个响应完成前返回", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 1500);
    http.cancel(id);
  }

  @Test public void cancellingBlockedReadClosesConnection() throws Exception {
    server.enqueue(new MockResponse().setBody("late").setBodyDelay(3, TimeUnit.SECONDS));
    String id = open("/slow", "GET");
    http.send(id, "follow");
    var executor = Executors.newSingleThreadExecutor();
    try {
      var read = executor.submit(() -> http.read(id));
      http.cancel(id);
      try { read.get(3, TimeUnit.SECONDS); fail("取消后读取应失败"); }
      catch (java.util.concurrent.ExecutionException expected) { assertNotNull(expected.getCause()); }
      assertEquals(0, http.activeCount());
    } finally { executor.shutdownNow(); }
  }

  @Test public void rejectsLocalFilesAndRetainsHttpErrors() throws Exception {
    try {
      http.open(new JSONObject().put("url", "file:///etc/passwd").put("method", "GET").put("headers", new JSONArray()));
      fail("不应读取本地文件");
    } catch (java.io.IOException expected) { assertTrue(expected.getMessage().contains("HTTP")); }
    server.enqueue(new MockResponse().setResponseCode(429).setBody("rate limit"));
    String id = open("/limited", "GET");
    assertEquals(429, http.send(id, "follow").getInt("status"));
    assertEquals("rate limit", new String(Base64.decode(http.read(id).getString("data"), Base64.DEFAULT)));
  }
}
