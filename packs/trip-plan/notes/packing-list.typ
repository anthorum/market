#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "trip-plan-packing-list",
  title: "Packing list",
  kind: "note",
  project: "Trip plan",
  tags: ("travel", "module-trip-plan"),
)

= Packing list

Tick as it goes into the bag. Untick everything before the next trip.

== Papers and money

#tylog.task(id: "trip-plan-pack-ids", text: "Passports or identity cards", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-tickets", text: "Tickets and booking numbers", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-cards", text: "Bank card and some cash", project: "Trip plan")

== Clothes

#tylog.task(id: "trip-plan-pack-rain", text: "Rain jacket", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-shoes", text: "Walking shoes", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-swim", text: "Swimming things", project: "Trip plan")

== Small things

#tylog.task(id: "trip-plan-pack-chargers", text: "Chargers", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-medicine", text: "Medicine", project: "Trip plan")

#tylog.task(id: "trip-plan-pack-book", text: "A book", project: "Trip plan")
