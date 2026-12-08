package org.openstreetmap.josm.plugins.restrictionseditor;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.event.ActionEvent;
import java.util.Collection;
import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MainMenu;
import org.openstreetmap.josm.plugins.Plugin;
import org.openstreetmap.josm.plugins.PluginInformation;

public class RestrictionsEditorPlugin extends Plugin {
    public RestrictionsEditorPlugin(PluginInformation info) {
        super(info);
        MainMenu.add(MainApplication.getMenu().toolsMenu, new OpenEditorAction());
    }

    static class OpenEditorAction extends JosmAction {
        OpenEditorAction() {
            super(tr("Turn restriction editor"), "presets/vehicle/restriction/turn_restrictions/no_u_turn", tr("Open turn restriction editor"),
                    null, true, "restrictionseditor", true);
            updateEnabledState();
        }

        private Node selectedJunction() {
            DataSet data = getLayerManager().getEditDataSet();
            if (data == null || data.isLocked() || data.getSelected().size() != 1
                    || data.getSelectedNodes().size() != 1) {
                return null;
            }
            Node via = data.getSelectedNodes().iterator().next();
            return via.isUsable() && RestrictionModel.roads(via).size() >= 2 ? via : null;
        }

        @Override
        protected void updateEnabledState() {
            setEnabled(selectedJunction() != null);
        }

        @Override
        protected void updateEnabledState(Collection<? extends OsmPrimitive> selection) {
            updateEnabledState();
        }

        @Override
        public void actionPerformed(ActionEvent event) {
            DataSet data = MainApplication.getLayerManager().getEditDataSet();
            Node via = selectedJunction();
            if (via != null) {
                new RestrictionDialog(data, via).setVisible(true);
            }
        }
    }
}