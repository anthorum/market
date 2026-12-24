#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "trip-plan-start",
  title: "Trip plan: start here",
  kind: "note",
  project: "Trip plan",
  tags: ("travel", "module-trip-plan"),
)

= Trip plan

One trip on a few pages: what to do before leaving, the days, the bag and the money. The example is a made-up long weekend in a seaside town. Write your own trip over it.

== Before leaving

The dates count from the start day you chose when you installed this, so set it to about two weeks before the trip.

#tylog.task(id: "trip-plan-tickets", text: "Book the train or the flight", due: "{{due:1}}", project: "Trip plan", priority: "high")

#tylog.task(id: "trip-plan-stay", text: "Book a place to stay", due: "{{due:2}}", project: "Trip plan", priority: "high")

#tylog.task(id: "trip-plan-papers", text: "Check passports, cards and insurance", due: "{{due:5}}", project: "Trip plan")

#tylog.task(id: "trip-plan-plants", text: "Ask a neighbour to water the plants", due: "{{due:10}}", project: "Trip plan")

#tylog.task(id: "trip-plan-pack", text: "Pack the bags", due: "{{due:13}}", project: "Trip plan")

== Useful to have in one place

#table(
  columns: 2,
  [What], [Where it is written],
  [Booking numbers], [on this page, below],
  [Address of the stay], [on this page, below],
  [Who has the house key], [on this page, below],
)
