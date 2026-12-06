package com.oddlylabs.image;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;

public final class GenerationService extends Service {
  static final String CHANNEL = "generation";
  private PowerManager.WakeLock wakeLock;

  @Override public void onCreate() {
    super.onCreate();
    NotificationManager manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel(CHANNEL, "生成任务", NotificationManager.IMPORTANCE_LOW));
    manager.createNotificationChannel(new NotificationChannel("completed", "任务完成", NotificationManager.IMPORTANCE_DEFAULT));
    wakeLock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OddlyImage:generation");
    wakeLock.setReferenceCounted(false);
  }

  static Notification notification(android.content.Context context, String channel, String title, String text) {
    PendingIntent open = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    return new Notification.Builder(context, channel)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(title)
      .setContentText(text)
      .setContentIntent(open)
      .setAutoCancel(!channel.equals(CHANNEL))
      .setOngoing(channel.equals(CHANNEL))
      .build();
  }

  @Override public int onStartCommand(Intent intent, int flags, int startId) {
    int count = intent == null ? 0 : intent.getIntExtra("count", 0);
    if (count <= 0) {
      stopForeground(STOP_FOREGROUND_REMOVE);
      stopSelf();
      return START_NOT_STICKY;
    }
    startForeground(1, notification(this, CHANNEL, "正在生成图片", count + " 个任务正在处理，点击返回应用"));
    if (!wakeLock.isHeld()) wakeLock.acquire(6 * 60 * 60 * 1000L);
    return START_NOT_STICKY;
  }

  @Override public void onTimeout(int startId, int fgsType) {
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  @Override public IBinder onBind(Intent intent) { return null; }

  @Override public void onDestroy() {
    if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
    super.onDestroy();
  }
}
