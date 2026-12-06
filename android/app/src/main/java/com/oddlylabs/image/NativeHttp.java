package com.oddlylabs.image;

import android.util.Base64;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class NativeHttp implements Closeable {
  private static final int CHUNK_SIZE = 64 * 1024;
  private final File cacheDir;
  private boolean closed;
  private final OkHttpClient client = new OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(0, TimeUnit.SECONDS)
    .writeTimeout(0, TimeUnit.SECONDS)
    .build();
  private final ConcurrentHashMap<String, Exchange> exchanges = new ConcurrentHashMap<>();

  private static final class Exchange implements Closeable {
    final Request.Builder request;
    final String method;
    final File upload;
    volatile Call call;
    volatile Response response;
    volatile boolean cancelled;

    Exchange(Request.Builder request, String method, File upload) {
      this.request = request;
      this.method = method;
      this.upload = upload;
    }

    @Override public void close() {
      cancelled = true;
      if (call != null) call.cancel();
      if (response != null) response.close();
      upload.delete();
    }
  }

  NativeHttp(File cacheDir) {
    this.cacheDir = cacheDir;
  }

  synchronized JSONObject open(JSONObject args) throws IOException, JSONException {
    if (closed) throw new IOException("网络连接已关闭");
    String url = args.getString("url");
    if (!url.matches("(?i)^https?://.+")) throw new IOException("仅支持 HTTP 或 HTTPS 地址");
    Request.Builder request = new Request.Builder().url(url);
    JSONArray headers = args.getJSONArray("headers");
    for (int i = 0; i < headers.length(); i++) {
      JSONArray header = headers.getJSONArray(i);
      String name = header.getString(0);
      // 由 OkHttp 管理压缩、连接及请求体长度，避免字节长度与解压后的内容不一致。
      if (name.matches("(?i)host|content-length|connection|accept-encoding")) continue;
      request.addHeader(name, header.getString(1));
    }
    String id = UUID.randomUUID().toString();
    File upload = File.createTempFile("request-", ".tmp", cacheDir);
    Exchange exchange = new Exchange(request, args.getString("method").toUpperCase(Locale.ROOT), upload);
    exchanges.put(id, exchange);
    return new JSONObject().put("id", id);
  }

  private Exchange get(String id) throws IOException {
    Exchange exchange = exchanges.get(id);
    if (exchange == null || exchange.cancelled) throw new IOException("请求已停止");
    return exchange;
  }

  void write(String id, String base64) throws IOException {
    Exchange exchange = get(id);
    byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
    synchronized (exchange) {
      if (exchange.cancelled || exchange.call != null) throw new IOException("请求已发送或停止");
      try (FileOutputStream output = new FileOutputStream(exchange.upload, true)) {
        output.write(bytes);
      }
    }
  }

  JSONObject send(String id, String redirect) throws IOException, JSONException {
    Exchange exchange = get(id);
    synchronized (exchange) {
      if (exchange.cancelled || exchange.call != null) throw new IOException("请求已发送或停止");
      RequestBody body = exchange.method.equals("GET") || exchange.method.equals("HEAD")
        ? null : RequestBody.create((MediaType) null, exchange.upload);
      Request request = exchange.request.method(exchange.method, body).build();
      OkHttpClient transport = redirect.equals("follow") ? client : client.newBuilder()
        .followRedirects(false).followSslRedirects(false).build();
      exchange.call = transport.newCall(request);
    }
    try {
      Response response = exchange.call.execute();
      exchange.response = response;
      if (exchange.cancelled) {
        response.close();
        throw new IOException("请求已停止");
      }
      if (redirect.equals("error") && response.isRedirect()) throw new IOException("请求不允许重定向");
      JSONArray headers = new JSONArray();
      Headers raw = response.headers();
      for (int i = 0; i < raw.size(); i++) {
        headers.put(new JSONArray().put(raw.name(i)).put(raw.value(i)));
      }
      exchange.upload.delete();
      return new JSONObject()
        .put("status", response.code())
        .put("statusText", response.message())
        .put("headers", headers)
        .put("url", response.request().url().toString())
        .put("redirected", response.priorResponse() != null);
    } catch (IOException | RuntimeException | JSONException error) {
      cancel(id);
      throw error;
    }
  }

  JSONObject read(String id) throws IOException, JSONException {
    Exchange exchange = get(id);
    Response response = exchange.response;
    if (response == null) throw new IOException("尚未收到响应头");
    byte[] bytes = new byte[CHUNK_SIZE];
    try {
      int count = response.body() == null ? -1 : response.body().byteStream().read(bytes);
      if (count < 0) {
        cancel(id);
        return new JSONObject().put("done", true);
      }
      return new JSONObject().put("done", false)
        .put("data", Base64.encodeToString(bytes, 0, count, Base64.NO_WRAP));
    } catch (IOException | RuntimeException error) {
      cancel(id);
      throw error;
    }
  }

  void cancel(String id) {
    Exchange exchange = exchanges.remove(id);
    if (exchange != null) exchange.close();
  }

  int activeCount() {
    return exchanges.size();
  }

  @Override public synchronized void close() {
    closed = true;
    for (String id : exchanges.keySet()) cancel(id);
    client.dispatcher().cancelAll();
    client.connectionPool().evictAll();
  }
}
