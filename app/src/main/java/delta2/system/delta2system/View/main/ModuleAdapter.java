package delta2.system.delta2system.View.main;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.TextView;

import java.util.ArrayList;

import delta2.system.common.enums.ModuleState;
import delta2.system.common.interfaces.module.IModule;
import delta2.system.delta2system.R;

public class ModuleAdapter extends ArrayAdapter<IModule> {
    private LayoutInflater inflater;
    private int layout;
    Context _context;

    public ModuleAdapter(Context context, int resource, ArrayList<IModule> plugins) {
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
        viewHolder.infoViev.setText(getStateDescr(_context, module.GetModuleState()));

        viewHolder.SettingsButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { module.OpenSettings(); }
        });

        return convertView;
    }

    private class ViewHolder {
        final ImageButton SettingsButton;
        final TextView nameView, codeView, infoViev;
        ViewHolder(View view){
            SettingsButton = view.findViewById(R.id.bSettings);
            nameView = view.findViewById(R.id.tName);
            codeView = view.findViewById(R.id.tCode);
            infoViev = view.findViewById(R.id.tInfo);
        }
    }

    public static String getStateDescr(Context c, ModuleState s){
        if (s == null) return "";
        switch (s) {
            case error:      return c.getString(R.string.error);
            case work:       return c.getString(R.string.work);
            case stop:       return c.getString(R.string.state_stopped);
            case initFinish: return c.getString(R.string.state_ready);
            case initNeed:   return c.getString(R.string.initNeed);
            case initBegin:  return c.getString(R.string.initBegin);
            case startBegin: return c.getString(R.string.startBegin);
            default:         return "";
        }
    }
}

