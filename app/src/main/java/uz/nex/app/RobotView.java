package uz.nex.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

public class RobotView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    boolean talking, awake, uzbek;

    public RobotView(Context c) { super(c); }

    @Override protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis();
        float s = getWidth() / 120f;
        c.scale(s, s);
        p.setColor(0xFF8489FF);
        p.setStrokeWidth(4);
        c.drawLine(60, 22, 60, 9, p);
        c.drawRoundRect(8, 50, 20, 78, 6, 6, p);
        c.drawRoundRect(100, 50, 112, 78, 6, 6, p);
        p.setColor(awake ? 0xFF5EFF8A : 0xFFFFCA3A);
        c.drawCircle(60, 9, 7, p);
        p.setColor(0xFFDFE3FF);
        c.drawRoundRect(17, 22, 103, 104, 34, 34, p);
        p.setColor(0xFF1C2140);
        c.drawRoundRect(28, 37, 92, 87, 22, 22, p);
        p.setColor(0xFF5EF2FF);
        float eye = t % 4000 < 150 ? 1 : 9;
        c.drawOval(38, 58 - eye, 52, 58 + eye, p);
        c.drawOval(68, 58 - eye, 82, 58 + eye, p);
        float mouth = talking && (t / 180) % 2 == 0 ? 7 : 2.5f;
        c.drawRoundRect(52, 75 - mouth, 68, 75 + mouth, 3, 3, p);
        p.setTextSize(15);
        p.setColor(0xFF1C2140);
        c.drawText(uzbek ? "UZ" : "DE", 50, 101, p);
        postInvalidateDelayed(100);
    }
}
