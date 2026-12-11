# Turn Restriction Editor for JOSM

A plugin for creating turn prohibition and mandatory turn relations, as well as no U-turn restrictions, at a single junction node. Requires JOSM 19613 or later and Java 11 or later.

## Installation and Use

1. Copy the JAR file to the JOSM plugins directory, usually `~/.local/share/JOSM/plugins/`.
2. In JOSM, go to **Preferences → Plugins**, find `restrictionseditor`, select the plugin, and confirm the settings. The plugin will load without restarting JOSM.
3. Download the junction data and select exactly one shared node connecting the roads.
4. Choose **Tools → Turn restriction editor**. The action can also be added to the toolbar through its settings. It is available when a single node connecting at least two ways on an editable layer is selected.
5. Select an incoming road using a numbered button on the diagram. Click the prohibition sign next to the desired outgoing road or the no U-turn button near the center of the junction. If necessary, the selected ways will be split at the node using JOSM's splitting mechanism. The split and the addition of the relation can be undone together in JOSM.

The diagram shows the directions of the first road segments extending from the node. The buttons account for traffic direction; hovering over one shows the road name. The selected incoming road is highlighted in blue, and its identifier links to the way's OpenStreetMap page if the way has already been uploaded. After an incoming road is selected, existing restrictions are shown as colored signs and possible new restrictions as black-and-white signs. Clicking an existing restriction without an exception deletes the relation without further confirmation; this can be undone in JOSM. The U-turn button appears after selecting an incoming road and is available when the selected road arm can also be used to leave the junction.

The type of a new turn prohibition is determined from the geometry of the first road segments. To change the suggestion, right-click an inactive sign and select the desired type, then click the sign to add the restriction. Selecting a type alone does not change the data. Existing mandatory turns have their own signs. Right-clicking an active sign lets you open the standard JOSM relation editor. When there are multiple restrictions for one movement, clicking the sign lets you choose a relation; it is opened in the editor if it has an exception, or deleted otherwise. Conditions and other tags are visible in the tooltip.

An exclamation mark next to a sign means that at least one associated relation has a non-empty `except` tag, such as an exception for buses. Clicking such a restriction opens the relation editor instead of deleting it. Details are also visible in the tooltip and the editor is available from the right-click menu. The plugin does not interpret or directly edit these exceptions.

Relations that cannot be unambiguously assigned to road arms are marked with a question mark; clicking opens the relation editor instead of deleting data. Deletion of a relation that is a member of another relation is blocked.

![](./demo.gif)

If an older version of the plugin is already loaded, replacing its JAR file alone will not replace the code in the running JOSM instance. Restart JOSM to use the new version.

## Building and Testing

A JDK with the `javac` and `jar` commands and a JOSM JAR file are required. The default path is `/usr/share/josm/josm.jar`; for a different installation, set the `JOSM_JAR` environment variable.

```sh
sh build.sh
sh test.sh
```

The output is `dist/restrictionseditor.jar`.

## Translations

The plugin uses the language configured in JOSM. Polish and English are available; missing translations are displayed in English, and some common strings may be translated by JOSM itself. Restart JOSM after changing the language.

Polish translations are in `po/pl.po`. After changing them, regenerate both files in `resources/data` using the official JOSM [i18n.pl](https://josm.openstreetmap.de/browser/osm/applications/editors/josm/i18n/i18n.pl) script. The script requires Perl and the `Term::ReadKey` module:

```sh
perl /path/to/i18n.pl --basedir=resources/data po/*.po
sh test.sh
```

The `en.lang` and `pl.lang` files must be generated together. The generated resources are included in the project, so a normal build does not require Perl or internet access. To add another language, create the corresponding `.po` file and regenerate all `.lang` files.

## Limitations

- New restrictions have a single `via` node. Closed ways and ways that pass through the same node multiple times are not supported. When changes to existing relations cannot be determined safely, splitting is aborted; you may need to download data or correct the relations manually.
- The `oneway` direction is taken into account, but other access restrictions, time conditions, and vehicle exceptions are not interpreted.
- The maneuver type is estimated from the geometry near the node and may need to be corrected, especially at unusual junctions. Check it against road signs and existing relations, particularly when not all data has been downloaded.
- The diagram shows downloaded restrictions with the selected `via` node and recognizable `from` and `to` ways, not restrictions with a `via` way. Displaying a mandatory turn at the permitted exit does not imply that separate prohibitions exist at the other exits.
- Before uploading changes, run the JOSM validator and check the relation.
