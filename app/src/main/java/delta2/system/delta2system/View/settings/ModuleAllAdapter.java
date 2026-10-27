package delta2.system.delta2system.View.settings;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.ArrayList;

import delta2.system.common.interfaces.module.IModule;
import delta2.system.delta2system.R;
import delta2.system.wmotiondetector.motiondetector.Mediator.MediatorMD;

/**
 * Read-only module list.
 *
 * Modules are always loaded and can not be switched off from here: they keep
 * their settings and stay reachable for a future transport module. The row
 * only reports whether the module is doing its work right now; turning it on
 * and off lives in the module's own settings screen.
 */
public class ModuleAllAdapter extends ArrayAdapter<IModule> {
    private final LayoutInflater inflater;
    private final int layout;
    private final Context _context;

    public ModuleAllAdapter(Context context, int resource, ArrayList<IModule> plugins) {
        super(context, resource, plugins);
        _context = context;
        this.layout = resource;
        this.inflater = LayoutInflater.from(context);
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

        viewHolder.nameView.setText(module.GetDescription());
        viewHolder.codeView.setText(module.GetShortName());
        viewHolder.stateView.setText(MediatorMD.IsActive()
                ? R.string.detection_on
                : R.string.detection_off);

        return convertView;
    }

    private class ViewHolder {
        final TextView nameView, codeView, stateView;
        ViewHolder(View view){
            nameView = view.findViewById(R.id.tName);
            codeView = view.findViewById(R.id.tCode);
            stateView = view.findViewById(R.id.tvModuleState);
        }
    }
}
