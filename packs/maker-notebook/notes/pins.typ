#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "maker-notebook-pins",
  title: "Plant reminder: pins and wiring",
  kind: "note",
  project: "Maker notebook",
  tags: ("electronics", "module-maker-notebook"),
)

= Plant reminder: pins and wiring

== Pin table

#table(
  columns: 4,
  [Board pin], [Goes to], [Wire colour], [Why],
  [3V3], [Sensor VCC], [red], [power for the sensor],
  [GND], [Sensor GND], [black], [ground],
  [GPIO 34], [Sensor OUT], [yellow], [analogue reading, input only pin],
  [GPIO 25], [Resistor, then LED long leg], [green], [the light],
  [GND], [LED short leg], [black], [ground],
)

Pin numbers differ between boards. Check the picture of your own board before you copy this table.

== Checks before power

+ No wire between 3V3 and GND.
+ The sensor is a 3.3 V one, or it is powered the way its seller says.
+ The LED has its resistor.
