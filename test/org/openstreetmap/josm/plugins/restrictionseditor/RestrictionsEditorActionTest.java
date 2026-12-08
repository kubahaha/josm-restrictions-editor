package org.openstreetmap.josm.plugins.restrictionseditor;

import java.util.Arrays;
import java.io.File;
import java.nio.file.Files;
import java.awt.image.BufferedImage;
import javax.swing.Action;
import javax.swing.Icon;
import javax.swing.SwingUtilities;
import org.openstreetmap.josm.data.Preferences;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.layer.OsmDataLayer;
import org.openstreetmap.josm.gui.progress.NullProgressMonitor;
import org.openstreetmap.josm.plugins.PluginInformation;
import org.openstreetmap.josm.plugins.ReadLocalPluginInformationTask;
import org.openstreetmap.josm.spi.preferences.Config;
import org.openstreetmap.josm.spi.preferences.IBaseDirectories;

public final class RestrictionsEditorActionTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static boolean containsRed(Icon icon) {
        if (icon == null || icon.getIconWidth() <= 0 || icon.getIconHeight() <= 0) return false;
        BufferedImage image = new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics graphics = image.getGraphics();
        icon.paintIcon(null, graphics, 0, 0);
        graphics.dispose();
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                int pixel = image.getRGB(x, y);
                int alpha = (pixel >>> 24) & 255;
                int red = (pixel >>> 16) & 255;
                int green = (pixel >>> 8) & 255;
                int blue = pixel & 255;
                if (alpha > 100 && red > 120 && red > green * 2 && red > blue * 2) return true;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("restrictionseditor-test-").toFile();
        Config.setBaseDirectoriesProvider(new IBaseDirectories() {
            @Override public File getPreferencesDirectory(boolean create) { return directory; }
            @Override public File getUserDataDirectory(boolean create) { return directory; }
            @Override public File getCacheDirectory(boolean create) { return directory; }
        });
        Preferences preferences = new Preferences();
        preferences.enableSaveOnPut(false);
        Config.setPreferencesInstance(preferences);
        PluginInformation info = new PluginInformation(new File("dist/restrictionseditor.jar"));
        check(info.canloadatruntime, "Built plugin must support runtime loading");
        check(containsRed(info.getScaledIcon()), "Plugin icon must display the red no U-turn sign");
        File pluginDirectory = new File(directory, "plugins");
        Files.createDirectories(pluginDirectory.toPath());
        Files.copy(info.file.toPath(), new File(pluginDirectory, "restrictionseditor.jar").toPath());
        class PluginScanner extends ReadLocalPluginInformationTask {
            PluginScanner() { super(NullProgressMonitor.INSTANCE); }
            void scan(File path) { scanLocalPluginRepository(NullProgressMonitor.INSTANCE, path); }
        }
        PluginScanner scanner = new PluginScanner();
        scanner.scan(pluginDirectory);
        check(scanner.getAvailablePlugins().stream().anyMatch(plugin ->
            "restrictionseditor".equals(plugin.name) && plugin.canloadatruntime),
            "Local plugin list must include the runtime-loadable plugin");
        Node junction = new Node(new LatLon(52, 21));
        Node west = new Node(new LatLon(52, 20.999));
        Node north = new Node(new LatLon(52.001, 21));
        Way first = new Way();
        first.setNodes(Arrays.asList(west, junction));
        first.put("highway", "residential");
        Way second = new Way();
        second.setNodes(Arrays.asList(junction, north));
        second.put("highway", "residential");
        Way nonRoad = new Way();
        nonRoad.setNodes(Arrays.asList(west, north));
        nonRoad.put("railway", "rail");
        DataSet data = new DataSet(junction, west, north, first, second, nonRoad);
        OsmDataLayer layer = new OsmDataLayer(data, "test", null);
        RestrictionsEditorPlugin.OpenEditorAction[] action = new RestrictionsEditorPlugin.OpenEditorAction[1];
        SwingUtilities.invokeAndWait(() -> {
            action[0] = new RestrictionsEditorPlugin.OpenEditorAction();
            check(containsRed((Icon) action[0].getValue(Action.SMALL_ICON)), "Action must display the no U-turn sign");
            check(!action[0].isEnabled(), "No layer must disable the action");
            MainApplication.getLayerManager().addLayer(layer);
            check(!action[0].isEnabled(), "Empty selection must disable the action");
            data.setSelected(west);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(!action[0].isEnabled(), "A node on one road must not enable the action");
            data.setSelected(junction);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(action[0].isEnabled(), "A junction must enable the action");
            RestrictionsEditorPlugin.OpenEditorAction loadedAfterSelection = new RestrictionsEditorPlugin.OpenEditorAction();
            check(loadedAfterSelection.isEnabled(), "Runtime-loaded action must recognize the existing selection");
            loadedAfterSelection.destroy();
            data.setSelected(junction, west);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(!action[0].isEnabled(), "Multiple selections must disable the action");
            data.setSelected(junction);
        });
        SwingUtilities.invokeAndWait(() -> {
            check(action[0].isEnabled(), "The action must be enabled again");
            MainApplication.getLayerManager().removeLayer(layer);
            check(!action[0].isEnabled(), "Removing the edit layer must disable the action");
            action[0].destroy();
        });
    }
}