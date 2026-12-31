package com.home.dawa;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.ExifInterface;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    static final int FLAGS = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    static final int GREEN = Color.rgb(15, 118, 110);
    LinearLayout list;

    static JSONArray load(Context c) {
        try {
            return new JSONArray(c.getSharedPreferences("dawa", 0).getString("list", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void save(Context c, JSONArray a) {
        c.getSharedPreferences("dawa", 0).edit().putString("list", a.toString()).apply();
    }

    static String today() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    static File photo(Context c, String name) {
        File dir = new File(c.getFilesDir(), "photos");
        dir.mkdirs();
        return new File(dir, name);
    }

    static PendingIntent alarmIntent(Context c, int id) {
        Intent i = new Intent(c, Alarm.class).putExtra("id", id);
        return PendingIntent.getBroadcast(c, id, i, FLAGS);
    }

    static void schedule(Context c, JSONObject m) {
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, m.optInt("hour"));
        t.set(Calendar.MINUTE, m.optInt("minute"));
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (t.getTimeInMillis() <= System.currentTimeMillis()) t.add(Calendar.DATE, 1);
        AlarmManager am = (AlarmManager) c.getSystemService(ALARM_SERVICE);
        PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), FLAGS);
        PendingIntent ring = alarmIntent(c, m.optInt("id"));
        try {
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(t.getTimeInMillis(), show), ring);
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, t.getTimeInMillis(), ring);
        }
    }

    static void scheduleAll(Context c) {
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++) schedule(c, a.optJSONObject(i));
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(dp(8), dp(8), dp(8), dp(8));
        return t;
    }

    GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(16));
        return g;
    }

    TextView button(String s, int color) {
        TextView b = text(s, 22, Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(14), dp(12), dp(14));
        b.setBackground(round(color));
        return b;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Color.rgb(244, 251, 250));

        TextView title = text("💊 دوائي", 28, Color.WHITE);
        title.setBackgroundColor(GREEN);
        title.setPadding(dp(20), dp(20), dp(20), dp(20));
        root.addView(title);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView add = button("+ إضافة دواء", GREEN);
        add.setOnClickListener(v -> takePhoto());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(16), dp(8), dp(16), dp(16));
        root.addView(add, p);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        scheduleAll(this);
        render();
    }

    void render() {
        list.removeAllViews();
        JSONArray a = load(this);
        if (a.length() == 0) {
            list.addView(text("لا توجد أدوية. اضغط إضافة دواء.", 20, Color.DKGRAY));
        }
        for (int i = 0; i < a.length(); i++) {
            final int pos = i;
            final JSONObject m = a.optJSONObject(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackground(round(Color.WHITE));
            card.setElevation(dp(3));

            Bitmap picture = picture(photo(this, m.optInt("id") + ".jpg"));
            if (picture != null) {
                ImageView image = new ImageView(this);
                image.setImageBitmap(picture);
                card.addView(image, new LinearLayout.LayoutParams(-1, dp(180)));
            }

            int hour = m.optInt("hour");
            String time = String.format(Locale.US, "%d:%02d", hour % 12 == 0 ? 12 : hour % 12, m.optInt("minute"))
                    + (hour < 12 ? " صباحاً" : " مساءً");
            card.addView(text("⏰ " + time, 24, Color.BLACK));
            card.addView(text(m.optString("name"), 22, Color.DKGRAY));

            boolean taken = today().equals(m.optString("taken"));
            TextView done = button(taken ? "✅ أخذته اليوم" : "✓ أخذته",
                    taken ? Color.GRAY : Color.rgb(22, 163, 74));
            done.setOnClickListener(v -> {
                JSONArray all = load(this);
                try {
                    all.getJSONObject(pos).put("taken", taken ? "" : today());
                } catch (JSONException e) {
                    return;
                }
                save(this, all);
                ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(m.optInt("id"));
                render();
            });
            card.addView(done);

            card.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                        .setMessage("حذف " + m.optString("name") + "؟")
                        .setPositiveButton("حذف", (d, w) -> remove(pos))
                        .setNegativeButton("إلغاء", null)
                        .show();
                return true;
            });

            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.setMargins(dp(14), dp(10), dp(14), dp(4));
            list.addView(card, p);
        }
    }

    Bitmap picture(File f) {
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) return null;
        try {
            int way = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            int angle = way == 6 ? 90 : way == 3 ? 180 : way == 8 ? 270 : 0;
            if (angle != 0) {
                Matrix turn = new Matrix();
                turn.postRotate(angle);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), turn, true);
            }
        } catch (IOException ignored) { }
        return b;
    }

    void takePhoto() {
        photo(this, "new.jpg").delete();
        Uri uri = Uri.parse("content://com.home.dawa.photos/new.jpg");
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, uri);
        i.setClipData(ClipData.newRawUri("", uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            startActivityForResult(i, 1);
        } catch (ActivityNotFoundException e) {
            askName();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 1 && result == RESULT_OK) askName();
    }

    void askName() {
        EditText input = new EditText(this);
        input.setTextSize(22);
        input.setHint("مثال: دواء الضغط، حبة واحدة");
        new AlertDialog.Builder(this)
                .setTitle("اسم الدواء")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("التالي", (d, w) -> askTime(input.getText().toString().trim()))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    void askTime(String name) {
        new TimePickerDialog(this, (v, h, min) -> add(name, h, min), 8, 0, false).show();
    }

    void add(String name, int hour, int minute) {
        int id = (int) (System.currentTimeMillis() / 1000);
        photo(this, "new.jpg").renameTo(photo(this, id + ".jpg"));
        JSONArray a = load(this);
        try {
            JSONObject m = new JSONObject();
            m.put("id", id);
            m.put("name", name.isEmpty() ? "دواء" : name);
            m.put("hour", hour);
            m.put("minute", minute);
            a.put(m);
            save(this, a);
            schedule(this, m);
        } catch (JSONException e) {
            return;
        }
        render();
    }

    void remove(int pos) {
        JSONArray a = load(this);
        int id = a.optJSONObject(pos).optInt("id");
        ((AlarmManager) getSystemService(ALARM_SERVICE)).cancel(alarmIntent(this, id));
        ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(id);
        photo(this, id + ".jpg").delete();
        a.remove(pos);
        save(this, a);
        render();
    }

    public static class Alarm extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent intent) {
            int id = intent.getIntExtra("id", 0);
            JSONArray a = load(c);
            for (int i = 0; i < a.length(); i++) {
                JSONObject m = a.optJSONObject(i);
                if (m.optInt("id") != id) continue;
                schedule(c, m);
                if (!today().equals(m.optString("taken"))) ring(c, id, m.optString("name"));
            }
        }

        void ring(Context c, int id, String name) {
            NotificationManager nm = (NotificationManager) c.getSystemService(NOTIFICATION_SERVICE);
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            AudioAttributes audio = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM).build();
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel channel = new NotificationChannel(
                        "dawa", "منبه الدواء", NotificationManager.IMPORTANCE_HIGH);
                channel.setSound(sound, audio);
                channel.enableVibration(true);
                nm.createNotificationChannel(channel);
                b = new Notification.Builder(c, "dawa");
            } else {
                b = new Notification.Builder(c).setSound(sound, audio)
                        .setPriority(Notification.PRIORITY_HIGH);
            }
            Notification n = b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("حان وقت الدواء 💊")
                    .setContentText(name)
                    .setCategory(Notification.CATEGORY_ALARM)
                    .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), FLAGS))
                    .build();
            n.flags |= Notification.FLAG_INSISTENT;
            nm.notify(id, n);
        }
    }

    public static class Boot extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent intent) {
            scheduleAll(c);
        }
    }

    public static class PhotoProvider extends ContentProvider {
        @Override
        public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            return ParcelFileDescriptor.open(photo(getContext(), "new.jpg"),
                    ParcelFileDescriptor.parseMode(mode));
        }
        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "image/jpeg"; }
        @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] a) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    }
}
