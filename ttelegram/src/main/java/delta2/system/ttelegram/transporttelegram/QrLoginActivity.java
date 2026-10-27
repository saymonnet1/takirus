package delta2.system.ttelegram.transporttelegram;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import delta2.system.ttelegram.R;

/**
 * Shows the QR code Telegram expects for a passwordless login.
 *
 * TDLib keeps refreshing the link while the login is pending, so the activity
 * receives new links through onNewIntent and re-renders the code.
 */
public class QrLoginActivity extends Activity {

    public static final String EXTRA_LINK = "_QR_LINK";

    private static QrLoginActivity instance;

    private ImageView ivQr;
    private TextView tvLink;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;

        setContentView(R.layout.activity_telegram_qr);
        ivQr = findViewById(R.id.ivQr);
        tvLink = findViewById(R.id.tvQrLink);

        findViewById(R.id.btQrRefresh).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (LoginActivity.GetTransport() != null) LoginActivity.GetTransport().requestQrCode();
            }
        });

        render(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        render(intent);
    }

    @Override
    protected void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    private void render(Intent intent) {
        if (intent == null) return;
        String link = intent.getStringExtra(EXTRA_LINK);
        if (link == null || link.isEmpty()) return;

        tvLink.setText(link);
        Bitmap bitmap = encode(link);
        if (bitmap != null) ivQr.setImageBitmap(bitmap);
    }

    private Bitmap encode(String text) {
        try {
            int size = 720;
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size);
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) {
                    bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    /** Closes the QR screen, e.g. once the login moved to another step. */
    public static void dismiss() {
        if (instance != null) {
            instance.finish();
            instance = null;
        }
    }
}
