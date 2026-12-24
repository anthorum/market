#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "ai-local-ollama-start",
  title: "Local AI with Ollama: start here",
  kind: "note",
  project: "Local AI (Ollama)",
  tags: ("ai", "module-ai-local-ollama"),
)

= Local AI with Ollama

This setup adds one connection to Settings, AI: an Ollama server on this computer. Nothing you write leaves the computer.

== What you still do yourself

+ Install Ollama from its own website and start it.
+ Download one model in Ollama. A small one is enough to begin with.
+ In Anthorum open Settings, AI. The connection "Ollama" is there. Choose it for the jobs you want, and pick the model you downloaded.

== Good to know

- The address is the one Ollama uses by default, port 11434 on this computer. If your Ollama runs on another machine at home, change the address in Settings, AI.
- On a phone this connection does not work by itself, because Ollama runs on a computer.
- Removing this setup takes the connection away again, unless you changed it by hand.
