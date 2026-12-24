#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "recipes-and-meals-start",
  title: "Recipes and meals: start here",
  kind: "note",
  project: "Recipes and meals",
  tags: ("food", "module-recipes-and-meals"),
)

= Recipes and meals

A small kitchen notebook: a few recipes, a plan for the week and a shopping list. Everything here is an example. Change it, or delete it and keep the shape.

== How to use it

- One page per recipe. Copy a recipe page to add your own.
- The week plan is a table: write a recipe's name into a day.
- The shopping list is a list of tasks. Tick what is in the basket. Untick it when it runs out again.

== First steps

#tylog.task(id: "recipes-and-meals-first-recipe", text: "Add one recipe of your own", due: "{{due:1}}", project: "Recipes and meals")

#tylog.task(id: "recipes-and-meals-first-plan", text: "Fill in next week's plan", due: "{{due:3}}", project: "Recipes and meals")
