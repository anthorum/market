#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "maker-notebook-log",
  title: "Plant reminder: build log",
  kind: "note",
  project: "Maker notebook",
  tags: ("electronics", "module-maker-notebook"),
)

= Plant reminder: build log

Newest on top. Date, what you did, what you saw, what comes next.

#table(
  columns: 4,
  [Day], [Did], [Saw], [Next],
  [Day 3], [Put the sensor in wet and dry soil], [Reads about 1400 wet and 2900 dry], [Set the limit at 2400],
  [Day 2], [Wired the LED], [Lights up, very bright], [Try a bigger resistor],
  [Day 1], [Board on USB, blink test], [Works], [Wire the sensor],
)

== Numbers worth keeping

#table(
  columns: 2,
  [What], [Value],
  [Dry limit], [2400],
  [Time between readings], [1 hour],
  [Power, measured], [about 40 mA awake],
)
