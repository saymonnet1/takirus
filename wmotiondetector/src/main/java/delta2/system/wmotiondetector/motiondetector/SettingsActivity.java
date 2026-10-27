package delta2.system.wmotiondetector.motiondetector;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Timer;
import java.util.TimerTask;

import delta2.system.common.FileStructure;
import delta2.system.common.Helper;
import delta2.system.wmotiondetector.R;
import delta2.system.wmotiondetector.motiondetector.Common.RawPicture;
import delta2.system.wmotiondetector.motiondetector.Detector.CamearaProps;
import delta2.system.wmotiondetector.motiondetector.Mediator.ICameraStarted;
import delta2.system.wmotiondetector.motiondetector.Mediator.ICommandExcecuted;
import delta2.system.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;
import delta2.system.wmotiondetector.motiondetector.Preferences.PreferencesHelper;

public class SettingsActivity extends AppCompatActivity
        implements IGetRawPictureCallback, ICommandExcecuted, ICameraStarted,
        AdapterView.OnItemSelectedListener {

    private Timer mTimer;
    private TimerTaskPict mTimerTask;
    private RawPicture _current;

    private SurfaceView sfPreviw;
    private CheckBox cbShowPreview;
    private CheckBox cbSavePhoto;
    private Spinner spCamera;
    private Spinner spCameraSize;
    private Spinner spCameraAngle;
    private Button btStartStop;
    private EditText edDelta;
    private EditText edFrameInterval;
    private EditText edMinInterval;
    private TextView tvSavePath;
    private TextView tvLogPath;
    private TextView tvDetectorState;

    private boolean initializing = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_motiondetector_settings);

        PreferencesHelper.init(getApplicationContext());

        MediatorMD.registerCommandExcecuted(this);
        MediatorMD.setOnCameraStarted(this);

        sfPreviw = findViewById(R.id.sfPrev);
        cbShowPreview = findViewById(R.id.cbShowPreview);
        cbSavePhoto = findViewById(R.id.cbSavePhoto);
        spCamera = findViewById(R.id.spCamera);
        spCameraSize = findViewById(R.id.spCameraSize);
        spCameraAngle = findViewById(R.id.spCameraAngle);
        btStartStop = findViewById(R.id.btStartStop);
        edDelta = findViewById(R.id.edDelta);
        edFrameInterval = findViewById(R.id.edFrameInterval);
        edMinInterval = findViewById(R.id.edMinInterval);
        tvSavePath = findViewById(R.id.tvSavePath);
        tvLogPath = findViewById(R.id.tvLogPath);
        tvDetectorState = findViewById(R.id.tvDetectorState);

        spCamera.setOnItemSelectedListener(this);
        spCameraSize.setOnItemSelectedListener(this);
        spCameraAngle.setOnItemSelectedListener(this);

        tvSavePath.setText(FileStructure.getPublicPhotosDisplayPath());
        tvLogPath.setText(FileStructure.getLogDir());

        refresh();
        initializing = false;
    }

    @Override
    public void onStart() {
        super.onStart();
        _current = new RawPicture(this);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        MediatorMD.unregisterCommandExcecuted(this);
        if (mTimer != null) mTimer.cancel();
        mTimerTask = null;
        mTimer = null;
        if (_current != null) _current.OnDestroy();
        _current = null;
    }

    @Override
    public void OnGetRawPicture() {
        runOnUiThread(new DrawPicture(this));
    }

    @Override
    public void OnCommandExcecuted(String comand) {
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
        cbShowPreview.setChecked(false);
        cbSavePhoto.setChecked(PreferencesHelper.getSavePhoto());
        edDelta.setText(String.valueOf(PreferencesHelper.getDelta()));
        edFrameInterval.setText(String.valueOf(PreferencesHelper.getFrameInterval()));
        edMinInterval.setText(String.valueOf(PreferencesHelper.getMinSaveIntervalSec()));
        refreshSpinners();
    }

    private void setStartStop() {
        // The button is an action, so it names what a tap will do; the state is
        // shown separately above it, so the screen never reads as "Стоп" while
        // the detector is actually running.
        boolean running = MediatorMD.IsActive();
        btStartStop.setText(running ? R.string.wmd_stop : R.string.wmd_start);
        tvDetectorState.setText(getString(R.string.wmd_state_label,
                getString(running ? R.string.wmd_state_running : R.string.wmd_state_stopped)));
    }

    private void refreshSpinners() {
        try {
            CamearaProps cam = MediatorMD.GetCameraProps("camera");
            if (cam != null && cam.values != null && !cam.values.isEmpty()) {
                ArrayAdapter<String> a = new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_item, cam.values);
                a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                int cur = cam.current;
                spCamera.setAdapter(a);
                if (cur >= 0 && cur < cam.values.size()) spCamera.setSelection(cur);
            }

            CamearaProps size = MediatorMD.GetCameraProps("size");
            if (size != null && size.values != null && !size.values.isEmpty()) {
                ArrayAdapter<String> a = new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_item, size.values);
                a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                int cur = size.current;
                spCameraSize.setAdapter(a);
                if (cur >= 0 && cur < size.values.size()) spCameraSize.setSelection(cur);
            }

            CamearaProps angle = MediatorMD.GetCameraProps("angle");
            if (angle != null && angle.values != null && !angle.values.isEmpty()) {
                ArrayAdapter<String> a = new ArrayAdapter<>(this,
                        android.R.layout.simple_spinner_item, angle.values);
                a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                int cur = angle.current;
                spCameraAngle.setAdapter(a);
                if (cur >= 0 && cur < angle.values.size()) spCameraAngle.setSelection(cur);
            }
        } catch (Exception e) {
            Helper.Ex2Log(e);
        }
    }

    public void onClick(View view) {
        if (view == cbShowPreview) start_stop_preview(cbShowPreview.isChecked());
    }

    public void onStartStopClick(View view) {
        // The app-level ModuleManager owns module lifecycle, so it is asked to
        // start/stop the detector for real (camera released), not just to flip
        // a local flag.
        MediatorMD.OnCommandExcecuted("toggle-active");
        boolean running = MediatorMD.IsActive();
        setStartStop();
        if (!running) start_stop_preview(false);
    }

    public void onSaveDeltaClick(View view) {
        try {
            PreferencesHelper.setDelta(Integer.parseInt(edDelta.getText().toString()));
        } catch (Exception ignored) { }
    }

    public void onSaveFrameIntervalClick(View view) {
        try {
            PreferencesHelper.setFrameInterval(Integer.parseInt(edFrameInterval.getText().toString()));
        } catch (Exception ignored) { }
    }

    public void onSaveMinIntervalClick(View view) {
        try {
            PreferencesHelper.setMinSaveIntervalSec(Integer.parseInt(edMinInterval.getText().toString()));
        } catch (Exception ignored) { }
    }

    public void onSavePhotoChanged(View view) {
        PreferencesHelper.setSavePhoto(cbSavePhoto.isChecked());
    }

    public void onOpenFolderClick(View view) {
        String displayPath = FileStructure.getPublicPhotosDisplayPath();
        copyToClipboard(displayPath);
        Toast.makeText(this, getString(R.string.wmd_path_copied) + ": " + displayPath,
                Toast.LENGTH_LONG).show();

        try {
            Intent i;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(Uri.parse("content://media/external/images/media"), "image/*");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                java.io.File publicDir = new java.io.File(
                        android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_PICTURES), "delta2system");
                if (!publicDir.exists()) publicDir.mkdirs();
                java.io.File probe = new java.io.File(publicDir, ".nomedia");
                if (!probe.exists()) probe.createNewFile();
                Uri uri = androidx.core.content.FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider", probe);
                i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "resource/folder");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            }
            startActivity(Intent.createChooser(i, getString(R.string.wmd_open_gallery)));
        } catch (Exception e) {
            Toast.makeText(this, displayPath, Toast.LENGTH_LONG).show();
        }
    }

    private void copyToClipboard(String value) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("d2s path", value));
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

    private void start_stop_preview(boolean isShow) {
        if (isShow) {
            mTimer = new Timer();
            mTimerTask = new TimerTaskPict(_current);
            mTimer.schedule(mTimerTask, 0, 400);
        } else {
            if (mTimer != null) mTimer.cancel();
            mTimer = null;
            mTimerTask = null;
        }
    }

    static class DrawPicture implements Runnable {
        private final SettingsActivity activity;
        DrawPicture(SettingsActivity a) { activity = a; }

        @Override
        public void run() {
            if (activity.sfPreviw == null || activity._current == null) return;
            Canvas canvas = null;
            SurfaceHolder surfaceHolder = activity.sfPreviw.getHolder();
            try {
                canvas = surfaceHolder.lockCanvas(null);
                if (canvas != null) {
                    synchronized (surfaceHolder) {
                        canvas.drawColor(Color.BLACK);
                        canvas.drawBitmap(
                                activity._current.getBitmapPreview(activity.sfPreviw.getWidth(),
                                        activity.sfPreviw.getHeight()),
                                new Matrix(), null);
                    }
                }
            } catch (Exception ex) {
                Helper.Ex2Log(ex);
            } finally {
                if (canvas != null) surfaceHolder.unlockCanvasAndPost(canvas);
            }
        }
    }

    class TimerTaskPict extends TimerTask {
        private final RawPicture _pic;
        TimerTaskPict(RawPicture pic) { _pic = pic; }

        @Override
        public void run() { MediatorMD.GetRawPciture(_pic, true); }
    }
}

