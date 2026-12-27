# Meme Float: all files

For each one: Add file > Create new file, type the path as the file name, paste the code, Commit. Keep this order.

## 1. `settings.gradle`
```groovy
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
include ':app'
```

## 2. `app/build.gradle`
```groovy
plugins { id 'com.android.application' version '8.7.3' }

android {
    namespace 'com.memefloat'
    compileSdk 35
    defaultConfig {
        applicationId 'com.memefloat'
        minSdk 28
        targetSdk 34
        versionCode 1
        versionName '1.0'
    }
}
```

## 3. `app/src/main/AndroidManifest.xml`
```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <application android:label="Meme Float"
        android:theme="@android:style/Theme.DeviceDefault">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <service android:name=".BubbleService" android:exported="false"
            android:foregroundServiceType="specialUse">
            <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Floating meme soundboard" />
        </service>
        <provider android:name=".ShareProvider"
            android:authorities="com.memefloat.files"
            android:exported="false"
            android:grantUriPermissions="true" />
    </application>
</manifest>
```

## 4. `app/src/main/java/com/memefloat/ShareProvider.java`
```java
package com.memefloat;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.*;

public class ShareProvider extends ContentProvider {
    File file(Uri u) {
        return new File(getContext().getFilesDir(), new File(u.getLastPathSegment()).getName());
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return u.getQueryParameter("type"); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(getType(u));
        MatrixCursor c = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        c.addRow(new Object[]{"meme." + ext, file(u).length()});
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
```

## 5. `app/src/main/java/com/memefloat/MainActivity.java`
```java
package com.memefloat;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class MainActivity extends Activity {
    static final int ADD = 1, ADD_SND = 2, REPLACE = 3, NEW_SND = 4;
    String id;
    LinearLayout list;

    static SharedPreferences names(Context c) { return c.getSharedPreferences("memes", 0); }
    static SharedPreferences types(Context c) { return c.getSharedPreferences("types", 0); }
    static File image(Context c, String id) { return new File(c.getFilesDir(), id + ".img"); }
    static File sound(Context c, String id) { return new File(c.getFilesDir(), id + ".snd"); }
    static File video(Context c, String id) { return new File(c.getFilesDir(), id + ".vid"); }

    static void share(Context c, String key) {
        boolean isVideo = video(c, key).exists();
        String[] options = isVideo ? new String[]{"Share video"}
                : new String[]{"Share picture", "Share sound"};
        AlertDialog dialog = new AlertDialog.Builder(c,
                android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setItems(options, (d, which) -> {
            File f = isVideo ? video(c, key) : which == 0 ? image(c, key) : sound(c, key);
            String type = types(c).getString(f.getName(), which == 0 ? "image/*" : "audio/*");
            Uri uri = Uri.parse("content://com.memefloat.files/" + f.getName()
                    + "?type=" + Uri.encode(type));
            Intent send = new Intent(Intent.ACTION_SEND).setType(type)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("meme", uri));
            c.startActivity(Intent.createChooser(send, "Share")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }).create();
        if (!(c instanceof Activity)) dialog.getWindow().setType(
                android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        dialog.show();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) id = b.getString("id");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        button(root, "Add meme", () -> {
            id = String.valueOf(System.currentTimeMillis());
            pick(ADD, "image/*", "video/*");
        });
        button(root, "Start floating bubble", () -> {
            if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } else {
                startForegroundService(new Intent(this, BubbleService.class));
            }
        });
        button(root, "Stop bubble", () -> stopService(new Intent(this, BubbleService.class)));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 0);
        refresh();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("id", id);
    }

    void button(LinearLayout parent, String text, Runnable action) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setOnClickListener(v -> action.run());
        parent.addView(btn);
    }

    void pick(int code, String... kinds) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(kinds.length == 1 ? kinds[0] : "*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, kinds);
        startActivityForResult(i, code);
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK || data == null) {
            if (code == ADD_SND) image(this, id).delete();
            return;
        }
        String type = getContentResolver().getType(data.getData());
        if (type == null) type = "application/octet-stream";
        boolean isVideo = type.startsWith("video");
        File target = isVideo ? video(this, id)
                : type.startsWith("image") ? image(this, id) : sound(this, id);
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Toast.makeText(this, "Could not copy that file", Toast.LENGTH_LONG).show();
            if (code == ADD_SND) image(this, id).delete();
            return;
        }
        types(this).edit().putString(target.getName(), type).apply();
        if (code == ADD && !isVideo) {
            Toast.makeText(this, "Now pick its sound", Toast.LENGTH_SHORT).show();
            pick(ADD_SND, "audio/*");
        } else if (code == ADD || code == ADD_SND) {
            askName();
        }
    }

    void askName() {
        final String current = id;
        EditText input = new EditText(this);
        input.setText(names(this).getString(current, ""));
        new AlertDialog.Builder(this).setTitle("Meme name").setView(input)
                .setCancelable(false)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    names(this).edit().putString(current, name.isEmpty() ? "Meme" : name).apply();
                    refresh();
                }).show();
    }

    void refresh() {
        list.removeAllViews();
        for (Map.Entry<String, ?> m : names(this).getAll().entrySet())
            button(list, "Edit: " + m.getValue(), () -> edit(m.getKey()));
    }

    void edit(String key) {
        boolean isVideo = video(this, key).exists();
        String[] options = isVideo
                ? new String[]{"Rename", "Share", "Delete", "Change video"}
                : new String[]{"Rename", "Share", "Delete", "Change picture", "Change sound"};
        new AlertDialog.Builder(this).setItems(options, (d, which) -> {
            id = key;
            if (which == 0) askName();
            if (which == 1) share(this, key);
            if (which == 2) {
                image(this, key).delete();
                sound(this, key).delete();
                video(this, key).delete();
                names(this).edit().remove(key).apply();
                refresh();
            }
            if (which == 3) pick(REPLACE, isVideo ? "video/*" : "image/*");
            if (which == 4) pick(NEW_SND, "audio/*");
        }).show();
    }
}
```

## 6. `app/src/main/java/com/memefloat/BubbleService.java`
```java
package com.memefloat;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.os.IBinder;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.Map;

public class BubbleService extends Service {
    WindowManager wm;
    View bubble, panel, meme;
    MediaPlayer player;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("bubble", "Bubble",
                NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "bubble")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Meme Float is on")
                .setContentIntent(open).build());
        wm = getSystemService(WindowManager.class);
        addBubble();
    }

    WindowManager.LayoutParams params(int w, int h) {
        return new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
    }

    void addBubble() {
        TextView b = new TextView(this);
        b.setText("😂");
        b.setTextSize(36);
        WindowManager.LayoutParams p = params(-2, -2);
        b.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = p.x;
                    startY = p.y;
                    moved = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    if (Math.abs(dx) > 15 || Math.abs(dy) > 15) moved = true;
                    if (moved) {
                        p.x = startX + (int) dx;
                        p.y = startY + (int) dy;
                        wm.updateViewLayout(v, p);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !moved) {
                    togglePanel();
                }
                return true;
            }
        });
        bubble = b;
        wm.addView(bubble, p);
    }

    void togglePanel() {
        if (panel != null) { closePanel(); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.DKGRAY);
        Button close = new Button(this);
        close.setText("Close");
        close.setOnClickListener(v -> closePanel());
        box.addView(close);
        EditText search = new EditText(this);
        search.setHint("Search memes");
        search.setSingleLine(true);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.LTGRAY);
        box.addView(search);
        LinearLayout items = new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(items);
        box.addView(scroll);
        fill(items, "");
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                fill(items, s.toString().toLowerCase());
            }
            @Override public void afterTextChanged(Editable e) {}
        });
        int height = getResources().getDisplayMetrics().heightPixels / 2;
        WindowManager.LayoutParams p = params(600, height);
        p.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        panel = box;
        wm.addView(panel, p);
    }

    void fill(LinearLayout items, String query) {
        items.removeAllViews();
        for (Map.Entry<String, ?> m : MainActivity.names(this).getAll().entrySet()) {
            String name = String.valueOf(m.getValue());
            if (!name.toLowerCase().contains(query)) continue;
            Button btn = new Button(this);
            btn.setText(name);
            btn.setOnClickListener(v -> { closePanel(); play(m.getKey()); });
            btn.setOnLongClickListener(v -> {
                closePanel();
                MainActivity.share(this, m.getKey());
                return true;
            });
            items.addView(btn);
        }
    }

    void play(String id) {
        stopMeme();
        if (MainActivity.video(this, id).exists()) {
            VideoView v = new VideoView(this);
            v.setVideoPath(MainActivity.video(this, id).getPath());
            v.setOnCompletionListener(mp -> stopMeme());
            v.setOnTouchListener((view, e) -> { stopMeme(); return true; });
            meme = v;
            wm.addView(meme, params(getResources().getDisplayMetrics().widthPixels * 3 / 4, -2));
            v.start();
            return;
        }
        try {
            ImageView view = new ImageView(this);
            Drawable d = ImageDecoder.decodeDrawable(
                    ImageDecoder.createSource(MainActivity.image(this, id)));
            view.setImageDrawable(d);
            view.setAdjustViewBounds(true);
            view.setOnClickListener(v -> stopMeme());
            if (d instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) d).start();
            int width = getResources().getDisplayMetrics().widthPixels * 3 / 4;
            meme = view;
            wm.addView(meme, params(width, -2));
            player = new MediaPlayer();
            player.setDataSource(MainActivity.sound(this, id).getPath());
            player.setOnCompletionListener(mp -> stopMeme());
            player.prepare();
            player.start();
        } catch (IOException e) {
            stopMeme();
            Toast.makeText(this, "Could not play this meme", Toast.LENGTH_SHORT).show();
        }
    }

    void stopMeme() {
        if (player != null) player.release();
        player = null;
        if (meme != null) wm.removeView(meme);
        meme = null;
    }

    @Override public void onDestroy() {
        stopMeme();
        closePanel();
        if (bubble != null) wm.removeView(bubble);
        super.onDestroy();
    }
}
```

## 7. `.github/workflows/build.yml`
```yaml
name: Build APK
on: [push, workflow_dispatch]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
      - uses: actions/setup-java@v5
        with:
          distribution: temurin
          java-version: 17
      - uses: gradle/actions/setup-gradle@v5
        with:
          gradle-version: '8.9'
      - run: gradle assembleDebug
      - uses: actions/upload-artifact@v6
        with:
          name: meme-float
          path: app/build/outputs/apk/debug/app-debug.apk
```
