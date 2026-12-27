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