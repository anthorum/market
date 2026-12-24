#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "home-papers-start",
  title: "Home papers: start here",
  kind: "note",
  project: "Home papers",
  tags: ("home", "module-home-papers"),
)

= Home papers

Where the papers of a household are, and when each one needs attention: warranties, manuals, contracts and the things that come back every year. All rows are examples.

== How to use it

- Take a photo of a receipt or a warranty card and put it on the page of that thing.
- Write the end date of each warranty and contract into its table.
- The yearly tasks below get dates from the start day you chose. Move each one to its real month.

== Every year

#tylog.task(id: "home-papers-insurance", text: "Compare the home insurance before it renews", due: "{{due:30}}", project: "Home papers")

#tylog.task(id: "home-papers-boiler", text: "Book the boiler check", due: "{{due:60}}", project: "Home papers")

#tylog.task(id: "home-papers-smoke", text: "Test the smoke alarms and change the batteries", due: "{{due:90}}", project: "Home papers")

#tylog.task(id: "home-papers-tax", text: "Collect the papers for the tax return", due: "{{due:120}}", project: "Home papers", priority: "high")
