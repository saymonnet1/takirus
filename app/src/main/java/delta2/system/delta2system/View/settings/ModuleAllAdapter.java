package delta2.system.delta2system.View.settings;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.TextView;

import java.util.ArrayList;

import delta2.system.common.interfaces.module.IModule;
import delta2.system.delta2system.ModuleManager;
import delta2.system.delta2system.PreferencesHelper;
import delta2.system.delta2system.R;


/**
 * Module registry.
 *
 * The checkbox switches the module itself off and on; the row stays visible in
 * both cases so the module can be enabled again and its settings stay reachable.
 * The state label reports whether the module is doing its work right now —
 * detection is toggled from the module's own screen.
 */
public class ModuleAllAdapter extends ArrayAdapter<IModule> {
    private final LayoutInflater inflater;
    private final int layout;
    private final Context _context;
    private final ModuleManager moduleManager;

    public ModuleAllAdapter(Context context, int resource, ArrayList<IModule> plugins,
                            ModuleManager moduleManager) {
        super(context, resource, plugins);
        _context = context;
        this.layout = resource;
        this.inflater = LayoutInflater.from(context);
        this.moduleManager = moduleManager;
    }

    public View getView(int position, View convertView, ViewGroup parent) {

        final ViewHolder viewHolder;
        if (convertView == null) {
            convertView = inflater.inflate(this.layout, parent, false);
            viewHolder = new ViewHolder(convertView);
            convertView.setTag(viewHolder);
        } else {
            viewHolder = (ViewHolder) convertView.getTag();
        }

        final IModule module = this.getItem(position);
        final boolean moduleOn = PreferencesHelper.getIsActiveModule(module.GetModuleID());

        viewHolder.nameView.setText(module.GetDescription());
        viewHolder.codeView.setText(module.GetShortName());
        viewHolder.cbActive.setChecked(moduleOn);
        // This list switches modules themselves; whether detection is running is
        // the detector's own business and is shown on its screen and in info.
        viewHolder.stateView.setText(moduleOn ? R.string.module_enabled : R.string.module_disabled);

        viewHolder.cbActive.setEnabled(moduleManager != null);
        viewHolder.cbActive.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean enabled = viewHolder.cbActive.isChecked();
                if (moduleManager != null) moduleManager.SetModuleEnabled(module, enabled);
                notifyDataSetChanged();
            }
        });

        return convertView;
    }

    private class ViewHolder {
        final TextView nameView, codeView, stateView;
        final CheckBox cbActive;
        ViewHolder(View view){
            nameView = view.findViewById(R.id.tName);
            codeView = view.findViewById(R.id.tCode);
            stateView = view.findViewById(R.id.tvModuleState);
            cbActive = view.findViewById(R.id.cbSelectItem);
        }
    }
}
