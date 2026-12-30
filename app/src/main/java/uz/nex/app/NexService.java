package uz.nex.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NexService extends Service implements RecognitionListener {
    private static final Pattern WAKE = Pattern.compile("\\b(nex|next|neks|nix|некс)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final String SYSTEM = "Sen Nex — quvnoq robotcha, foydalanuvchining do'sti va nemis tili ustozi. "
            + "Gapga usta, qiziqarli, hazilga moyil bo'l. O'quvchi A1 darajada. O'zbek tilida (lotin) qisqa gapir. "
            + "Har bir nemischa ibora «» ichida bo'lsin va tarjimasi berilsin. Xatoni muloyim tuzat. "
            + "Ko'pi bilan 4 qator, markdown yo'q, oxirida bitta savol yoki o'yin taklif qil.";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final JSONArray history = new JSONArray();
    private WindowManager wm;
    private RobotView robot;
    private TextView bubble;
    private SpeechRecognizer rec;
    private MediaPlayer player;
    private TextToSpeech tts;
    private boolean busy, dead;
    private long awakeUntil;

    private final Runnable listen = this::startListening;
    private final Runnable hide = () -> { if (bubble != null) bubble.setVisibility(TextView.GONE); };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("nex", "Nex", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, "nex")
                .setContentTitle("Nex tinglayapti").setSmallIcon(android.R.drawable.ic_btn_speak_now).build();
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        else startForeground(1, n);

        wm = getSystemService(WindowManager.class);
        int size = (int) (90 * getResources().getDisplayMetrics().density);
        robot = new RobotView(this);
        robot.setOnClickListener(v -> {
            robot.uzbek = !robot.uzbek;
            awakeUntil = System.currentTimeMillis() + 10000;
            if (rec != null) rec.cancel();
            schedule(300);
        });
        robot.setOnLongClickListener(v -> { stopSelf(); return true; });
        wm.addView(robot, params(size, size, Gravity.BOTTOM | Gravity.END, 24));

        bubble = new TextView(this);
        bubble.setBackgroundColor(0xF01C2140);
        bubble.setTextColor(0xFFFFFFFF);
        bubble.setTextSize(16);
        bubble.setPadding(32, 24, 32, 24);
        bubble.setVisibility(TextView.GONE);
        wm.addView(bubble, params(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM, size + 48));

        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(Locale.GERMANY);
            tts.setPitch(1.3f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { main.post(NexService.this::finishTalking); }
                @Override public void onError(String id) { main.post(NexService.this::finishTalking); }
            });
        });

        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            rec = SpeechRecognizer.createSpeechRecognizer(this);
            rec.setRecognitionListener(this);
            schedule(500);
        } else show("Telefonda nutqni tanish xizmati yo'q. Google ilovasini o'rnating.");
    }

    private WindowManager.LayoutParams params(int w, int h, int gravity, int y) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = gravity;
        lp.y = y;
        return lp;
    }

    private void schedule(long ms) {
        main.removeCallbacks(listen);
        if (!dead) main.postDelayed(listen, ms);
    }

    private void startListening() {
        if (rec == null || busy || dead) return;
        robot.awake = System.currentTimeMillis() < awakeUntil;
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, robot.uzbek ? "uz-UZ" : "de-DE");
        rec.startListening(i);
    }

    @Override public void onResults(Bundle results) {
        ArrayList<String> list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (list == null || list.isEmpty() || busy) { schedule(300); return; }
        String text = list.get(0).trim();
        Matcher m = WAKE.matcher(text);
        boolean called = m.find();
        if (!called && System.currentTimeMillis() >= awakeUntil) { schedule(300); return; }
        if (called) text = text.substring(m.end()).trim();
        if (text.isEmpty()) {
            awakeUntil = System.currentTimeMillis() + 10000;
            busy = true;
            show("Ha, eshitaman! 👂");
            speak("«Ja?»");
        } else ask(text);
    }

    @Override public void onError(int error) {
        if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
            show("Bu tilni telefon tanimadi. Nemischaga qaytdim.");
            robot.uzbek = false;
        }
        schedule(error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 1500 : 500);
    }

    private void ask(String text) {
        busy = true;
        show("Siz: " + text + "\n\nNex o'ylayapti…");
        String key = getSharedPreferences("nex", MODE_PRIVATE).getString("key", "");
        new Thread(() -> {
            try {
                JSONArray msgs = new JSONArray();
                for (int i = Math.max(0, history.length() - 12); i < history.length(); i++) msgs.put(history.get(i));
                JSONObject user = new JSONObject().put("role", "user").put("content", text);
                msgs.put(user);
                JSONObject body = new JSONObject().put("model", "claude-haiku-5-5")
                        .put("max_tokens", 1000).put("system", SYSTEM).put("messages", msgs);
                HttpURLConnection c = (HttpURLConnection) new URL("https://api.anthropic.com/v1/messages").openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(15000);
                c.setReadTimeout(60000);
                c.setRequestProperty("x-api-key", key);
                c.setRequestProperty("anthropic-version", "2023-06-01");
                c.setRequestProperty("content-type", "application/json");
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                if (c.getResponseCode() != 200) throw new Exception("xato " + c.getResponseCode());
                String json;
                try (InputStream in = c.getInputStream(); Scanner sc = new Scanner(in, "UTF-8")) {
                    json = sc.useDelimiter("\\A").next();
                }
                JSONArray content = new JSONObject(json).getJSONArray("content");
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < content.length(); i++) {
                    JSONObject block = content.getJSONObject(i);
                    if ("text".equals(block.getString("type"))) out.append(block.getString("text"));
                }
                String reply = out.toString().trim();
                if (reply.isEmpty()) throw new Exception("bo'sh javob");
                main.post(() -> answer(user, reply));
            } catch (Exception e) {
                main.post(() -> { show("Ulanolmadim: " + e.getMessage() + ". Internet va kalitni tekshiring."); finishTalking(); });
            }
        }).start();
    }

    private void answer(JSONObject user, String reply) {
        if (dead) return;
        try {
            history.put(user);
            history.put(new JSONObject().put("role", "assistant").put("content", reply));
        } catch (Exception ignored) { }
        show(reply);
        speak(reply);
    }

    /** Matn: o'zbekcha; «» ichidagi qism: nemischa. */
    private void speak(String text) {
        if (rec != null) rec.cancel();
        robot.talking = true;
        String key = getSharedPreferences("nex", MODE_PRIVATE).getString("azkey", "");
        String region = getSharedPreferences("nex", MODE_PRIVATE).getString("region", "");
        if (key.isEmpty() || !region.matches("[a-z0-9]+")) { speakGerman(text); return; }
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://" + region
                        + ".tts.speech.microsoft.com/cognitiveservices/v1").openConnection();
                c.setRequestMethod("POST");
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setRequestProperty("Ocp-Apim-Subscription-Key", key);
                c.setRequestProperty("Content-Type", "application/ssml+xml");
                c.setRequestProperty("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3");
                c.setRequestProperty("User-Agent", "Nex");
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(ssml(text).getBytes(StandardCharsets.UTF_8)); }
                if (c.getResponseCode() != 200) throw new Exception("xato " + c.getResponseCode());
                File f = new File(getCacheDir(), "nex.mp3");
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(f)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                main.post(() -> play(f));
            } catch (Exception e) {
                main.post(() -> speakGerman(text));
            }
        }).start();
    }

    private static String ssml(String text) {
        StringBuilder s = new StringBuilder("<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='uz-UZ'>");
        Matcher m = Pattern.compile("«([^»]*)»|([^«»]+)").matcher(text);
        while (m.find()) {
            boolean german = m.group(1) != null;
            String part = german ? m.group(1) : m.group(2);
            if (!part.matches("(?s).*\\p{L}.*")) continue;
            part = part.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
            s.append("<voice name='").append(german ? "de-DE-KatjaNeural" : "uz-UZ-MadinaNeural")
                    .append("'><prosody pitch='+10%'>").append(part).append("</prosody></voice>");
        }
        return s.append("</speak>").toString();
    }

    private void play(File f) {
        if (dead) return;
        try {
            if (player != null) player.release();
            player = new MediaPlayer();
            player.setDataSource(f.getPath());
            player.setOnCompletionListener(x -> finishTalking());
            player.setOnErrorListener((x, what, extra) -> { finishTalking(); return true; });
            player.prepare();
            player.start();
        } catch (Exception e) { finishTalking(); }
    }

    private void speakGerman(String text) {
        if (dead) return;
        StringBuilder german = new StringBuilder();
        Matcher m = Pattern.compile("«([^»]+)»").matcher(text);
        while (m.find()) german.append(m.group(1)).append(". ");
        if (german.length() == 0 || tts == null
                || tts.speak(german.toString(), TextToSpeech.QUEUE_FLUSH, null, "nex") != TextToSpeech.SUCCESS) finishTalking();
    }

    private void finishTalking() {
        if (dead) return;
        busy = false;
        robot.talking = false;
        awakeUntil = System.currentTimeMillis() + 15000;
        schedule(400);
    }

    private void show(String s) {
        if (dead) return;
        bubble.setText(s);
        bubble.setVisibility(TextView.VISIBLE);
        main.removeCallbacks(hide);
        main.postDelayed(hide, 20000);
    }

    @Override public void onDestroy() {
        dead = true;
        main.removeCallbacksAndMessages(null);
        if (rec != null) rec.destroy();
        if (tts != null) tts.shutdown();
        if (robot != null) wm.removeView(robot);
        if (bubble != null) wm.removeView(bubble);
        super.onDestroy();
    }

    @Override public void onReadyForSpeech(Bundle b) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float v) { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onPartialResults(Bundle b) { }
    @Override public void onEvent(int i, Bundle b) { }
}
