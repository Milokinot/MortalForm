# `morltal.mas.putter`

Getting tracks *into* the system, and keeping them organized once they are.

**Belongs here**

- Scanning a folder of `.ogg` files and reporting what is unregistered.
- Assigning the next free code in a context, with a hard check against reuse.
- Writing and updating the JSON sidecar next to each track.
- Validating: code format, duplicate codes, missing conditions, unreadable audio,
  descriptor/file mismatches.

**Does not belong here**

- Playing anything.
- Deciding what gets selected at runtime.

**Two front ends, one implementation**

- Dev-time: a Gradle task for bulk import of the bundled set.
- Runtime: a client command for local packs the player drops in.

Both call the same code. A second implementation would drift within a week.
