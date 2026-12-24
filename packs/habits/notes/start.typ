#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "habits-start",
  title: "Habits",
  kind: "note",
  project: "Habits",
  tags: ("habits", "module-habits"),
)

= Habits

A few small things to do every day, and a year of boxes that fills up as you do them. The four habits here are examples: change their text, delete one, or copy a line to add your own.

== Today

Tick the box beside a habit when it is done. Tap a day in the year to tick another day.

#tylog.task(id: "habits-walk", text: "Walk for twenty minutes", recurrence: "RRULE:FREQ=DAILY", project: "Habits")

#tylog.task(id: "habits-read", text: "Read ten pages", recurrence: "RRULE:FREQ=DAILY", project: "Habits")

#tylog.task(id: "habits-water", text: "Drink water before coffee", recurrence: "RRULE:FREQ=DAILY", project: "Habits")

#tylog.task(id: "habits-inbox", text: "Clear the desk before going home", recurrence: "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR", project: "Habits")

== The year

```habits
```

== Good to know

- A habit is a task that repeats. The last one above repeats on weekdays only.
- Three habits kept are worth more than ten started. Begin with one or two.
- A day missed is a day missed, nothing more. The year shows the whole picture.
