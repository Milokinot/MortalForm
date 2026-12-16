# `morltal.mas.bps` — intentionally empty

The spec names BPS as a MAS component and states that its meaning is **still to be
defined**. So there is no implementation here.

This is deliberate. BPS plausibly feeds the track descriptor format, and that format
is expensive to migrate once packs exist. Guessing now would bake in a wrong
assumption.

## Before writing any code here, answer:

1. What does BPS measure — tempo, bitrate, movement rate, something else?
2. Is it a property of the *track*, the *player*, or the *transition between two tracks*?
3. Does it filter (disqualify) or score (rank)? Those are different code paths.
4. Does it need data the client already has? If not, MAS cannot use it without
   breaking the no-packets rule.

Candidate readings, none confirmed — see `docs/MAS.md § BPS`.
