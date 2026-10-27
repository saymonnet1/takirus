package delta2.system.delta2system.View.settings;

import androidx.appcompat.app.AppCompatActivity;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.Spinner;

import delta2.system.common.Log.L;
import delta2.system.delta2system.ModuleManager;
import delta2.system.delta2system.PreferencesHelper;
import delta2.system.delta2system.R;
import delta2.system.delta2system.View.StarterApp;

public class GlobalSettings extends AppCompatActivity {

    ListView modulesList;
    ModuleAllAdapter adapter;

    private static ModuleManager moduleManager;
    public static void init(ModuleManager m){ moduleManager = m; }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_global_settings);

        // Opening settings must not kill the running detector: this list is the
        // module registry and only reports state.
        L.log.debug("open");

        if (moduleManager != null) connectToAdapter();

        initControls();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Detection state is changed in the module's own screen, so refresh the
        // read-only indicator when coming back.
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void initControls(){
        CheckBox auto = findViewById(R.id.cbAutostart);
        auto.setChecked(PreferencesHelper.getAutoStart());
        auto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                PreferencesHelper.setAutoStart(((CheckBox) v).isChecked());
            }
        });

        Spinner spinner = findViewById(R.id.spLogLevel);
        final ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(this,
                R.array.log_level_array, android.R.layout.simple_spinner_item);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parentView, View selectedItemView, int position, long id) {
                String level = adapter.getItem(position).toString();
                PreferencesHelper.setLogLevel(level);
                try { L.setLogLevel(level); } catch (Exception ignored) { }
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });

        spinner.setAdapter(adapter);
        spinner.setSelection(Math.max(0, adapter.getPosition(PreferencesHelper.getLogLevel())));
    }

    private void connectToAdapter(){
        adapter = new ModuleAllAdapter(this, R.layout.list_item_select, moduleManager.GetAllModules(), moduleManager);
        modulesList = findViewById(R.id.modulsList);
        modulesList.setAdapter(adapter);
    }

    public void OnExitAndRun(View v){
        StarterApp.StartApp(this);
        finish();
    }
}
