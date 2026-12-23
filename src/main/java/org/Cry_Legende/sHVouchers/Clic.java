package org.Cry_Legende.sHVouchers;

/** Ce qu'est un clic droit avec un bon par rapport au clic d'avant du même joueur. */
enum Clic {

    /** Deuxième paquet du même clic : un clic sur un bloc en envoie deux, un par main. */
    DOUBLE,
    /** Bouton toujours enfoncé : le jeu répète le clic toutes les 4 ticks (200 ms). */
    MAINTENU,
    NOUVEAU;

    private static final long RELACHE_NANOS = 350_000_000L;
    private static final int RELACHE_TICKS = 7;

    /** Moment d'un clic, en temps réel et en ticks du serveur. */
    record Instant(long nanos, int tick) {
    }

    /**
     * Le bouton a été relâché s'il s'est passé 350 ms et 7 ticks. Les deux comptent : après un gel du serveur, un clic
     * répété arrive longtemps après le précédent, mais seulement un ou deux ticks plus tard.
     */
    static Clic suite(Instant avant, Instant maintenant) {
        if (avant == null) return NOUVEAU;
        int ticks = maintenant.tick() - avant.tick();
        if (ticks == 0) return DOUBLE;
        return ticks < RELACHE_TICKS || maintenant.nanos() - avant.nanos() < RELACHE_NANOS ? MAINTENU : NOUVEAU;
    }
}
