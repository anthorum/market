#import "/_system/tylog.typ" as tylog

#show: tylog.note.with(
  id: "ai-claude-start",
  title: "Claude: start here",
  kind: "note",
  project: "Claude",
  tags: ("ai", "module-ai-claude"),
)

= Claude

This setup adds one connection to Settings, AI: Claude, the service of Anthropic. It is a cloud service: the text you choose to send goes to Anthropic's servers.

== What you still do yourself

+ Make an account at Anthropic's console and create a key there. It is paid by use.
+ In Anthorum open Settings, AI. The connection "Claude (Anthropic)" is there. Paste your key into it. The key stays on this device and is never shared or synced.
+ Choose the connection for the jobs you want.

== Good to know

- Only what a job needs is sent: the page you ask about, or the picture you ask to be read.
- Each device needs the key typed in once.
- Removing this setup takes the connection away again, unless you changed it by hand.
