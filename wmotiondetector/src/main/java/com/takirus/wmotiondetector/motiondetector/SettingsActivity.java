package com.takirus.wmotiondetector.motiondetector;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.takirus.common.Helper;
import com.takirus.wmotiondetector.R;
import com.takirus.wmotiondetector.motiondetector.Detector.CamearaProps;
import com.takirus.wmotiondetector.motiondetector.Detector.CameraPropHelper;
import com.takirus.wmotiondetector.motiondetector.Mediator.ICameraStarted;
import com.takirus.wmotiondetector.motiondetector.Mediator.ICommandExcecuted;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;
import com.takirus.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

/**
 * Detector settings: what the camera produces and how sensitive it is.
 *
 * There is no preview and no file management here on purpose: frames are sent to
 * the chat and deleted after delivery, so the screen only exposes the parameters
 * that change detection.
 */
public class SettingsActivity extends AppCompatActivity
        implements ICommandExcecuted, ICameraStarted, AdapterView.OnItemSelectedListener {

    private Spinner spCamera;
    private Spinner spCameraSize;
    private Spinner spCameraAngle;
    private Button btStartStop;
    private EditText edDelta;
    private EditText edMinInterval;
    private EditText edFrameInterval;
    private TextView tvDetectorState;

    private boolean initializing = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_motiondetector_settings);

        PreferencesHelper.init(getApplicationContext());

        MediatorMD.registerCommandExcecuted(this);
        MediatorMD.setOnCameraStarted(this);

        spCamera = findViewById(R.id.spCamera);
        spCameraSize = findViewById(R.id.spCameraSize);
        spCameraAngle = findViewById(R.id.spCameraAngle);
        btStartStop = findViewById(R.id.btStartStop);
        edDelta = findViewById(R.id.edDelta);
        edMinInterval = findViewById(R.id.edMinInterval);
        edFrameInterval = findViewById(R.id.edFrameInterval);
        tvDetectorState = findViewById(R.id.tvDetectorState);

        spCamera.setOnItemSelectedListener(this);
        spCameraSize.setOnItemSelectedListener(this);
        spCameraAngle.setOnItemSelectedListener(this);

        refresh();
        initializing = false;

        // The camera may be released while detection is stopped; read the size
        // list off the UI thread so the spinner is populated anyway.
        new Thread(new Runnable() {
            @Override public void run() {
                final CamearaProps size = CameraPropHelper.readSizesNow(PreferencesHelper.getCameraIdx());
                if (size.values == null || size.values.isEmpty()) return;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        fillSpinner(spCameraSize, size);
                    }
                });
            }
        }, "wmd-size-list").start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        MediatorMD.unregisterCommandExcecuted(this);
    }

    @Override
    public void OnCommandExcecuted(String command) {
        runOnUiThread(new Runnable() {
            public void run() { refreshSpinners(); }
        });
    }

    @Override
    public void OnCameraStartted(boolean isStarted) {
        if (isStarted) runOnUiThread(new Runnable() {
            public void run() { refreshSpinners(); }
        });
    }

    private void refresh() {
        setStartStop();
        edDelta.setText(String.valueOf(PreferencesHelper.getDelta()));
        edMinInterval.setText(String.valueOf(PreferencesHelper.getMinSaveIntervalSec()));
        edFrameInterval.setText(String.valueOf(PreferencesHelper.getFrameInterval()));
        refreshSpinners();
    }

    private void setStartStop() {
        boolean running = PreferencesHelper.GetIsActive();
        btStartStop.setText(running ? R.string.wmd_stop : R.string.wmd_start);
        tvDetectorState.setText(getString(R.string.wmd_state_label,
                getString(running ? R.string.wmd_state_running : R.string.wmd_state_stopped)));
    }

    private void refreshSpinners() {
        try {
            fillSpinner(spCamera, CameraPropHelper.getPropsCamera());
            fillSpinner(spCameraAngle, CameraPropHelper.getPropsCameraAngle());

            CamearaProps size = CameraPropHelper.getCachedCameraSize();
            if (size.values != null && !size.values.isEmpty()) fillSpinner(spCameraSize, size);
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
    }

    private void fillSpinner(Spinner spinner, CamearaProps props) {
        if (spinner == null || props == null || props.values == null || props.values.isEmpty()) return;

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, props.values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        if (props.current >= 0 && props.current < props.values.size()) {
            spinner.setSelection(props.current);
        }
    }

    public void onStartStopClick(View view) {
        PreferencesHelper.SetIsActive(!PreferencesHelper.GetIsActive());
        setStartStop();
    }

    public void onSaveDeltaClick(View view) {
        try {
            PreferencesHelper.setDelta(Integer.parseInt(edDelta.getText().toString()));
        } catch (Exception ignored) { }
    }

    public void onSaveFrameIntervalClick(View view) {
        try {
            int value = Integer.parseInt(edFrameInterval.getText().toString());
            if (value < 100) value = 100;
            if (value > 5000) value = 5000;
            PreferencesHelper.setFrameInterval(value);
            edFrameInterval.setText(String.valueOf(PreferencesHelper.getFrameInterval()));
        } catch (Exception ignored) { }
    }

    public void onSaveMinIntervalClick(View view) {
        try {
            PreferencesHelper.setMinSaveIntervalSec(Integer.parseInt(edMinInterval.getText().toString()));
        } catch (Exception ignored) { }
    }

    public void onMinimizeClick(View view) { finish(); }

    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        if (initializing) return;
        if (parent == spCamera && PreferencesHelper.getCameraIdx() != position) {
            PreferencesHelper.setCameraIdx(position);
            MediatorMD.OnCommandExcecuted("set camera");
        } else if (parent == spCameraSize && PreferencesHelper.getCameraSizeIdx() != position) {
            PreferencesHelper.setCameraSizeIdx(position);
            MediatorMD.OnCommandExcecuted("set size");
        } else if (parent == spCameraAngle && PreferencesHelper.getCameraAngleIdx() != position) {
            PreferencesHelper.setCameraAngleIdx(position);
        }
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) { }
}
