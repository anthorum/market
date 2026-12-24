#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "maker-notebook-start",
  title: "Maker notebook: start here",
  kind: "note",
  project: "Maker notebook",
  tags: ("electronics", "module-maker-notebook"),
)

= Maker notebook

A lab notebook for a small electronics project: what it should do, the parts, which wire goes to which pin, and what happened when you tried it. The example is a plant watering reminder with an ESP32 board.

== How to use it

- Copy the four pages for each new project and change the titles.
- Write in the build log every time you sit down with the project, even one line. It is the page you will thank yourself for.
- Take a photo of the wiring before you take anything apart.

== Steps

#tylog.task(id: "maker-notebook-goal", text: "Write down what the project should do, in three sentences", due: "{{due:1}}", project: "Maker notebook")

#tylog.task(id: "maker-notebook-parts", text: "List the parts and order what is missing", due: "{{due:2}}", project: "Maker notebook")

#tylog.task(id: "maker-notebook-wire", text: "Wire it on a breadboard and fill in the pin table", due: "{{due:7}}", project: "Maker notebook")

#tylog.task(id: "maker-notebook-first-run", text: "First run: note what works and what does not", due: "{{due:8}}", project: "Maker notebook")

#tylog.task(id: "maker-notebook-box", text: "Put it in a box and write the last page", due: "{{due:14}}", project: "Maker notebook")
