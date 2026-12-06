package com.oddlylabs.image;

import android.content.ContentResolver;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Base64;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONException;
import org.json.JSONObject;

final class NativeFiles implements Closeable {
  private final ContentResolver resolver;
  private boolean closed;
  private final ConcurrentHashMap<String, Destination> destinations = new ConcurrentHashMap<>();

  private static final class Destination {
    final Uri uri;
    final OutputStream output;
    Destination(Uri uri, OutputStream output) { this.uri = uri; this.output = output; }
  }

  NativeFiles(ContentResolver resolver) { this.resolver = resolver; }

  synchronized JSONObject open(Uri uri) throws IOException, JSONException {
    if (closed) throw new IOException("文件保存已关闭");
    OutputStream output = resolver.openOutputStream(uri, "wt");
    if (output == null) throw new IOException("无法打开保存位置");
    String id = UUID.randomUUID().toString();
    destinations.put(id, new Destination(uri, output));
    return new JSONObject().put("id", id).put("uri", uri.toString());
  }

  void write(String id, String data) throws IOException {
    Destination destination = destinations.get(id);
    if (destination == null) throw new IOException("保存已停止");
    synchronized (destination) {
      destination.output.write(Base64.decode(data, Base64.DEFAULT));
    }
  }

  String commit(String id) throws IOException {
    Destination destination = destinations.get(id);
    if (destination == null) throw new IOException("保存已停止");
    synchronized (destination) {
      destination.output.close();
    }
    destinations.remove(id);
    return destination.uri.toString();
  }

  void abort(String id) throws IOException {
    Destination destination = destinations.remove(id);
    if (destination == null) return;
    try {
      synchronized (destination) { destination.output.close(); }
    } finally {
      DocumentsContract.deleteDocument(resolver, destination.uri);
    }
  }

  @Override public synchronized void close() {
    closed = true;
    for (String id : destinations.keySet()) {
      try { abort(id); }
      catch (IOException error) { android.util.Log.w("OddlyImage", "清理未完成的保存失败", error); }
    }
  }
}
