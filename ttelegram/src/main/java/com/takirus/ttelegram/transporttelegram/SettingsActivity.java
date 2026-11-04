package com.takirus.ttelegram.transporttelegram;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.takirus.common.proxy.ProxyEntry;
import com.takirus.common.proxy.ProxySettings;
import com.takirus.ttelegram.R;
import com.takirus.ttelegram.transporttelegram.transport.TelegramTransport;

import java.util.List;

/**
 * Proxy settings: a list of servers (MTProto, SOCKS5, web), one active entry,
 * the global switch and the auto-switch delay.
 *
 * Rows are built in code on a one-second tick: the proxy state changes from the
 * transport thread while the user edits the list, so a plain rebuild is simpler
 * and safer than keeping an adapter in sync.
 */
public class SettingsActivity extends AppCompatActivity {

    private Switch cbEnabled;
    private Switch cbAuto;
    private LinearLayout llProxies;
    private LinearLayout llWait;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            render();
            ui.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ProxySettings.init(this);
        setContentView(R.layout.activity_telegram_settings);

        cbEnabled = findViewById(R.id.cbProxyEnabled);
        cbAuto = findViewById(R.id.cbAutoSwitch);
        llProxies = findViewById(R.id.llProxies);
        llWait = findViewById(R.id.llWait);

        cbEnabled.setChecked(ProxySettings.isEnabled());
        cbEnabled.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                ProxySettings.setEnabled(isChecked);
                applyToTransport();
                render();
            }
        });

        cbAuto.setChecked(ProxySettings.isAutoSwitch());
        cbAuto.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton buttonView, boolean isChecked) {
                ProxySettings.setAutoSwitch(isChecked);
                render();
            }
        });

        int[] delays = {5, 10, 15, 30, 60};
        int[] ids = {R.id.btWait5, R.id.btWait10, R.id.btWait15, R.id.btWait30, R.id.btWait60};
        for (int i = 0; i < ids.length; i++) {
            final int seconds = delays[i];
            findViewById(ids[i]).setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ProxySettings.setAutoSwitchSeconds(seconds);
                    render();
                }
            });
        }

        findViewById(R.id.btAddProxy).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEditor(null); }
        });

        findViewById(R.id.btProxyTest).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { testAll(); }
        });

        findViewById(R.id.btClose).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(tick);
        super.onPause();
    }

    //region rendering

    private void render() {
        if (llProxies == null) return;

        cbEnabled.setChecked(ProxySettings.isEnabled());
        cbAuto.setChecked(ProxySettings.isAutoSwitch());
        llWait.setVisibility(ProxySettings.isAutoSwitch() ? View.VISIBLE : View.GONE);

        int current = ProxySettings.getAutoSwitchSeconds();
        int[] delays = {5, 10, 15, 30, 60};
        int[] ids = {R.id.btWait5, R.id.btWait10, R.id.btWait15, R.id.btWait30, R.id.btWait60};
        for (int i = 0; i < ids.length; i++) {
            Button b = findViewById(ids[i]);
            if (b == null) continue;
            boolean selected = delays[i] == current;
            b.setAlpha(selected ? 1f : 0.55f);
            b.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }

        llProxies.removeAllViews();
        List<ProxyEntry> entries = ProxySettings.getEntries();
        String activeId = ProxySettings.getActiveId();
        if (entries.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(R.string.ttm_proxy_empty);
            empty.setPadding(8, 16, 8, 16);
            llProxies.addView(empty);
            return;
        }

        for (ProxyEntry entry : entries) {
            llProxies.addView(buildRow(entry, entry.id.equals(activeId)));
        }
    }

    private View buildRow(final ProxyEntry entry, boolean active) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(8, 12, 8, 12);

        RadioButton radio = new RadioButton(this);
        radio.setChecked(active);
        radio.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                ProxySettings.setActive(entry.id);
                applyToTransport();
                testEntry(entry);
                render();
            }
        });
        row.addView(radio);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(ProxyEntry.typeLabel(entry.type) + "  " + entry.host + ":" + entry.port);
        title.setTextSize(16f);
        text.addView(title);

        TextView status = new TextView(this);
        status.setTextSize(13f);
        if (entry.lastOk == null) {
            status.setText(R.string.ttm_proxy_status_unknown);
            status.setTextColor(0xFFAAAAAA);
        } else if (entry.lastOk) {
            status.setText(getString(active
                    ? R.string.ttm_proxy_status_connected
                    : R.string.ttm_proxy_status_available, entry.lastPingMs));
            status.setTextColor(0xFF00BFA5);
        } else {
            status.setText(R.string.ttm_proxy_status_failed);
            status.setTextColor(0xFFE53935);
        }
        text.addView(status);
        row.addView(text);

        Button edit = new Button(this);
        edit.setText("⋯");
        edit.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showEditor(entry); }
        });
        row.addView(edit);

        return row;
    }

    //endregion

    //region editor

    private void showEditor(final ProxyEntry original) {
        final ProxyEntry entry = original == null ? new ProxyEntry() : original.copy();

        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(24, 8, 24, 8);

        final RadioGroup types = new RadioGroup(this);
        types.setOrientation(RadioGroup.HORIZONTAL);
        String[] labels = {"SOCKS5", "MTProto", "HTTP"};
        String[] values = {ProxyEntry.TYPE_SOCKS5, ProxyEntry.TYPE_MTPROTO, ProxyEntry.TYPE_HTTP};
        for (int i = 0; i < labels.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(labels[i]);
            rb.setTag(values[i]);
            rb.setId(1000 + i);
            types.addView(rb);
            if (values[i].equals(entry.type)) rb.setChecked(true);
        }
        form.addView(types);

        // Explains what the selected type expects: Telegram's experimental
        // "WEB proxy" is a WebView tunnel that TDLib cannot use, so the plain
        // HTTP proxy is offered here and the difference is spelled out.
        final TextView typeHint = new TextView(this);
        typeHint.setTextSize(12f);
        typeHint.setPadding(0, 4, 0, 8);
        form.addView(typeHint);

        final EditText host = field(form, R.string.ttm_proxy_host, entry.host,
                InputType.TYPE_CLASS_TEXT);
        final EditText port = field(form, R.string.ttm_proxy_port, String.valueOf(entry.port),
                InputType.TYPE_CLASS_NUMBER);
        final EditText secret = field(form, R.string.ttm_proxy_secret, entry.secret,
                InputType.TYPE_CLASS_TEXT);
        final EditText user = field(form, R.string.ttm_proxy_user, entry.user,
                InputType.TYPE_CLASS_TEXT);
        final EditText pass = field(form, R.string.ttm_proxy_pass, entry.pass,
                InputType.TYPE_CLASS_TEXT);

        final Runnable updateVisibility = new Runnable() {
            @Override public void run() {
                int checked = types.getCheckedRadioButtonId();
                String type = ProxyEntry.TYPE_MTPROTO;
                if (checked >= 0) {
                    RadioButton rb = types.findViewById(checked);
                    if (rb != null && rb.getTag() != null) type = rb.getTag().toString();
                }
                boolean mtproto = ProxyEntry.TYPE_MTPROTO.equals(type);
                boolean http = ProxyEntry.TYPE_HTTP.equals(type);
                secret.setVisibility(mtproto ? View.VISIBLE : View.GONE);
                user.setVisibility(mtproto ? View.GONE : View.VISIBLE);
                pass.setVisibility(mtproto ? View.GONE : View.VISIBLE);

                if (http) {
                    typeHint.setText(R.string.ttm_proxy_http_hint);
                } else if (mtproto) {
                    typeHint.setText(R.string.ttm_proxy_mtproto_hint);
                } else {
                    typeHint.setText(R.string.ttm_proxy_socks_hint);
                }
            }
        };
        types.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(RadioGroup group, int checkedId) {
                updateVisibility.run();
            }
        });
        updateVisibility.run();

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(original == null ? R.string.ttm_proxy_add : R.string.ttm_proxy_edit)
                .setView(scroll)
                .setPositiveButton(R.string.ttm_proxy_save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        if (original != null) {
            dialog.setButton(AlertDialog.BUTTON_NEUTRAL, getString(R.string.ttm_proxy_delete),
                    new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            ProxySettings.removeEntry(original.id);
                            applyToTransport();
                            render();
                        }
                    });
        }

        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override public void onShow(android.content.DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) {
                                int checked = types.getCheckedRadioButtonId();
                                String type = ProxyEntry.TYPE_MTPROTO;
                                if (checked >= 0) {
                                    RadioButton rb = types.findViewById(checked);
                                    if (rb != null && rb.getTag() != null) type = rb.getTag().toString();
                                }

                                int portValue = 443;
                                try {
                                    portValue = Integer.parseInt(port.getText().toString().trim());
                                } catch (Exception ignored) { }

                                entry.type = type;
                                entry.host = host.getText().toString().trim();
                                entry.port = portValue;
                                entry.secret = secret.getText().toString().trim();
                                entry.user = user.getText().toString().trim();
                                entry.pass = pass.getText().toString().trim();

                                if (!entry.isValid()) {
                                    Toast.makeText(SettingsActivity.this,
                                            R.string.ttm_proxy_bad, Toast.LENGTH_LONG).show();
                                    return;
                                }

                                String id = ProxySettings.saveEntry(entry);
                                if (id != null && ProxySettings.getActiveId().isEmpty()) {
                                    ProxySettings.setActive(id);
                                }
                                if (!ProxySettings.isEnabled()) ProxySettings.setEnabled(true);
                                applyToTransport();
                                testEntry(entry);
                                render();
                                dialog.dismiss();
                            }
                        });
            }
        });

        dialog.show();
    }

    private EditText field(LinearLayout parent, int hintRes, String value, int inputType) {
        EditText field = new EditText(this);
        field.setHint(hintRes);
        field.setText(value);
        field.setInputType(inputType);
        field.setSingleLine(true);
        parent.addView(field);
        return field;
    }

    //endregion

    //region actions

    private void applyToTransport() {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport != null) transport.applyProxyFromPreferences();
    }

    private void testEntry(ProxyEntry entry) {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport != null) transport.pingEntry(entry, null);
    }

    private void testAll() {
        TelegramTransport transport = LoginActivity.GetTransport();
        if (transport == null) {
            Toast.makeText(this, R.string.ttm_connect_not_ready, Toast.LENGTH_LONG).show();
            return;
        }
        for (ProxyEntry entry : ProxySettings.getEntries()) transport.pingEntry(entry, null);
        Toast.makeText(this, R.string.ttm_proxy_checking_all, Toast.LENGTH_SHORT).show();
    }

    //endregion
}
