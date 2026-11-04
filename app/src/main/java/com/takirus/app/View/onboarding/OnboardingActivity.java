package com.takirus.app.View.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.takirus.app.PreferencesHelper;
import com.takirus.app.R;
import com.takirus.app.View.AboutActivity;
import com.takirus.app.View.StarterApp;

/**
 * Single start screen: what the app does, that the camera works in the background,
 * and one button that accepts the terms. Everything longer lives in AboutActivity
 * so the first run stays short.
 */
public class OnboardingActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        findViewById(R.id.btAccept).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                accept();
            }
        });

        findViewById(R.id.btAbout).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(OnboardingActivity.this, AboutActivity.class));
            }
        });
    }

    private void accept() {
        PreferencesHelper.setOnboardingAccepted(true);
        StarterApp.StartApp(this);
        finish();
    }
}
