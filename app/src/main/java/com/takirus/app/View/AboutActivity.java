package com.takirus.app.View;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.InputStream;
import java.util.Scanner;

import com.takirus.app.R;

/**
 * Legal information: what the app does with the camera and the data, plus the
 * licenses of the third-party components that are actually shipped inside the
 * APK (TDLib is the important one - BSL-1.0 requires the notice to travel with
 * the binaries).
 */
public class AboutActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        TextView text = findViewById(R.id.tvAbout);
        text.setText(buildText());

        findViewById(R.id.btAboutClose).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    private String buildText() {
        StringBuilder sb = new StringBuilder();
        sb.append(getString(R.string.about_disclaimer)).append("\n\n");
        sb.append(getString(R.string.about_licenses_intro)).append("\n\n");
        sb.append("• Telegram Database Library (TDLib) — Boost Software License 1.0\n");
        sb.append("• AndroidX / AppCompat — Apache License 2.0\n");
        sb.append("• ZXing core (QR codes) — Apache License 2.0\n");
        sb.append("• SLF4J — MIT License\n");
        sb.append("• Logback-Android — EPL 1.0 / LGPL 2.1\n\n");
        sb.append(getString(R.string.about_tdlib_text)).append("\n\n");
        sb.append(readAsset("tdlib_license.txt"));
        return sb.toString();
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name);
             Scanner scanner = new Scanner(in, "UTF-8")) {
            scanner.useDelimiter("\\A");
            return scanner.hasNext() ? scanner.next() : "";
        } catch (Exception e) {
            return "";
        }
    }
}
