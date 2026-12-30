package uz.nex.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences p = getSharedPreferences("nex", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);
        TextView info = new TextView(this);
        info.setText("Nex — nemis tili do'stingiz\n\nClaude API kalitini kiriting (console.anthropic.com). "
                + "Kalit faqat shu telefonda saqlanadi.\n\n\"Nex\" yoki \"Hey Nex\" deb chaqiring. "
                + "Robotga bosish: nemischa / o'zbekcha tinglash. Uzoq bosish: o'chirish.");
        info.setTextSize(17);
        EditText key = new EditText(this);
        key.setHint("API kalit");
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setText(p.getString("key", ""));
        EditText az = new EditText(this);
        az.setHint("Azure Speech kaliti (o'zbekcha ovoz)");
        az.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        az.setText(p.getString("azkey", ""));
        EditText region = new EditText(this);
        region.setHint("Azure region, masalan westeurope");
        region.setSingleLine(true);
        region.setText(p.getString("region", ""));
        Button start = new Button(this);
        start.setText("Nexni yoqish");
        start.setOnClickListener(v -> {
            p.edit().putString("key", key.getText().toString().trim())
                    .putString("azkey", az.getText().toString().trim())
                    .putString("region", region.getText().toString().trim().toLowerCase()).apply();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                String[] perms = Build.VERSION.SDK_INT >= 33
                        ? new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}
                        : new String[]{Manifest.permission.RECORD_AUDIO};
                requestPermissions(perms, 1);
                toast("Ruxsat bering, so'ng tugmani yana bosing");
            } else if (!Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                toast("\"Boshqa ilovalar ustida ko'rsatish\"ni yoqing");
            } else {
                startForegroundService(new Intent(this, NexService.class));
                moveTaskToBack(true);
            }
        });
        root.addView(info);
        root.addView(key);
        root.addView(az);
        root.addView(region);
        root.addView(start);
        setContentView(root);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
