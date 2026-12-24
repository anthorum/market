#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "maker-notebook-project",
  title: "Plant reminder: the project",
  kind: "note",
  project: "Maker notebook",
  tags: ("electronics", "module-maker-notebook"),
)

= Plant reminder: the project

== What it should do

Measure how wet the soil of one plant is, once an hour. When it is too dry, switch a light on. Run for a month on a phone charger.

== What it will not do

No pump, no app, no cloud. One plant, one light.

== Parts

#table(
  columns: 4,
  [Part], [How many], [Have it], [Note],
  [ESP32 development board], [1], [yes], [any board with USB],
  [Soil moisture sensor, capacitive], [1], [ordered], [3.3 V type],
  [LED, red], [1], [yes], [],
  [Resistor 220 ohm], [1], [yes], [for the LED],
  [Breadboard and jumper wires], [1 set], [yes], [],
  [USB cable and charger], [1], [yes], [],
)
