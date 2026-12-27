package uz.nemis.sarguzasht;

import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView web;
    private TextToSpeech tts;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) { tts.setLanguage(Locale.GERMANY); tts.setSpeechRate(0.85f); }
        });
        web = new WebView(this);
        web.setFitsSystemWindows(true);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void speak(String text) { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "s"); }
        }, "AndroidTTS");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("window.appBack && window.appBack()", r -> { if (!"true".equals(r)) finish(); });
    }

    @Override protected void onDestroy() { tts.shutdown(); super.onDestroy(); }
}
