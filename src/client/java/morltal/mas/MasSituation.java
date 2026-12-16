package morltal.mas;

/**
 * What the player is doing right now. Derived, never read from the game directly —
 * {@code mas.context} computes it from damage, mining, inventory screens and so on.
 */
public enum MasSituation {
    COMBAT,
    MINING,
    SLEEPING,
    VILLAGE,
    BOSS,
    MENU,
    IDLE
}
