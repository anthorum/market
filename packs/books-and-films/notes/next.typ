#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "books-and-films-next",
  title: "Next",
  kind: "note",
  project: "Books and films",
  tags: ("reading", "module-books-and-films"),
)

= Next

== To read

#tylog.task(id: "books-and-films-read-1", text: "North of the River, by Mara Lind", project: "Books and films")

#tylog.task(id: "books-and-films-read-2", text: "The Glass Garden (lent by a friend, give it back)", project: "Books and films", due: "{{due:30}}")

== To watch

#tylog.task(id: "books-and-films-watch-1", text: "Paper Boats", project: "Books and films")

#tylog.task(id: "books-and-films-watch-2", text: "The second season of Harbour Lights", project: "Books and films")
