# Meme Float update: search, video memes, sharing

Do these in order. Only the build after step 4 needs to succeed.

## 1. New file: `app/src/main/java/com/memefloat/ShareProvider.java`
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

## 2. `AndroidManifest.xml`: paste just above `</application>`
```xml
        <provider android:name=".ShareProvider"
            android:authorities="com.memefloat.files"
            android:exported="false"
            android:grantUriPermissions="true" />
```

## 3. Replace all of `MainActivity.java`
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

## 4. `BubbleService.java`: three changes
**a.** Add these two lines with the other imports:
```java
import android.text.Editable;
import android.text.TextWatcher;
```

**b.** Replace the whole `togglePanel()` method with:
```java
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
```

**c.** In `play()`, paste this just below the line `stopMeme();`:
```java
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
```
