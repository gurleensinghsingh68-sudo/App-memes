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